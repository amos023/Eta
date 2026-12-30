package io.github.mangi.eta.agent.roleplay

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 执行角色卡 extensions.regex_scripts 中的提示词 / 文本替换规则。
 * 酒馆语义：markdownOnly=true 且非 promptOnly 的规则只作用于界面渲染（本层跳过）；
 * promptOnly=true 或两者皆 false 的文本规则作用于提示词文本。
 */
internal object CharacterRegexScripts {
    private data class Rule(
        val scriptName: String,
        val findRegex: String,
        val replaceString: String,
        val placement: Set<Int>,
        val promptOnly: Boolean,
        val markdownOnly: Boolean,
        val substituteRegex: Int,
    )

    fun applyToPrompt(text: String, isUser: Boolean, card: CharacterCard): String {
        return applyRules(text, { isPromptRule(it) && placementMatches(it, isUser) }, card)
    }

    fun applyToWorldbook(text: String, card: CharacterCard): String {
        return applyRules(text, { isPromptRule(it) && (it.placement.isEmpty() || it.placement.contains(5) || it.placement.contains(2)) }, card)
    }

    private fun isPromptRule(rule: Rule): Boolean = !rule.markdownOnly || rule.promptOnly

    private fun placementMatches(rule: Rule, isUser: Boolean): Boolean {
        if (rule.placement.isEmpty()) return !isUser
        val wanted = if (isUser) 1 else 2
        return wanted in rule.placement
    }

    private fun applyRules(text: String, filter: (Rule) -> Boolean, card: CharacterCard): String {
        if (text.isEmpty()) return text
        val array = card.extensions["regex_scripts"] as? JsonArray ?: return text
        val rules = array.mapNotNull { item -> (item as? JsonObject)?.let(::parseRule) }
            .filter { filter(it) }
            .filter { it.findRegex.isNotBlank() }
        if (rules.isEmpty()) return text

        var current = text
        val expandFn = { s: String -> CharacterMacros.expand(s, card, "用户", "", "") }
        rules.forEach { rule ->
            val rawFind = if (rule.substituteRegex == 1) expandFn(rule.findRegex) else rule.findRegex
            val replacementText = expandFn(rule.replaceString)
            val compiled = parseFindRegex(rawFind) ?: return@forEach
            val replacement = toKotlinReplacement(replacementText)
            val replaced = runCatching { compiled.replace(current, replacement) }.getOrNull() ?: return@forEach
            // 防止极端正则替换把文本放大到失控（例如把单字替换成长段后反复匹配）。
            val maxAllowed = (current.length * 8L + 32_768L).coerceAtMost(CharacterMacros.MAX_EXPANDED_CHARS.toLong())
            if (replaced.length.toLong() <= maxAllowed) current = replaced
        }
        return current
    }

    private fun toKotlinReplacement(template: String): String =
        template.replace("{{match}}", "$0")

    private fun parseFindRegex(raw: String): Regex? {
        val trimmed = raw.trim()
        if (trimmed.startsWith('/') && trimmed.length >= 2) {
            val slash = trimmed.lastIndexOf('/')
            if (slash > 0) {
                val flags = trimmed.substring(slash + 1)
                if (flags.all { it in "gimsuy" }) {
                    return CharacterWorldbookSupport.compileSafeRegex(
                        trimmed.substring(1, slash),
                        flags,
                        maxPatternLength = 1000,
                    )
                }
            }
        }
        return CharacterWorldbookSupport.compileSafeRegex(trimmed, "", maxPatternLength = 1000)
    }

    private fun parseRule(obj: JsonObject): Rule? {
        if ((obj["disabled"] as? JsonPrimitive)?.booleanOrNull == true) return null
        val find = (obj["findRegex"] as? JsonPrimitive)?.content ?: return null
        val replace = (obj["replaceString"] as? JsonPrimitive)?.content.orEmpty()
        val placement = (obj["placement"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.intOrNull }.toSet()
        val promptOnly = (obj["promptOnly"] as? JsonPrimitive)?.booleanOrNull ?: false
        val markdownOnly = (obj["markdownOnly"] as? JsonPrimitive)?.booleanOrNull ?: false
        val substitute = (obj["substituteRegex"] as? JsonPrimitive)?.intOrNull ?: 0
        return Rule(
            scriptName = (obj["scriptName"] as? JsonPrimitive)?.content.orEmpty(),
            findRegex = find,
            replaceString = replace,
            placement = placement,
            promptOnly = promptOnly,
            markdownOnly = markdownOnly,
            substituteRegex = substitute,
        )
    }
}
