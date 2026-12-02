package io.github.mangi.eta.ui.model

/**
 * 历史消息里的选项块清理。
 *
 * 客户端不再解析、也不再渲染选项按钮，模型改为按需调用工具表达选择；
 * 但旧消息正文里残留的 `[[options]] ... [[/options]]` 仍需从显示内容里剥掉，
 * 否则会原样露在正文里。
 */
object MessageOptionsParser {

    private const val END_TAG = "[[/options]]"

    /** 块体量上限：超过这个长度基本是把正文吞进来了。 */
    private const val MAX_BLOCK_CHARS = 1_500

    private val startRegex = Regex("""\[\[options(:multi)?\]\]""", RegexOption.IGNORE_CASE)

    /** 去掉正文里的历史选项块，其余内容原样保留。 */
    fun stripBlock(content: String): String {
        val start = locateStart(content) ?: return content
        val endIndex = content.indexOf(END_TAG, start.last + 1)
        if (endIndex < 0) return content
        return content.removeRange(start.first, endIndex + END_TAG.length)
            .trim()
            .replace(Regex("\n{3,}"), "\n\n")
    }

    /**
     * 从后往前找行首的起始标记。
     *
     * 正文里提到 `[[options]]` 这个字面量（比如讨论格式本身）时，它不在行首，
     * 这里会跳过，避免把中间整段正文当成块删掉。
     */
    private fun locateStart(content: String): IntRange? {
        startRegex.findAll(content).toList().asReversed().forEach { match ->
            if (!isAtLineStart(content, match.range.first)) return@forEach
            val endIndex = content.indexOf(END_TAG, match.range.last + 1)
            if (endIndex < 0) return@forEach
            if (endIndex - match.range.last > MAX_BLOCK_CHARS) return@forEach
            return match.range
        }
        return null
    }

    private fun isAtLineStart(content: String, index: Int): Boolean {
        var i = index - 1
        while (i >= 0) {
            val c = content[i]
            if (c == '\n') return true
            if (!c.isWhitespace()) return false
            i--
        }
        return true
    }
}
