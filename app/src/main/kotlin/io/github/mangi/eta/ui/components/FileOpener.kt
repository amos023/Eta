package io.github.mangi.eta.ui.components

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.core.content.FileProvider
import java.io.File
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 正文里出现的绝对路径打开器。
 *
 * 默认交给 NP 管理器（`com.wn.app.np`）；它没装、或者拒收这个 URI 时，
 * 退回系统默认选择器，再不行才提示。
 */
internal object FileOpener {
    /** 默认外部打开器：NP 管理器。 */
    const val DEFAULT_PACKAGE = "com.wn.app.np"

    fun open(context: Context, rawPath: String, preferredPackage: String = DEFAULT_PACKAGE) {
        val path = rawPath.trim().trim('`', '"', '\'')
        val file = File(path)
        if (!file.exists()) {
            toast(context, "文件不存在：${file.name}")
            return
        }
        if (file.isDirectory) {
            // 目录交给文件管理器；ACTION_VIEW 对目录基本没有接收方，退到直接启动该应用。
            if (openWith(context, android.net.Uri.fromFile(file), "*/*", preferredPackage)) return
            if (launchPackage(context, preferredPackage)) return
            toast(context, "没有可打开该目录的应用")
            return
        }
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Throwable) {
            null
        }
        if (uri == null) {
            toast(context, "无法读取该文件")
            return
        }
        val extension = file.extension.lowercase()
        // APK 交给系统安装器，不走第三方管理器：指定包名会把它塞进 NP 的界面里。
        if (extension == "apk") {
            if (openWith(context, uri, "application/vnd.android.package-archive", null)) return
            toast(context, "没有可打开安装包的应用")
            return
        }
        val mime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "*/*"
        if (openWith(context, uri, mime, preferredPackage)) return
        // 管理器不一定声明具体 MIME，换 */* 再试一次，避免掉进系统选择框。
        if (mime != "*/*" && openWith(context, uri, "*/*", preferredPackage)) return
        // 还是不行就把它整体拉起来，由用户在管理器内部定位，而不是弹选择器。
        if (launchPackage(context, preferredPackage)) return
        toast(context, "没有可打开该文件的应用")
    }

    /** 直接拉起指定应用（不指定文件），用于它不接受该 MIME 时兜底。 */
    private fun launchPackage(context: Context, pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun openWith(context: Context, uri: android.net.Uri, mime: String, pkg: String?): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!pkg.isNullOrBlank()) setPackage(pkg)
        }
        context.startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

/**
 * 正文里可点击的绝对路径。
 *
 * 字符集要放宽到 `+`、`(` 之类，否则 `Eta-v3.6.4+dbf4c85.apk` 会被截成
 * `Eta-v3.6.4`，点开就变成「文件不存在」。
 */
private val OPENABLE_PATH_PATTERN = Regex(
    """(?<![\w/])/(?:storage|sdcard|data|mnt|system|vendor)[^\s"'<>|*?（）()\[\]{}，。、；：！？]*""",
)

/** 最多展示几个路径胶囊，再多就该去会话文件里看了。 */
private const val MAX_PATH_CHIPS = 3

internal fun extractOpenablePaths(content: String): List<String> =
    OPENABLE_PATH_PATTERN.findAll(content)
        .map { it.value.trimEnd('.', ',', ';', '；', ')', '）', '。') }
        // 末段必须像个文件名，避免把 /data/data/xxx 这种目录当成可点文件。
        .filter { path -> path.substringAfterLast('/').contains('.') }
        .distinct()
        .take(MAX_PATH_CHIPS)
        .toList()

/** 消息下方的路径胶囊：点一下直接用外部应用打开。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessagePathChips(
    paths: List<String>,
    modifier: Modifier = Modifier,
) {
    if (paths.isEmpty()) return
    val context = LocalContext.current
    FlowRow(
        modifier = modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        paths.forEach { path ->
            val name = path.substringAfterLast('/')
            Text(
                text = name,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable { FileOpener.open(context, path) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
