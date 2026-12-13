package io.github.mangi.eta.data.db

import androidx.room.ColumnInfo

/** 单个会话的 token 汇总行；已归档消息仍参与统计，所以压缩不会让数字变小。 */
internal data class ConversationTokenUsageRow(
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "input_tokens") val inputTokens: Long,
    @ColumnInfo(name = "cached_tokens") val cachedTokens: Long,
    @ColumnInfo(name = "cache_write_tokens") val cacheWriteTokens: Long,
    @ColumnInfo(name = "output_tokens") val outputTokens: Long,
    @ColumnInfo(name = "reasoning_tokens") val reasoningTokens: Long,
    @ColumnInfo(name = "message_count") val messageCount: Int,
)

/** 子智能体工具消息的原始 content，需要还原分块后才能解析出用量。 */
internal data class SubagentSnapshotRow(
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val id: String,
    val content: String,
)

/** 会话归属：group_id 为空表示未分组。 */
internal data class ConversationGroupRow(
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "group_id") val groupId: String?,
    @ColumnInfo(name = "group_name") val groupName: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
)
