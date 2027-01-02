package io.github.mangi.eta.agent.model

/**
 * 判断一段思考内容的主体语言是否为英文。
 *
 * 先剔除代码块、行内代码与链接，再用常见英文功能词（the/to/and/of/is…）而不是字母总数判断：
 * 中文思考里夹着的代码、字段名、路径、old_text/new 这类标识符不会命中功能词，避免被误判成英文。
 */
internal object ThinkingLanguage {
    private val fencedCodeBlock = Regex("```[\\s\\S]*?```")
    private val inlineCode = Regex("`[^`]*`")
    private val url = Regex("https?://\\S+")
    private val cjk = Regex("[\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF]")
    private val latinLetter = Regex("[A-Za-z]")
    private val latinWord = Regex("[A-Za-z]+")

    /** 英文叙述里高频出现的虚词/功能词；标识符和技术词汇基本不会命中。 */
    private val englishFunctionWords = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "for", "with", "from", "by", "as",
        "and", "or", "but", "if", "then", "so", "not", "no",
        "is", "are", "was", "were", "be", "been", "being", "am",
        "it", "its", "this", "that", "these", "those", "there", "here",
        "we", "us", "our", "you", "your", "i", "my", "me", "he", "she", "they", "them", "their",
        "do", "does", "did", "have", "has", "had", "will", "would", "can", "could", "should", "must",
        "need", "needs", "want", "wants", "let", "lets", "check", "see", "look", "make", "use",
        "using", "used", "get", "got", "go", "also", "just", "only", "still", "when", "where",
        "while", "which", "what", "who", "why", "how", "because", "about", "into", "out", "up",
        "down", "over", "after", "before", "again", "more", "most", "some", "any", "all", "both",
        "each", "other", "than", "very", "now",
    )

    fun isPredominantlyEnglish(text: String): Boolean {
        if (text.isBlank()) return false
        val cleaned = text
            .replace(fencedCodeBlock, " ")
            .replace(inlineCode, " ")
            .replace(url, " ")
        val cjkCount = cjk.findAll(cleaned).count()
        val functionWordHits = latinWord.findAll(cleaned)
            .map { it.value.lowercase() }
            .count { it in englishFunctionWords }
        val predominantlyEnglishByFunctionWords =
            functionWordHits >= MIN_ENGLISH_FUNCTION_WORDS &&
                functionWordHits * FUNCTION_WORD_TO_CJK_RATIO >= cjkCount
        // 兜底：整段没有汉字且是一大段纯英文字母（如极短句堆叠导致功能词很少）。
        val noCjkLongEnglish = cjkCount == 0 &&
            latinLetter.findAll(cleaned).count() >= MIN_LATIN_LETTERS_WITHOUT_CJK
        return predominantlyEnglishByFunctionWords || noCjkLongEnglish
    }

    private const val MIN_ENGLISH_FUNCTION_WORDS = 3
    private const val FUNCTION_WORD_TO_CJK_RATIO = 2
    private const val MIN_LATIN_LETTERS_WITHOUT_CJK = 120
}
