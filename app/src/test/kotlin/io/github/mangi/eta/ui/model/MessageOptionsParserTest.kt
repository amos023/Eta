package io.github.mangi.eta.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选项按钮已停用，只剩历史正文的清理逻辑：
 * 旧消息里的 `[[options]] ... [[/options]]` 要从显示内容中剥掉。
 */
class MessageOptionsParserTest {

    @Test
    fun stripsLegacyBlockFromHistory() {
        val content = """
            先做哪一步？

            [[options]]
            问题：先做哪一步
            - 先改解析
            - 先加工具
            [[/options]]
        """.trimIndent()

        val stripped = MessageOptionsParser.stripBlock(content)
        assertEquals("先做哪一步？", stripped)
    }

    @Test
    fun mentionsOfTheTagInsideProseAreNotTreatedAsBlockStart() {
        // 正文里讨论这个标记本身时，不能把中间整段文字当成块删掉。
        val content = """
            解析规则里提到 `[[options]]` 是历史遗留的标记。
            1. 第一条正文列表
            2. 第二条正文列表
            [[options]]
            问题：选哪个
            - 甲
            - 乙
            [[/options]]
        """.trimIndent()

        val stripped = MessageOptionsParser.stripBlock(content)
        assertTrue(stripped.contains("1. 第一条正文列表"))
        assertTrue(stripped.contains("2. 第二条正文列表"))
        // 正文里讨论字面量是正常内容，保留；只要求块本身被剥掉。
        assertFalse(stripped.contains("[[/options]]"))
        assertFalse(stripped.contains("选哪个"))
    }

    @Test
    fun leavesPlainContentUntouched() {
        val content = "这一段没有选项块，应当原样返回。"
        assertEquals(content, MessageOptionsParser.stripBlock(content))
    }
}
