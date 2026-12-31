package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.data.db.ConversationEntity
import io.github.mangi.eta.data.db.EtaDatabase
import java.util.UUID

/**
 * 支线会话的建与清理。
 *
 * 支线跑在真实会话里（复用消息存储、run 管理等现成机制），但标记为 branch，
 * 侧边栏不列出，只通过原会话里的支线卡片访问。
 */
internal object BranchLaneRepository {

    /** 创建一个隐藏的支线会话，返回会话 id。 */
    suspend fun createBranchConversation(
        context: Context,
        parentConversationId: String,
        title: String,
        modelId: String?,
        projectId: String? = null,
    ): String {
        val db = EtaDatabase.get(context.applicationContext)
        val now = System.currentTimeMillis()
        val branchId = "branch-${UUID.randomUUID()}-$parentConversationId"
        db.conversationDao().insertConversations(
            listOf(
                ConversationEntity(
                    id = branchId,
                    title = title.take(80),
                    thinkingEnabled = false,
                    modelId = modelId,
                    createdAt = now,
                    updatedAt = now,
                    projectId = projectId,
                    isBranch = true,
                ),
            ),
        )
        return branchId
    }

    /** 清理超期未更新的支线会话；[retentionMs] 为保留时长。 */
    suspend fun pruneExpiredBranches(context: Context, retentionMs: Long): Int {
        val db = EtaDatabase.get(context.applicationContext)
        val threshold = System.currentTimeMillis() - retentionMs
        return db.conversationDao().deleteExpiredBranches(threshold)
    }
}
