package io.github.mangi.eta.agent.roleplay

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

internal data class WorldbookDepthInjection(
    val content: String,
    val depth: Int,
    val role: String,
)

internal data class WorldbookProjection(
    val beforeCharacter: String = "",
    val afterCharacter: String = "",
    val usedTokens: Int = 0,
    val depthInjections: List<WorldbookDepthInjection> = emptyList(),
)

internal object CharacterWorldbook {
    /** 仅用于角色卡 token_budget 的条目选择，不参与模型输入用量与压缩判断。 */
    fun estimateEntryTokens(text: String): Int {
        var ascii = 0
        var other = 0
        text.codePoints().forEach { if (it < 128) ascii++ else other++ }
        return (ascii + 2) / 3 + other
    }

    fun unsupportedEntries(card: CharacterCard): List<UnsupportedWorldbookEntry> =
        (card.characterBook?.get("entries") as? JsonArray).orEmpty().mapIndexedNotNull { index, value ->
            val entry = value as? JsonObject ?: return@mapIndexedNotNull null
            CharacterWorldbookSupport.reasons(entry).takeIf { it.isNotEmpty() }?.let { UnsupportedWorldbookEntry(index, it) }
        }

    private data class Entry(
        val index: Int,
        val idKey: String,
        val data: JsonObject,
        val content: String,
        val constant: Boolean,
        val selective: Boolean,
        val order: Int,
        val priority: Int,
        /** 0 = before_char，1 = after_char，4 = 按 depth 插入到最近对话中。 */
        val positionMode: Int,
        val depth: Int,
        val role: String,
        val ignoreBudget: Boolean,
        val excludeRecursion: Boolean,
        val preventRecursion: Boolean,
        val probability: Int,
        val useProbability: Boolean,
        val group: String,
        val selectiveLogic: Int,
        val sticky: Int,
        val cooldown: Int,
        val delay: Int,
        val delayUntilRecursion: Boolean,
        val caseSensitive: Boolean,
        val keys: List<String>,
        val secondaryKeys: List<String>,
    )

    fun resolve(
        card: CharacterCard,
        messages: List<String>,
        inputTokenBudget: Int,
        estimateTokens: (String) -> Int,
    ): WorldbookProjection {
        val book = card.characterBook ?: return WorldbookProjection()
        return resolve(book, messages, inputTokenBudget, estimateTokens)
    }

