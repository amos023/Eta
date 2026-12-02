package io.github.mangi.eta.ui.app

import android.content.Context
import io.github.mangi.eta.data.db.EtaDatabase
import io.github.mangi.eta.ui.model.MessageOptionsParser
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一次性清理：把历史正文里遗留的 `[[options]]` 块真正从库里删掉。
 *
 * 之前只在渲染时剥，库里仍然留着，换哪个渲染分支、导出或备份都会带出去。
 * 这里按消息逐条还原（正文可能是分片存储）、清理、再写回，成功后落一个标记文件避免重复跑。
 */
internal object LegacyOptionBlockPurge {

    private const val MARKER = "legacy_option_blocks_purged.v1"

    suspend fun runIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val marker = File(context.filesDir, MARKER)
        if (marker.exists()) return@withContext
        runCatching {
            val dao = EtaDatabase.get(context).conversationDao()
            dao.messageRows().forEach { row ->
                val restored = runCatching { dao.restoreMessage(row) }.getOrNull() ?: return@forEach
                if (!restored.content.contains("[[options]]")) return@forEach
                val cleaned = MessageOptionsParser.stripBlock(restored.content)
                if (cleaned == restored.content) return@forEach
                runCatching { dao.replaceMessageContent(row.id, cleaned) }
            }
            marker.writeText("ok")
        }
    }
}
