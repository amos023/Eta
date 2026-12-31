package io.github.mangi.eta.ui.components.chat

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap

/**
 * 多选选项卡的勾选草稿（仅存内存，不进输入框）。
 * - 勾选变化实时写入 [selectedByMessageId]，让已滚出视口再回来的选项卡也能恢复勾选状态；
 * - 点选项卡「确认」由选项卡自己提交并清空草稿；
 * - 点输入框发送时由 [consumeLatest] 取走最近一次勾选的选项，拼在输入文字前面一起发送。
 */
internal object OptionSelectionDraftStore {
    private val selectedByMessageId: SnapshotStateMap<String, List<String>> = mutableStateMapOf()
    private val insertionOrder = mutableListOf<String>()

    fun update(messageId: String, options: List<String>) {
        if (options.isEmpty()) {
            clear(messageId)
            return
        }
        if (messageId !in selectedByMessageId) insertionOrder.remove(messageId)
        insertionOrder.add(messageId)
        selectedByMessageId[messageId] = options
    }

    fun selectionOf(messageId: String): List<String> = selectedByMessageId[messageId].orEmpty()

    fun clear(messageId: String) {
        if (selectedByMessageId.remove(messageId) != null) {
            insertionOrder.remove(messageId)
        }
    }

    /** 取出最近一张多选选项卡的勾选草稿并清空；没有则返回空列表。 */
    fun consumeLatest(): List<String> {
        val lastKey = insertionOrder.lastOrNull() ?: return emptyList()
        val options = selectedByMessageId.remove(lastKey).orEmpty()
        insertionOrder.remove(lastKey)
        return options
    }
}
