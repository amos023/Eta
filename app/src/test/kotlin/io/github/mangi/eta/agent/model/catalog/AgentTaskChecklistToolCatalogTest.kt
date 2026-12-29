package io.github.mangi.eta.agent.model.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentTaskChecklistToolCatalogTest {
    @Test
    fun parseArgumentsNormalizesStatusesAndSingleInProgress() {
        val json = """
            {
              "title": "分步骤执行目标",
              "items": [
                {"title": "确认当前任务目标", "detail": "看清用户到底要什么", "status": "completed"},
                {"title": "拆解步骤", "status": "in_progress"},
                {"title": "执行并更新", "status": "running"},
                "收尾验证"
              ]
            }
        """.trimIndent()

        val state = checkNotNull(AgentTaskChecklistToolCatalog.parseArguments(json))
        assertEquals("分步骤执行目标", state.title)
        assertEquals(4, state.total)
        assertEquals(1, state.completed)
        assertEquals(1, state.items.count { it.status == TaskItemStatus.IN_PROGRESS })
        assertEquals("拆解步骤", state.activeItem?.title)
        assertEquals(TaskItemStatus.PENDING, state.items[3].status)
        assertFalse(state.allCompleted)
    }

    @Test
    fun encodeDecodeRoundTripPreservesItems() {
        val state = checkNotNull(
            AgentTaskChecklistToolCatalog.parseArguments(
                """{"title":"t","items":[{"title":"a","status":"pending"},{"title":"b","status":"in_progress"}]}""",
            ),
        )
        val encoded = AgentTaskChecklistToolCatalog.encode(state)
        val decoded = AgentTaskChecklistToolCatalog.decode(encoded)

        assertEquals(state, decoded)
        assertNull(AgentTaskChecklistToolCatalog.decode("{\"items\":[]}"))
    }

    @Test
    fun invalidOrEmptyItemsReturnsNullAndErrorResult() {
        assertNull(AgentTaskChecklistToolCatalog.parseArguments("""{"items":[]}"""))
        assertNull(AgentTaskChecklistToolCatalog.parseArguments("""{"title":"x"}"""))
        assertTrue(AgentTaskChecklistToolCatalog.resultJson(null).contains("\"ok\":false"))
    }

    @Test
    fun allCompletedStateHasFullProgressAndNoNextWorkTitle() {
        val state = checkNotNull(
            AgentTaskChecklistToolCatalog.parseArguments(
                """{"items":[{"title":"a","status":"done"},{"title":"b","status":"completed"}]}""",
            ),
        )
        assertTrue(state.allCompleted)
        assertEquals(1f, state.progress)
        assertNotNull(AgentTaskChecklistToolCatalog.resultJson(state))
        assertTrue(AgentTaskChecklistToolCatalog.resultJson(state).contains("\"all_completed\":true"))
    }
}