    fun resolve(
        book: JsonObject,
        messages: List<String>,
        inputTokenBudget: Int,
        estimateTokens: (String) -> Int,
    ): WorldbookProjection {
        val available = inputTokenBudget.coerceAtLeast(0)
        val budget = (book.number("token_budget") ?: (available / 4)).coerceIn(0, available)
        if (budget == 0) return WorldbookProjection()
        val defaultDepth = (book.number("scan_depth") ?: 2).coerceAtLeast(0)
        val recursive = book.bool("recursive_scanning") ?: false

        val entries = (book["entries"] as? JsonArray).orEmpty().mapIndexedNotNull { index, value ->
            val data = value as? JsonObject ?: return@mapIndexedNotNull null
            if (data.bool("enabled") == false) return@mapIndexedNotNull null
            if (CharacterWorldbookSupport.reasons(data).isNotEmpty()) return@mapIndexedNotNull null
            parseEntry(index, data).takeIf { it.content.isNotBlank() }
        }
        if (entries.isEmpty()) return WorldbookProjection()

        val totalTurns = messages.size.coerceAtLeast(1)
        val lastTriggerTurn = mutableMapOf<Int, Int>()
        var finalActiveIndices: Set<Int> = emptySet()

        for (turn in 1..totalTurns) {
            val chatMessages = if (messages.isEmpty()) emptyList() else messages.take(turn)
            val activeThisTurn = mutableSetOf<Int>()
            val localScannedByEntry = HashMap<Int, String>(entries.size)
            entries.forEach { entry ->
                val localDepth = (entry.data.extensionNumber("scan_depth") ?: defaultDepth).coerceAtLeast(0)
                localScannedByEntry[entry.index] = chatMessages.takeLast(localDepth).joinToString("\n")
            }

            do {
                val priorSize = activeThisTurn.size
                val recursiveText = if (recursive) {
                    entries.filter { it.index in activeThisTurn && !it.excludeRecursion }
                        .joinToString("\n") { it.content }
                } else {
                    ""
                }
                entries.forEach { entry ->
                    if (entry.index in activeThisTurn) return@forEach
                    if (entry.delay > 0 && turn <= entry.delay) return@forEach
                    val lastT = lastTriggerTurn[entry.index]
                    val inCooldown = entry.cooldown > 0 && lastT != null &&
                        (turn - lastT) in 1..entry.cooldown
                    val stickyActive = entry.sticky > 0 && lastT != null &&
                        (turn - lastT) in 1..entry.sticky

                    if (inCooldown && !stickyActive && !entry.constant) return@forEach

                    val chatScanned = localScannedByEntry[entry.index].orEmpty()
                    val combinedScanned = if (entry.preventRecursion || recursiveText.isEmpty()) {
                        chatScanned
                    } else {
                        chatScanned + "\n" + recursiveText
                    }

                    val secondaryOk = when {
                        !entry.selective -> true
                        entry.secondaryKeys.isEmpty() -> false
                        else -> {
                            val sec = entry.secondaryKeys
                            val secHit = { k: String -> matchesKey(k, combinedScanned, entry.caseSensitive) }
                            when (entry.selectiveLogic) {
                                1 -> !sec.all(secHit)       // NOT_ALL
                                2 -> !sec.any(secHit)       // NOT_ANY
                                3 -> sec.all(secHit)        // AND_ALL
                                else -> sec.any(secHit)     // AND_ANY (0)
                            }
                        }
                    }
                    val matchedByCondition = when {
                        stickyActive -> true
                        entry.constant -> true
                        entry.keys.isEmpty() -> false
                        else -> {
                            val primary = entry.keys.any { matchesKey(it, combinedScanned, entry.caseSensitive) }
                            primary && secondaryOk
                        }
                    }
                    val probabilityOk = when {
                        !matchedByCondition -> false
                        !entry.useProbability || entry.probability >= 100 -> true
                        entry.probability <= 0 -> false
                        else -> {
                            val bucket = ((entry.idKey + "#" + turn).hashCode().ushr(1)) % 100
                            bucket < entry.probability
                        }
                    }
                    if (matchedByCondition && probabilityOk) {
                        activeThisTurn += entry.index
                        if (!stickyActive) lastTriggerTurn[entry.index] = turn
                    }
                }
            } while (recursive && activeThisTurn.size > priorSize)

            // 若 sticky 在当前轮仍生效但其他分支已触发本轮，同步计入活跃集。
            entries.forEach { entry ->
                val lastT = lastTriggerTurn[entry.index]
                if (entry.sticky > 0 && lastT != null && (turn - lastT) in 1..entry.sticky) {
                    val cooldown = entry.cooldown > 0 && (turn - lastT) in 1..entry.cooldown
                    if (!cooldown || lastT != turn) {
                        // sticky 期内保持活跃，但若正处于 cooldown 强阻断期且非本轮重触发则按 cooldown 优先。
                        if (!cooldown) activeThisTurn += entry.index
                    }
                }
            }
            finalActiveIndices = activeThisTurn.toSet()
        }

        val byIndex = entries.associateBy { it.index }
        var active = finalActiveIndices.mapNotNull { byIndex[it] }
        // 互斥分组：同一 group 只保留优先级最高（同优先级按 order 最小、index 最小）的一条。
        active = active.groupBy { it.group }
            .flatMap { (group, groupEntries) ->
                if (group.isBlank()) groupEntries
                else listOfNotNull(groupEntries.sortedWith(
                    compareByDescending<Entry> { it.priority }.thenBy { it.order }.thenBy { it.index },
                ).firstOrNull())
            }

        val ignoreBudgetEntries = active.filter { it.ignoreBudget }.sortedWith(entryDisplayOrder)
        val budgeted = active.filterNot { it.ignoreBudget }.sortedWith(
            compareByDescending<Entry> { it.constant }.thenByDescending { it.priority }.thenBy { it.order }.thenBy { it.index },
        )
        val selected = mutableListOf<Entry>()
        var tokens = 0
        fun currentCost(list: List<Entry>): Int {
            val ordered = list.sortedWith(entryDisplayOrder)
            val before = ordered.filter { it.positionMode == 0 }.joinToString("\n\n") { it.content }
            val after = ordered.filter { it.positionMode == 1 }.joinToString("\n\n") { it.content }
            return estimateTokens(before).coerceAtLeast(0) + estimateTokens(after).coerceAtLeast(0)
        }
        ignoreBudgetEntries.forEach { entry ->
            selected += entry
            if (entry.positionMode != 4) tokens += currentCost(listOf(entry)).coerceAtLeast(0)
        }
        budgeted.forEach { entry ->
            val cost = currentCost(listOf(entry)).coerceAtLeast(0)
            if (tokens + cost <= budget) {
                selected += entry
                tokens += cost
            }
        }

        val ordered = selected.sortedWith(entryDisplayOrder)
        return WorldbookProjection(
            beforeCharacter = ordered.filter { it.positionMode == 0 }.joinToString("\n\n") { it.content },
            afterCharacter = ordered.filter { it.positionMode == 1 }.joinToString("\n\n") { it.content },
            usedTokens = tokens,
            depthInjections = ordered.filter { it.positionMode == 4 }.map { entry ->
                WorldbookDepthInjection(entry.content, entry.depth.coerceAtLeast(0), entry.role)
            },
        )
    }

