package io.github.mangi.eta.ui.model

/**
 * 回复里内嵌的选项块。模型需要用户拍板时按固定格式输出：
 *
 * ```
 * [[options]]
 * 问题：要改哪一项？
 * - 标题样式
 * - 卡片间距
 * [[/options]]
 * ```
 * 多选写作 `[[options:multi]]`。
 */
data class MessageOptionsBlock(
    val question: String?,
    val options: List<String>,
    val multiSelect: Boolean,
    /** 由编号列表兜底识别而来，正文里那段列表需要同时去掉。 */
    val fromFallback: Boolean = false,
)

object MessageOptionsParser {
    /** 单选允许的最大项数：两项以内单选，超过按多选。 */
    private const val SINGLE_SELECT_MAX = 2

    /**
     * 填充式选项：模型爱加的「先继续改 / 取消 / 其他」之类。
     *
     * 用户本来就能直接打字回答，也能完全不理这块，所以这类兜底项毫无用处，
     * 还会让真实方案变多、把单选挤成多选。提示词里已经禁止，这里再做一道硬过滤。
     */
    private val fillerOptions = setOf(
        "先继续改", "继续改", "先不改", "继续调整", "再改改", "继续优化",
        "取消", "其他", "其它", "都行", "随便", "跳过", "算了", "先这样",
        "暂时不改", "不用了", "先不推", "先不打包",
    )

    /** 去掉填充式选项；去掉后不足两项时，整个选项块作废。 */
    private fun dropFiller(options: List<String>): List<String> =
        options.filterNot { it.trim() in fillerOptions }

    private val startRegex = Regex("""\[\[options(:multi)?\]\]""", RegexOption.IGNORE_CASE)
    private const val END_TAG = "[[/options]]"

    /** 选项块体量上限：超过这个长度基本是把正文吞进来了。 */
    private const val MAX_BLOCK_CHARS = 1_500

