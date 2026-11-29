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
    /** 会话 id 前缀，与 AgentAppState.newConversationId() 保持一致。 */
    private const val CONVERSATION_ID_PREFIX = "conv-"

    /** 一个孤立工作区：目录与它占用的字节数，用于在确认框里逐条列出。 */
    internal data class Orphan(
        val directory: File,
        val bytes: Long,
    ) {
        /** 目录名去掉会话 id 后缀，只留当初的会话标题，便于辨认。 */
        val label: String get() = directory.name.substringBeforeLast("--").ifBlank { directory.name }
        val megabytes: Long get() = bytes / (1024L * 1024L)
    }

    /** 一次扫描的结果；[orphans] 为空表示没有可清理的目录。 */
    internal data class Report(
        val orphans: List<Orphan>,
    ) {
        val count: Int get() = orphans.size
        val bytes: Long get() = orphans.sumOf { it.bytes }
        val megabytes: Long get() = bytes / (1024L * 1024L)
    }

    /**
     * 扫描孤立工作区：目录名里带 `--conv-<id>` 且该 id 已不在会话表里。
     *
     * 没有该标记的目录一律不动——它可能是用户自己放进工作区的文件。
     */
    suspend fun scan(context: Context): Report = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        // 读不到会话表时直接抛出，由界面提示“扫描失败”。
        // 之前吞掉异常返回空列表，结果和「没有孤儿」长得一模一样，问题被藏住了。
        val liveIds = EtaDatabase.get(appContext).conversationDao()
            .conversationIndex()
            .mapTo(mutableSetOf()) { it.id }
        val orphans = workspaceRoots(appContext.filesDir)
            .flatMap { root -> root.listFiles()?.toList().orEmpty() }
            .filter { it.isDirectory }
            .filter { directory ->
                val id = conversationIdOf(directory.name) ?: return@filter false
                id !in liveIds
            }
            .map { directory -> Orphan(directory = directory, bytes = sizeOf(directory)) }
            .sortedByDescending { it.bytes }
        Report(orphans = orphans)
    }

    /** 删除扫描出来的目录，返回实际删除的个数。 */
    suspend fun delete(report: Report): Int = withContext(Dispatchers.IO) {
        report.orphans.count { orphan -> orphan.directory.deleteRecursively() }
    }

    /**
     * 目录名 → 会话 id。
     *
     * 目录名形如 `<标题>--conv-<uuid>`，而会话 id 本身就是 `conv-<uuid>`，
     * 所以要从 `--` 之后整段取，不能从 `--conv-` 之后取——那样会丢掉 `conv-`，
     * 与数据库里的 id 永远对不上，扫描结果恒为「没有孤儿」。
     */
    /**
     * 工作区可能落在三个位置，必须都扫：
     *
     * - `terminal-user/conversations/projects`：当前普通环境（TerminalPrivateStorage 默认）
     * - `terminal/conversations/projects`：旧版位置，升级后仍可能残留
     * - `conversations/projects`：早期版本
     *
     * 只扫最后那个会一个都找不到——这正是之前「扫描不出」的原因。
     */
    private fun workspaceRoots(filesDir: File): List<File> = listOf(
        File(File(filesDir, "terminal-user/conversations"), "projects"),
        File(File(filesDir, "terminal/conversations"), "projects"),
        File(File(filesDir, "conversations"), "projects"),
    ).filter { it.isDirectory }

    private fun conversationIdOf(directoryName: String): String? {
        val index = directoryName.lastIndexOf("--")
        if (index < 0) return null
        val id = directoryName.substring(index + 2).trim()
        return id.takeIf { it.startsWith(CONVERSATION_ID_PREFIX) && it.length > CONVERSATION_ID_PREFIX.length }
    }

    private fun sizeOf(file: File): Long = when {
        file.isFile -> file.length()
        else -> file.listFiles()?.sumOf(::sizeOf) ?: 0L
    }
}
