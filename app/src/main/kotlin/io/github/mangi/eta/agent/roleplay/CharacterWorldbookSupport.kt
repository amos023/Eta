package io.github.mangi.eta.agent.roleplay

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal data class UnsupportedWorldbookEntry(val index: Int, val reasons: List<String>)

/**
 * 世界书触发条件兼容范围：关键词/次级关键词逻辑、位置 0/1/@D、sticky/cooldown/delay、概率、互斥分组、
 * 正则触发词与装饰器均由 CharacterWorldbook 原生执行；这里只拦截真正无法安全计算的条目。
 */
internal object CharacterWorldbookSupport {
    fun reasons(entry: JsonObject): List<String> = buildList {
        val extensions = entry["extensions"] as? JsonObject ?: JsonObject(emptyMap())
        val pos = (extensions["position"] as? JsonPrimitive)?.intOrNull
        if (extensions["position"].let { it != null && it != JsonNull } && (pos == null || pos !in setOf(0, 1, 4))) {
            add("特殊插入位置")
        }
        val posStr = (entry["position"] as? JsonPrimitive)?.content.orEmpty()
        if (posStr.isNotEmpty() && posStr !in setOf("before_char", "after_char", "at_depth")) add("特殊插入位置")
        (entry["keys"] as? JsonArray).orEmpty().plus((entry["secondary_keys"] as? JsonArray).orEmpty())
            .mapNotNull { (it as? JsonPrimitive)?.content }
            .forEach { key ->
                if (key.startsWith('/') && key.lastIndexOf('/') > 0) {
                    val slash = key.lastIndexOf('/')
                    val flags = key.substring(slash + 1)
                    if (flags.all { it in "gimsu" } && compileSafeRegex(key.substring(1, slash), flags) == null) {
                        add("无效正则关键字")
                    }
                }
            }
    }.distinct()

    /** 限制复杂度与长度，拦截经典嵌套量词回溯炸弹。 */
    private val nestedQuantifier = Regex("""\([^)]*[+*][^)]*\)[+*]""")
    private val multiWildcards = Regex("""\.\*[+*]""")

    fun compileSafeRegex(pattern: String, flags: String, maxPatternLength: Int = 300): Regex? {
        if (pattern.length > maxPatternLength || nestedQuantifier.containsMatchIn(pattern) || multiWildcards.containsMatchIn(pattern)) {
            return null
        }
        val options = mutableSetOf<RegexOption>()
        if ('i' in flags) options += RegexOption.IGNORE_CASE
        if ('m' in flags) options += RegexOption.MULTILINE
        if ('s' in flags) options += RegexOption.DOT_MATCHES_ALL
        return runCatching { Regex(pattern, options) }.getOrNull()
    }
}