    private val entryDisplayOrder: Comparator<Entry> =
        compareBy<Entry> { it.order }.thenBy { it.index }

    private fun parseEntry(index: Int, data: JsonObject): Entry {
        val extensions = data["extensions"] as? JsonObject ?: JsonObject(emptyMap())
        val rawContent = data.text("content")
        val lines = rawContent.lineSequence().toList()
        val hasActivateDecorator = lines.any { it.trimStart().startsWith("@@activate", ignoreCase = true) }
        val cleanContent = lines.filterNot { it.trimStart().startsWith("@@") }.joinToString("\n").trim()

        val extPos = extensions.number("position")
        val rawPosStr = data.text("position")
        val positionMode = when {
            extPos != null -> extPos
            rawPosStr == "before_char" -> 0
            rawPosStr == "at_depth" -> 4
            else -> 1
        }.let { if (it in setOf(0, 1, 4)) it else 1 }

        val depth = (extensions.number("depth") ?: data.number("depth") ?: 4).coerceAtLeast(0)
        val rawRole = extensions["role"] ?: data["role"]
        val roleStr = (rawRole as? JsonPrimitive)?.content.orEmpty().lowercase()
        val role = when (roleStr) {
            "1", "user" -> "user"
            "2", "assistant" -> "assistant"
            else -> "system"
        }

        val idRaw = (data["id"] as? JsonPrimitive)?.content.orEmpty()
        val idKey = idRaw.ifBlank { data.text("name").ifBlank { data.text("comment") }.ifBlank { index.toString() } }
        val caseSensitive = data.bool("case_sensitive") ?: extensions.bool("case_sensitive") ?: false
        val useProbability = extensions.bool("useProbability") ?: extensions.containsKey("probability")
        val probability = (extensions.number("probability") ?: data.number("probability") ?: 100).coerceIn(0, 100)
        val group = extensions.text("group").ifBlank { data.text("group") }

        return Entry(
            index = index,
            idKey = idKey,
            data = data,
            content = cleanContent,
            constant = (data.bool("constant") ?: false) || hasActivateDecorator,
            selective = data.bool("selective") ?: false,
            order = data.number("insertion_order") ?: extensions.number("insertion_order") ?: index,
            priority = extensions.number("priority") ?: data.number("priority") ?: 0,
            positionMode = positionMode,
            depth = depth,
            role = role,
            ignoreBudget = extensions.bool("ignore_budget") ?: data.bool("ignore_budget") ?: false,
            excludeRecursion = extensions.bool("exclude_recursion") ?: false,
            preventRecursion = extensions.bool("prevent_recursion") ?: false,
            probability = probability,
            useProbability = useProbability,
            group = group,
            selectiveLogic = extensions.number("selectiveLogic") ?: 0,
            sticky = extensions.number("sticky") ?: 0,
            cooldown = extensions.number("cooldown") ?: 0,
            delay = extensions.number("delay") ?: 0,
            delayUntilRecursion = extensions.bool("delay_until_recursion") ?: (extensions.number("delay_until_recursion") != null),
            caseSensitive = caseSensitive,
            keys = data.strings("keys").filter { it.isNotBlank() },
            secondaryKeys = data.strings("secondary_keys").filter { it.isNotBlank() },
        )
    }

    /** 只有斜杠包裹的 /pattern/flags 走正则；普通词即使 use_regex=true 也按字面量匹配，避免误伤路径与小数点。 */
    private fun matchesKey(key: String, text: String, caseSensitive: Boolean): Boolean {
        if (key.isEmpty()) return false
        if (key.startsWith('/') && key.length >= 3) {
            val slash = key.lastIndexOf('/')
            if (slash > 0) {
                val flags = key.substring(slash + 1)
                if (flags.all { it in "gimsu" }) {
                    val patternStr = key.substring(1, slash)
                    val compiled = CharacterWorldbookSupport.compileSafeRegex(patternStr, flags) ?: return false
                    val sample = text.takeLast(6000)
                    return runCatching { compiled.containsMatchIn(sample) }.getOrDefault(false)
                }
            }
        }
        return text.contains(key, ignoreCase = !caseSensitive)
    }

    private fun JsonObject.bool(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.intOrNull
    private fun JsonObject.extensionNumber(key: String): Int? =
        ((get("extensions") as? JsonObject)?.get(key) as? JsonPrimitive)?.intOrNull
}
