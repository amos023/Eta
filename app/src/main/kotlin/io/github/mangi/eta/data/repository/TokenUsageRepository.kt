package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.agent.subagent.SubagentActivitySnapshot
import io.github.mangi.eta.data.db.EtaDatabase
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 用量统计的时间范围；消息时间戳为空的历史消息只计入「全部」。 */
internal enum class TokenUsageRange(val label: String) {
    Today("今天"),
    Week("近 7 天"),
    Month("近 30 天"),
    All("全部"),
    ;

    fun sinceMillis(now: Long = System.currentTimeMillis()): Long = when (this) {
        All -> 0L
        Today -> startOfDay(now)
        Week -> startOfDay(now) - 6 * DAY_MILLIS
        Month -> startOfDay(now) - 29 * DAY_MILLIS
    }

    private fun startOfDay(millis: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = millis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}

/**
 * 单个会话的累计用量。
 *
 * 数据直接来自 `conversation_messages` 的 token 列，压缩只给旧消息打归档标记、不删行，
 * 所以这里的数字跨压缩只增不减。子智能体用量记在 tool 消息的快照 JSON 里，单独补上。
 */
internal data class ConversationTokenUsage(
    val conversationId: String,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int,
    val inputTokens: Long,
    val cachedTokens: Long,
    val cacheWriteTokens: Long,
    val outputTokens: Long,
    val reasoningTokens: Long,
    val subagentInputTokens: Long,
    val subagentOutputTokens: Long,
) {
    val totalTokens: Long
        get() = inputTokens + outputTokens + subagentInputTokens + subagentOutputTokens

    /** 与输入框右下角统计卡同一口径：缓存读取 ÷ 输入合计。 */
    val cacheHitRatio: Double?
        get() {
            val prompt = inputTokens + subagentInputTokens
            if (prompt <= 0L || cachedTokens <= 0L) return null
            return cachedTokens.toDouble() / prompt.toDouble()
        }
}

/** 按项目（会话分组）聚合的用量；groupId 为空表示未分组。 */
internal data class ProjectTokenUsage(
    val groupId: String,
    val name: String,
    val conversationCount: Int,
    val messageCount: Int,
    val inputTokens: Long,
    val cachedTokens: Long,
    val outputTokens: Long,
    val subagentInputTokens: Long,
    val subagentOutputTokens: Long,
) {
    val totalTokens: Long
        get() = inputTokens + outputTokens + subagentInputTokens + subagentOutputTokens

    val cacheHitRatio: Double?
        get() {
            val prompt = inputTokens + subagentInputTokens
            if (prompt <= 0L || cachedTokens <= 0L) return null
            return cachedTokens.toDouble() / prompt.toDouble()
        }
}

/** 全部会话的汇总，页面顶部卡片直接展示。 */
internal data class TokenUsageOverview(
    val conversations: List<ConversationTokenUsage>,
    val projects: List<ProjectTokenUsage>,
    val totalTokens: Long,
    val inputTokens: Long,
    val cachedTokens: Long,
    val cacheWriteTokens: Long,
    val outputTokens: Long,
    val reasoningTokens: Long,
    val subagentInputTokens: Long,
    val subagentOutputTokens: Long,
    val messageCount: Int,
) {
    val cacheHitRatio: Double?
        get() {
            val prompt = inputTokens + subagentInputTokens
            if (prompt <= 0L || cachedTokens <= 0L) return null
            return cachedTokens.toDouble() / prompt.toDouble()
        }

    companion object {
        val Empty = TokenUsageOverview(
            conversations = emptyList(),
            projects = emptyList(),
            totalTokens = 0L,
            inputTokens = 0L,
            cachedTokens = 0L,
            cacheWriteTokens = 0L,
            outputTokens = 0L,
            reasoningTokens = 0L,
            subagentInputTokens = 0L,
            subagentOutputTokens = 0L,
            messageCount = 0,
        )
    }
}

internal object TokenUsageRepository {

    suspend fun overview(
        context: Context,
        range: TokenUsageRange = TokenUsageRange.All,
    ): TokenUsageOverview = withContext(Dispatchers.IO) {
        val dao = EtaDatabase.get(context.applicationContext).conversationDao()
        val since = range.sinceMillis()
        val usageRows = dao.tokenUsageRows(since)
        if (usageRows.isEmpty()) return@withContext TokenUsageOverview.Empty

        val subagentInput = HashMap<String, Long>()
        val subagentOutput = HashMap<String, Long>()
        dao.subagentSnapshots(since).forEach { row ->
            val usage = SubagentActivitySnapshot.decode(row.content)?.usage ?: return@forEach
            subagentInput[row.conversationId] = (subagentInput[row.conversationId] ?: 0L) + usage.inputTokens
            subagentOutput[row.conversationId] = (subagentOutput[row.conversationId] ?: 0L) + usage.outputTokens
        }

        val index = dao.conversationIndex().associateBy { it.id }
        val conversations = usageRows.map { row ->
            val meta = index[row.conversationId]
            ConversationTokenUsage(
                conversationId = row.conversationId,
                title = meta?.title?.takeIf { it.isNotBlank() } ?: "未命名会话",
                updatedAt = meta?.updatedAt ?: 0L,
                messageCount = row.messageCount,
                inputTokens = row.inputTokens,
                cachedTokens = row.cachedTokens,
                cacheWriteTokens = row.cacheWriteTokens,
                outputTokens = row.outputTokens,
                reasoningTokens = row.reasoningTokens,
                subagentInputTokens = subagentInput[row.conversationId] ?: 0L,
                subagentOutputTokens = subagentOutput[row.conversationId] ?: 0L,
            )
        }.sortedByDescending { it.totalTokens }

        val groupMap = dao.conversationGroupRows().associateBy { it.conversationId }
        val projects = conversations
            .groupBy { conversation ->
                groupMap[conversation.conversationId]?.groupId?.takeIf { it.isNotBlank() } ?: ""
            }
            .map { (groupId, items) ->
                ProjectTokenUsage(
                    groupId = groupId,
                    name = if (groupId.isEmpty()) {
                        "未分组"
                    } else {
                        groupMap[items.first().conversationId]?.groupName?.takeIf { it.isNotBlank() } ?: "未分组"
                    },
                    conversationCount = items.size,
                    messageCount = items.sumOf { it.messageCount },
                    inputTokens = items.sumOf { it.inputTokens },
                    cachedTokens = items.sumOf { it.cachedTokens },
                    outputTokens = items.sumOf { it.outputTokens },
                    subagentInputTokens = items.sumOf { it.subagentInputTokens },
                    subagentOutputTokens = items.sumOf { it.subagentOutputTokens },
                )
            }
            .sortedByDescending { it.totalTokens }

        TokenUsageOverview(
            conversations = conversations,
            projects = projects,
            totalTokens = conversations.sumOf { it.totalTokens },
            inputTokens = conversations.sumOf { it.inputTokens },
            cachedTokens = conversations.sumOf { it.cachedTokens },
            cacheWriteTokens = conversations.sumOf { it.cacheWriteTokens },
            outputTokens = conversations.sumOf { it.outputTokens },
            reasoningTokens = conversations.sumOf { it.reasoningTokens },
            subagentInputTokens = conversations.sumOf { it.subagentInputTokens },
            subagentOutputTokens = conversations.sumOf { it.subagentOutputTokens },
            messageCount = conversations.sumOf { it.messageCount },
        )
    }
}
