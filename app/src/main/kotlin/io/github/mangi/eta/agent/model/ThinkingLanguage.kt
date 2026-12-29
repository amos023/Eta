package io.github.mangi.eta.agent.model

/**
 * 判断一段思考内容的主体语言是否为英文。
 *
 * 先剔除代码块、行内代码、链接与数字，再比较拉丁字母和汉字的数量：
 * 英文思考通常整段无汉字或只有零散中文；中文思考即使夹杂英文标识符，汉字占比也更高。
 */
internal object ThinkingLanguage {
    private val fencedCodeBlock = Regex("```[\\s\\S]*?```")
    private val inlineCode = Regex("`[^`]*`")
    private val url = Regex("https?://\\S+")
    private val latin = Regex("[A-Za-z]")
    private val cjk = Regex("[\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF]")

    fun isPredominantlyEnglish(text: String): Boolean {
        if (text.isBlank()) return false
        val cleaned = text
            .replace(fencedCodeBlock, " ")
            .replace(inlineCode, " ")
            .replace(url, " ")
        val latinCount = latin.findAll(cleaned).count()
        val cjkCount = cjk.findAll(cleaned).count()
        return latinCount >= MIN_LATIN_LETTERS && latinCount > cjkCount * LATIN_TO_CJK_RATIO
    }

    private const val MIN_LATIN_LETTERS = 30
    private const val LATIN_TO_CJK_RATIO = 3
}
