package io.github.mangi.eta.ui.components

import android.content.Context
import android.media.MediaScannerConnection
import java.io.File

/**
 * 相册索引刷新。
 *
 * 系统照片选择器读的是 MediaStore 索引，刚截的图往往还没被扫描进去，
 * 于是选图界面里要等一会儿才出现，甚至得退出重进。
 * 启动选择器前把最近的截图补扫一次，能把这几十秒的等待消掉。
 */
internal object MediaScanRefresher {
    /** 只补扫最近这段时间内新增的文件，避免扫全库。 */
    private const val LOOKBACK_MILLIS = 10 * 60 * 1000L

    /** 一次最多补扫多少个文件。 */
    private const val MAX_SCAN_FILES = 24

    private val screenshotDirs = listOf(
        "/storage/emulated/0/Pictures/Screenshots",
        "/storage/emulated/0/DCIM/Screenshots",
        "/storage/emulated/0/Pictures/截图",
        "/storage/emulated/0/DCIM/截图",
    )

    fun scanRecentScreenshots(context: Context) {
        val cutoff = System.currentTimeMillis() - LOOKBACK_MILLIS
        val paths = screenshotDirs.asSequence()
            .map(::File)
            .filter { it.isDirectory }
            .flatMap { dir ->
                dir.listFiles()
                    ?.asSequence()
                    ?.filter { it.isFile && it.lastModified() >= cutoff }
                    ?.map { it.absolutePath }
                    ?: emptySequence()
            }
            .take(MAX_SCAN_FILES)
            .toList()
        if (paths.isEmpty()) return
        runCatching {
            MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
        }
    }
}