    /**
     * 解析正文中的选项块；没有或格式不完整时返回 null。
     *
     * 从后往前找，并且要求 `[[options]]` 独占行首——正文里提到这个字面量（比如讨论解析规则）
     * 时不会被当成块起点，否则会把中间整段正文吞成选项。
     */
    fun parse(content: String): MessageOptionsBlock? {
        val span = locateBlock(content) ?: return null
        val body = content.substring(span.start.range.last + 1, span.endIndex)
        var question: String? = null
        val options = mutableListOf<String>()
        body.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("问题：") || line.startsWith("问题:") ->
                    question = line.substringAfter('：', line.substringAfter(':', "")).trim()
                        .takeIf { it.isNotEmpty() }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val value = line.drop(2).trim()
                    if (value.isNotEmpty()) options += value
                }
            }
        }
        val cleaned = dropFiller(options)
        // 只剩一项时没有可选性，整块不出。
        if (cleaned.size < 2) return null
        return MessageOptionsBlock(
            question = question,
            options = cleaned,
            // 显式标了 [[options:multi]] 就多选；否则按项数走：
            // 两项严格单选（两项还多选没有意义），两项以上按多选。
            multiSelect = span.start.groupValues[1].isNotEmpty() ||
                cleaned.size > SINGLE_SELECT_MAX,
        )
    }

    private val numberedLine = Regex("""^\d{1,2}[.、)]\s*(.+)$""")

    /**
     * 兜底：模型没按格式输出、但回复末尾是「问句 + 编号列表」时，
     * 把列表项当作候选渲染成按钮。条件刻意收紧，避免把普通罗列误判成选项：
     * 列表必须是全文最后一段、条目 2~6 个、上一行以问号结尾。
     */
    fun parseFallback(content: String): MessageOptionsBlock? {
        val lines = content.lines()
        var i = lines.lastIndex
        while (i >= 0 && lines[i].isBlank()) i--
        val collected = mutableListOf<String>()
        while (i >= 0) {
            val match = numberedLine.matchEntire(lines[i].trim()) ?: break
            collected.add(0, match.groupValues[1].trim())
            i--
        }
        if (collected.size !in 2..6) return null
        // 长句罗列不是选项，通常是把正文的编号段落误吞了。
        if (collected.any { it.length > 60 }) return null
        var j = i
        while (j >= 0 && lines[j].isBlank()) j--
        if (j < 0) return null
        val promptLine = lines[j].trim()
        if (!promptLine.endsWith("？") && !promptLine.endsWith("?")) return null
        val cleaned = dropFiller(collected)
        if (cleaned.size < 2) return null
        return MessageOptionsBlock(
            question = null,
            options = cleaned,
            multiSelect = cleaned.size > SINGLE_SELECT_MAX,
            fromFallback = true,
        )
    }

    /** 「要不要 / 是否 / …吗」这类强疑问标记。 */
    private val yesNoMarkers = listOf("要不要", "需不需要", "是否需要", "是否", "要不要我", "用不用")

    /** 问句结尾常见的征询标记。 */
    private val yesNoTails = listOf("好吗", "行吗", "可以吗", "么", "吗")

    /** 疑问词开头的问题没法用「要 / 先不用」回答。 */
    private val whWords = listOf("为什么", "怎么", "什么", "哪里", "哪些", "谁", "多少", "如何", "哪个", "哪种")

    /** 二选一句式里要剥掉的前缀。 */
    private val prefixTokens = listOf("你要", "你是否", "你是不是", "你是", "要不要", "需要", "要", "是")

    /**
     * 问句兜底：模型既没输出选项块、也没写编号列表时，从**最后一行问句**里取候选。
     *
     * 只处理两种中文里最常见的可拆问句：
     * - 二选一：「A 还是 B？」
     * - 是/否：「要不要 …」「是否 …」「…吗？」
     * 其余（为什么 / 怎么做 之类）返回 null，不硬塞按钮。
     */
    fun parseQuestionFallback(content: String): MessageOptionsBlock? {
        val line = content.lines().lastOrNull { it.isNotBlank() }?.trim() ?: return null
        if (!line.endsWith("？") && !line.endsWith("?")) return null
        parseEitherOr(line)?.let { return it }
        return parseYesNo(line)
    }

    private fun parseEitherOr(line: String): MessageOptionsBlock? {
        val body = line.trimEnd('？', '?').trim()
        val first = body.indexOf("还是")
        if (first <= 0) return null
        // 出现多次「还是」时容易拆错，交给模型自己去说清楚。
        if (body.indexOf("还是", first + 2) >= 0) return null
        val left = stripPrefix(body.substring(0, first).trim())
        val right = stripPrefix(body.substring(first + 2).trim())
        if (left.isEmpty() || right.isEmpty()) return null
        if (left == right) return null
        val options = listOf(left.take(24), right.take(24))
        return MessageOptionsBlock(
            question = null,
            options = options,
            multiSelect = false,
            fromFallback = true,
        )
    }

    private fun stripPrefix(raw: String): String {
        var value = raw.trim().trim(',', '，', '、')
        var changed = true
        while (changed) {
            changed = false
            prefixTokens.forEach { token ->
                if (value.startsWith(token) && value.length > token.length) {
                    value = value.substring(token.length).trim()
                    changed = true
                }
            }
        }
        return value.trim('，', ',').trim()
    }

    private fun parseYesNo(line: String): MessageOptionsBlock? {
        val body = line.trimEnd('？', '?').trim()
        if (body.isEmpty()) return null
        val explicit = yesNoMarkers.any { body.contains(it) }
        // 只在两种情况下出按钮：含「要不要/是否」类明确征询，或者既有「吗」结尾又带请示词。
        // 单纯以「吗」结尾的问句（「这个你看到了吗」）不硬塞按钮，宁可漏判。
        val softAsk = yesNoTails.any { body.endsWith(it) } &&
            (body.contains("要我") || body.contains("帮我") || body.contains("我按") ||
                body.contains("我先") || body.contains("我直"))
        if (!explicit && !softAsk) return null
        if (!explicit && whWords.any { body.contains(it) }) return null
        val options = when {
            body.contains("是不是") || body.contains("是否") -> listOf("是", "不是")
            body.contains("要不要") || body.contains("用不用") ||
                body.contains("需不需要") || body.contains("是否需要") -> listOf("要", "先不用")
            else -> listOf("好", "先不用")
        }
        return MessageOptionsBlock(
            question = null,
            options = options,
            multiSelect = false,
            fromFallback = true,
        )
    }

    /** 兜底命中时把末尾的编号列表从正文里去掉，只留问句。 */
    fun stripFallback(content: String): String {
        val lines = content.lines().toMutableList()
        var i = lines.lastIndex
        while (i >= 0 && lines[i].isBlank()) i--
        var removed = 0
        while (i >= 0 && numberedLine.matches(lines[i].trim())) {
            lines.removeAt(i)
            i--
            removed++
        }
        if (removed == 0) return content
        return lines.joinToString("\n").trim().replace(Regex("\n{3,}"), "\n\n")
    }

    /** 去掉选项块，正文只保留叙述部分，避免同一段内容出现两次。 */
    private data class BlockSpan(val start: MatchResult, val endIndex: Int)

    /** 从后往前定位真正的块：行首起始、块体不过长、正文里没有 Markdown 标题。 */
    private fun locateBlock(content: String): BlockSpan? {
        startRegex.findAll(content).toList().asReversed().forEach { match ->
            if (!isAtLineStart(content, match.range.first)) return@forEach
            val endIndex = content.indexOf(END_TAG, match.range.last + 1)
            if (endIndex < 0) return@forEach
            val body = content.substring(match.range.last + 1, endIndex)
            if (body.length > MAX_BLOCK_CHARS) return@forEach
            if (body.lineSequence().any { it.trimStart().startsWith("#") }) return@forEach
            return BlockSpan(match, endIndex)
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

    fun stripBlock(content: String): String {
        val span = locateBlock(content) ?: return content
        return (content.removeRange(span.start.range.first, span.endIndex + END_TAG.length))
            .trim()
            .replace(Regex("\n{3,}"), "\n\n")
    }
}
