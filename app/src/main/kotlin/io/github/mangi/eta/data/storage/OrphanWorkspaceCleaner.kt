package io.github.mangi.eta.data.storage

import android.content.Context
import io.github.mangi.eta.data.db.EtaDatabase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 孤立工作区清理。
 *
 * 删除会话只删数据库记录，`conversations/projects/<标题>--conv-<id>/` 会原样留在磁盘上，
 * 而且删掉会话后已经没有入口能再进那个目录。这里提供「扫描 + 手动清理」，
 * 只在用户明确确认后删除，不做后台自动清理。
 */
internal object OrphanWorkspaceCleaner {
    private const val CONVERSATION_MARKER = "--conv-"

    /** 一次扫描的结果；[directories] 为空表示没有可清理的目录。 */
    internal data class Report(
        val directories: List<File>,
        val bytes: Long,
    ) {
        val count: Int get() = directories.size
        val megabytes: Long get() = bytes / (1024L * 1024L)
    }

    /**
     * 扫描孤立工作区：目录名里带 `--conv-<id>` 且该 id 已不在会话表里。
     *
     * 没有该标记的目录一律不动——它可能是用户自己放进工作区的文件。
     */
    suspend fun scan(context: Context): Report = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val liveIds = runCatching {
            EtaDatabase.get(appContext).conversationDao().conversationIndex().mapTo(mutableSetOf()) { it.id }
        }.getOrElse { return@withContext Report(emptyList(), 0L) }
        val root = File(File(appContext.filesDir, "conversations"), "projects")
        val orphans = root.listFiles()
            ?.filter { it.isDirectory }
            ?.filter { directory ->
                val id = conversationIdOf(directory.name) ?: return@filter false
                id !in liveIds
            }
            .orEmpty()
        Report(directories = orphans, bytes = orphans.sumOf { sizeOf(it) })
    }

    /** 删除扫描出来的目录，返回实际删除的个数。 */
    suspend fun delete(report: Report): Int = withContext(Dispatchers.IO) {
        report.directories.count { directory -> directory.deleteRecursively() }
    }

    private fun conversationIdOf(directoryName: String): String? {
        val index = directoryName.lastIndexOf(CONVERSATION_MARKER)
        if (index < 0) return null
        return directoryName.substring(index + CONVERSATION_MARKER.length).takeIf { it.isNotBlank() }
    }

    private fun sizeOf(file: File): Long = when {
        file.isFile -> file.length()
        else -> file.listFiles()?.sumOf(::sizeOf) ?: 0L
    }
}
