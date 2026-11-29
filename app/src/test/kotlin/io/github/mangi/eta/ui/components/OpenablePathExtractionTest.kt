package io.github.mangi.eta.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文里可点击路径的提取规则。
 *
 * 之前的 bug 出在字符集：漏了 `+`，把 `Eta-v3.6.4+dbf4c85.apk` 截成了 `Eta-v3.6.4`，
 * 点开变成「文件不存在」。
 */
class OpenablePathExtractionTest {
    @Test
    fun keepsPlusSignInFileName() {
        val paths = extractOpenablePaths(
            "包在 /storage/emulated/0/工作项目/Eta/测试/Eta-v3.6.4+dbf4c85.apk 里",
        )
        assertEquals(1, paths.size)
        assertEquals("/storage/emulated/0/工作项目/Eta/测试/Eta-v3.6.4+dbf4c85.apk", paths[0])
    }

    @Test
    fun ignoresDirectoriesWithoutExtension() {
        // /data/data/xxx 这种目录不该变成可点文件。
        assertTrue(extractOpenablePaths("目录是 /data/data/io.github.mangi.eta/files").isEmpty())
    }

    @Test
    fun supportsOtherRoots() {
        val paths = extractOpenablePaths("看 /sdcard/Download/report.pdf 和 /data/local/tmp/a.apk")
        assertEquals(2, paths.size)
    }

    @Test
    fun trimsTrailingPunctuation() {
        val paths = extractOpenablePaths("文件：/storage/emulated/0/a.png。")
        assertEquals(listOf("/storage/emulated/0/a.png"), paths)
    }

    @Test
    fun capsAtThreeEntries() {
        val text = (1..6).joinToString(" ") { "/storage/emulated/0/f$it.png" }
        assertEquals(3, extractOpenablePaths(text).size)
    }

    @Test
    fun deduplicatesRepeatedPaths() {
        val paths = extractOpenablePaths("/storage/emulated/0/a.png 和 /storage/emulated/0/a.png")
        assertEquals(1, paths.size)
    }
}
