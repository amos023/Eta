package io.github.mangi.eta.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选项解析：三条识别路径（选项块 / 编号列表 / 问句）与选择模式规则。
 *
 * 这些规则全是纯字符串处理，之前在真机上反复翻车，用测试钉住。
 */
class MessageOptionsParserTest {
    @Test
    fun mentionsOfTheTagInsideProseDoNotSwallowTheBody() {
        // 正文里讨论这个标记本身时，不能把中间整段文字吞成选项。
        val content = """
            解析规则里提到 `[[options]]` 是客户端的专用标记。
            1. 第一条正文列表
            2. 第二条正文列表
            [[options]]
            问题：选哪个
            - 甲
            - 乙
            [[/options]]
        """.trimIndent()

        val block = MessageOptionsParser.parse(content)
        assertNotNull(block)
        assertEquals(listOf("甲", "乙"), block!!.options)
        assertEquals("选哪个", block.question)

        val stripped = MessageOptionsParser.stripBlock(content)
        assertTrue(stripped.contains("第一条正文列表"))
        assertFalse(stripped.contains("[[options]]"))
    }

    @Test
    fun parsesExplicitBlock() {
        val block = MessageOptionsParser.parse(
            """
            [[options]]
            问题：要改哪一项？
            - 标题样式
            - 卡片间距
            [[/options]]
            """.trimIndent(),
        )
        assertNotNull(block)
        assertEquals("要改哪一项？", block!!.question)
        assertEquals(listOf("标题样式", "卡片间距"), block.options)
        assertFalse(block.multiSelect)
        assertFalse(block.fromFallback)
    }

    /** 显式标了 multi 就按多选；「两项恒单选」只适用于没有标 multi 的情况。 */
    @Test
    fun explicitMultiTagWinsEvenWithTwoOptions() {
        val block = MessageOptionsParser.parse(
            """
            [[options:multi]]
            问题：选一个
            - A
            - B
            [[/options]]
            """.trimIndent(),
        )
        assertNotNull(block)
        assertTrue(block!!.multiSelect)
    }

    @Test
    fun moreThanTwoOptionsBecomeMultiSelect() {
        val block = MessageOptionsParser.parse(
            """
            [[options]]
            - A
            - B
            - C
            [[/options]]
            """.trimIndent(),
        )
        assertNotNull(block)
        assertTrue(block!!.multiSelect)
    }

    @Test
    fun fillerOptionsAreDropped() {
        val block = MessageOptionsParser.parse(
            """
            [[options]]
            - 打包并推送
            - 只打包装机
            - 先继续改
            [[/options]]
            """.trimIndent(),
        )
        assertNotNull(block)
        assertEquals(listOf("打包并推送", "只打包装机"), block!!.options)
        // 去掉填充项后只剩两项，应该回到单选。
        assertFalse(block.multiSelect)
    }

    @Test
    fun blockWithOnlyOneRealOptionIsDiscarded() {
        assertNull(
            MessageOptionsParser.parse(
                """
                [[options]]
                - 唯一选项
                - 取消
                [[/options]]
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun numberedListAfterQuestionIsFallback() {
        val block = MessageOptionsParser.parseFallback(
            """
            先做哪个？
            1. 修测试
            2. 修 lint
            """.trimIndent(),
        )
        assertNotNull(block)
        assertEquals(listOf("修测试", "修 lint"), block!!.options)
        assertTrue(block.fromFallback)
    }

    @Test
    fun eitherOrQuestionSplitsIntoTwo() {
        val block = MessageOptionsParser.parseQuestionFallback("先做 A 还是先做 B？")
        assertNotNull(block)
        assertEquals(listOf("先做 A", "先做 B"), block!!.options)
        assertFalse(block.multiSelect)
    }

    @Test
    fun yesNoQuestionFromMarker() {
        val block = MessageOptionsParser.parseQuestionFallback("要不要我把常见操作映射成中文短标签？")
        assertNotNull(block)
        assertEquals(listOf("要", "先不用"), block!!.options)
    }

    @Test
    fun yesNoQuestionFromRequestWord() {
        val block = MessageOptionsParser.parseQuestionFallback("要我按这个方案做吗？")
        assertNotNull(block)
        assertEquals(listOf("好", "先不用"), block!!.options)
    }

    @Test
    fun plainMaQuestionWithoutRequestWordIsIgnored() {
        // 「这个你看到了吗」并不是让用户拍板，不该硬塞按钮。
        assertNull(MessageOptionsParser.parseQuestionFallback("这个你看到了吗？"))
    }

    @Test
    fun whQuestionWithoutYesNoMarkerIsIgnored() {
        assertNull(MessageOptionsParser.parseQuestionFallback("为什么这里会失败？"))
    }
}
