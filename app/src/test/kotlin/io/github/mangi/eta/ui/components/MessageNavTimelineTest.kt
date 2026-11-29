package io.github.mangi.eta.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息定位的动作时间线：纯指令判定、标题截断、相邻指令合并。
 */
class MessageNavTimelineTest {
    @Test
    fun directivePromptsAreDetected() {
        assertTrue(isDirectivePrompt("推"))
        assertTrue(isDirectivePrompt("继续"))
        assertTrue(isDirectivePrompt("提交"))
        assertTrue(isDirectivePrompt("可以"))
        assertTrue(isDirectivePrompt("好行"))
    }

    @Test
    fun informativePromptsAreNotDirectives() {
        assertFalse(isDirectivePrompt("这个侧栏修改还是回到以前的吧"))
        assertFalse(isDirectivePrompt("为什么我说会话是成功了的"))
        assertFalse(isDirectivePrompt(""))
    }

    @Test
    fun titleCutsAtSentenceEnd() {
        assertEquals("要不要我把常见操作映射成中文短标签", messageNavTitle("要不要我把常见操作映射成中文短标签？另外还有别的"))
    }

    @Test
    fun titleTakesFirstNonBlankLine() {
        assertEquals("第一行内容", messageNavTitle("\n\n第一行内容\n第二行"))
    }

    @Test
    fun directiveRowTitleShowsRepeatCount() {
        assertEquals("推 ×2（第 3、4 轮）", directiveRowTitle(listOf("推", "推"), listOf(3, 4)))
    }

    @Test
    fun singleRoundDirectiveHasNoRoundSuffix() {
        assertEquals("可以", directiveRowTitle(listOf("可以"), listOf(5)))
    }

    @Test
    fun adjacentDirectivesMergeIntoOneRow() {
        val items = buildMessageNavItems(
            listOf(
                "u1" to "改一下侧栏逻辑",
                "u2" to "推",
                "u3" to "推",
                "u4" to "然后再看看图片排序",
            ),
        )
        assertEquals(3, items.size)
        assertEquals("改一下侧栏逻辑", items[0].title)
        assertEquals("推 ×2（第 2、3 轮）", items[1].title)
        // 合并行点击应落回该组第一条消息。
        assertEquals("u2", items[1].messageId)
        assertEquals("然后再看看图片排序", items[2].title)
    }

    @Test
    fun nonAdjacentDirectivesStaySeparate() {
        val items = buildMessageNavItems(
            listOf(
                "u1" to "先看这个问题",
                "u2" to "推",
                "u3" to "这里又发现一个新问题",
                "u4" to "推",
            ),
        )
        assertEquals(4, items.size)
        assertEquals("推", items[1].title)
        assertEquals("推", items[3].title)
    }

    @Test
    fun roundsFollowOriginalIndexes() {
        val items = buildMessageNavItems(
            listOf("u1" to "第一条", "u2" to "第二条"),
        )
        assertEquals(1, items[0].round)
        assertEquals(2, items[1].round)
    }
}
