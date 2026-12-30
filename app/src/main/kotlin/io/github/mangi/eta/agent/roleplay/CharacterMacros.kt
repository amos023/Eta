package io.github.mangi.eta.agent.roleplay

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object CharacterMacros {
    const val MAX_EXPANDED_CHARS = 2 * 1024 * 1024
    // Android 的 ICU 正则要求字面量右花括号也转义，否则对象初始化会失败。
    private val token = Regex("\\{\\{([^{}]+)\\}\\}|<(USER|CHAR|BOT)>", RegexOption.IGNORE_CASE)
    private val opening = Regex("\\{\\{\\s*([^\\s:{}]+)")

    private val fullCurlyToken = Regex("""\{\{([^{}]+)\}\}""")

    private fun normalizeVarCommand(raw: String): String? = when (raw.trim().lowercase(Locale.ROOT)) {
        "setvar", "localsetvar", "globalsetvar" -> "set"
        "getvar", "localgetvar", "globalgetvar", "getlocalvar", "getglobalvar" -> "get"
        "addvar", "addlocalvar", "addglobalvar" -> "add"
        "incvar", "inclocalvar", "incglobalvar" -> "inc"
        "decvar", "declocalvar", "decglobalvar" -> "dec"
        "deletevar", "dellocalvar", "delglobalvar" -> "del"
        "hasvar" -> "has"
        else -> null
    }

    fun hasUnsupportedMacros(text: String, card: CharacterCard): Boolean {
        val names = values(card, "用户", "", "").keys
        fun known(raw: String): Boolean {
            val key = raw.trim().lowercase(Locale.ROOT)
            val head = key.substringBefore("::").substringBefore(" ").trim()
            return key.startsWith("//") || key in names || normalizeVarCommand(head) != null
        }
        return token.findAll(text).any { match ->
            val key = match.groups[1]?.value ?: match.groups[2]?.value.orEmpty()
            !known(key)
        } || opening.findAll(text).any { match -> !known(match.groupValues[1]) }
    }

    /** 按文本出现顺序执行变量写入/增减/删除命令并原地替换 getvar，返回清掉写入指令后的正文。 */
    fun executeVariablesInOrder(text: String, variables: MutableMap<String, String>): String {
        if (!text.contains("{{")) return text
        val output = StringBuilder(text.length)
        var offset = 0
        fullCurlyToken.findAll(text).forEach { match ->
            output.append(text, offset, match.range.first)
            val inner = match.groupValues[1]
            val parts = inner.split("::", limit = 3)
            val op = normalizeVarCommand(parts.getOrElse(0) { "" })
            if (op == null) {
                output.append(match.value)
            } else {
                val name = parts.getOrElse(1) { "" }.trim()
                val rawValue = parts.getOrElse(2) { "" }.trim()
                output.append(applyVarOperation(op, name, rawValue, variables))
            }
            offset = match.range.last + 1
        }
        output.append(text, offset, text.length)
        return output.toString()
    }

    private fun applyVarOperation(
        op: String,
        name: String,
        rawValue: String,
        variables: MutableMap<String, String>,
    ): String {
        if (name.isEmpty()) return ""
        return when (op) {
            "set" -> { variables[name] = rawValue; "" }
            "get" -> variables[name].orEmpty()
            "del" -> { variables.remove(name); "" }
            "has" -> if (variables.containsKey(name)) "true" else "false"
            "inc", "dec", "add" -> {
                val step = when (op) {
                    "inc" -> rawValue.toDoubleOrNull() ?: 1.0
                    "dec" -> -(rawValue.toDoubleOrNull() ?: 1.0)
                    else -> rawValue.toDoubleOrNull() ?: 0.0
                }
                val current = variables[name]?.toDoubleOrNull() ?: 0.0
                val next = current + step
                val formatted = if (next == next.toLong().toDouble()) next.toLong().toString() else next.toString()
                variables[name] = formatted
                ""
            }
            else -> ""
        }
    }

    fun expand(
        text: String,
        card: CharacterCard,
        userName: String = "用户",
        userDescription: String = "",
        original: String = "",
        variables: MutableMap<String, String> = mutableMapOf(),
    ): String {
        val cleaned = executeVariablesInOrder(text, variables)
        val values = values(card, userName, userDescription, original)
        fun resolve(source: String, active: Set<String>, depth: Int): String {
            checkSize(source.length)
            if (depth >= 8) return source
            val output = StringBuilder(minOf(source.length, 8192))
            var offset = 0
            token.findAll(source).forEach { match ->
                appendBounded(output, source, offset, match.range.first)
                val key = (match.groups[1]?.value ?: match.groups[2]?.value.orEmpty()).trim().lowercase(Locale.ROOT)
                val varParts = if (key.contains("::")) key.split("::", limit = 3) else emptyList()
                val nestedVarOp = varParts.getOrNull(0)?.let(::normalizeVarCommand)
                val replacement = when {
                    nestedVarOp != null && varParts.size >= 2 ->
                        applyVarOperation(nestedVarOp, varParts[1].trim(), varParts.getOrElse(2) { "" }.trim(), variables)
                    key.startsWith("//") -> ""
                    key in active -> match.value
                    key in values -> resolve(values.getValue(key), active + key, depth + 1)
                    else -> match.value
                }
                appendBounded(output, replacement)
                offset = match.range.last + 1
            }
            appendBounded(output, source, offset, source.length)
            return output.toString()
        }
        return resolve(cleaned, emptySet(), 0)
    }

    private fun appendBounded(output: StringBuilder, value: String, start: Int = 0, end: Int = value.length) {
        checkSize(output.length.toLong() + end - start)
        output.append(value, start, end)
    }

    private fun checkSize(length: Number) {
        if (length.toLong() > MAX_EXPANDED_CHARS) {
            throw CharacterCardException("CARD_MACRO_EXPANSION_LIMIT", "角色宏展开超过长度上限，请精简循环引用或重复宏")
        }
    }

    private fun values(card: CharacterCard, userName: String, userDescription: String, original: String): Map<String, String> {
        val now = LocalDateTime.now()
        return mapOf(
            "char" to card.nickname,
            "user" to userName.ifBlank { "用户" },
            "bot" to card.nickname,
            "original" to original,
            "description" to card.description,
            "personality" to card.personality,
            "scenario" to card.scenario,
            "persona" to userDescription,
            "mesexamples" to card.exampleMessages,
            "mesexamplesraw" to card.exampleMessages,
            "charfirstmessage" to card.firstMessage,
            "charprompt" to card.systemPrompt,
            "charinstruction" to card.postHistoryInstructions,
            "chardepthprompt" to card.depthPrompt?.prompt.orEmpty(),
            "group" to card.nickname,
            "charifnotgroup" to card.nickname,
            "notchar" to userName.ifBlank { "用户" },
            "date" to now.format(DateTimeFormatter.ISO_LOCAL_DATE),
            "isodate" to now.format(DateTimeFormatter.ISO_LOCAL_DATE),
            "time" to now.format(DateTimeFormatter.ofPattern("HH:mm")),
            "isotime" to now.format(DateTimeFormatter.ofPattern("HH:mm")),
            "weekday" to now.format(DateTimeFormatter.ofPattern("EEEE", Locale.SIMPLIFIED_CHINESE)),
            "newline" to "\n",
            "noop" to "",
        )
    }
}
