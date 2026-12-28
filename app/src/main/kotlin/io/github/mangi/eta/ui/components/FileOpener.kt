package io.github.mangi.eta.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 正文里出现的绝对路径打开器。
 *
 * 取得临时可读的 content:// URI 后交给系统选择器，由用户挑一个能接收的应用。
 * APK 单独走系统安装器。
 */
internal object FileOpener {

    fun open(context: Context, rawPath: String) {
        val path = rawPath.trim().trim('`', '"', '\'')
        val file = File(path)
        if (!file.exists()) {
            toast(context, "文件不存在：${file.name}")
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
        // APK 直接交给系统安装器，不弹系统选择器。
        if (extension == "apk") {
            if (openInstaller(context, uri)) return
            toast(context, "没有可打开安装包的应用")
            return
        }
        val mime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "*/*"
        if (openWithChooser(context, uri, mime)) return
        toast(context, "没有可打开该文件的应用")
    }

    /** APK 直接唤起系统安装器，不经过选择器。 */
    private fun openInstaller(context: Context, uri: Uri): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    private fun openWithChooser(context: Context, uri: Uri, mime: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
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
        .map { it.value.trimEnd('.', ',', ';', '；', ')', '）', '。', '`', '"', '\'') }
        // 末段必须像个文件名，避免把 /data/data/xxx 这种目录当成可点文件。
        .filter { path -> path.substringAfterLast('/').contains('.') }
        .distinct()
        .take(MAX_PATH_CHIPS)
        .toList()

/** 按扩展名挑一个能一眼认出的图标。 */
private fun pathSymbol(name: String): VariableSymbol = when (name.substringAfterLast('.', "").lowercase()) {
    "html", "htm", "md", "json", "kt", "java", "py", "js", "ts", "css", "xml", "yml", "yaml", "sh", "txt" ->
        MiuixIcons.Symbol.Document
    "png", "jpg", "jpeg", "webp", "gif", "svg", "heic" -> MiuixIcons.Symbol.Image
    else -> MiuixIcons.Symbol.Document
}

/** 消息下方的路径胶囊：点一下打开文件，长按复制完整路径。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun MessagePathChips(
    paths: List<String>,
    modifier: Modifier = Modifier,
) {
    if (paths.isEmpty()) return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(10.dp)
    val colors = MiuixTheme.colorScheme
    FlowRow(
        modifier = modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        paths.forEach { path ->
            val name = path.substringAfterLast('/')
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(colors.surfaceContainer)
                    .border(0.5.dp, colors.dividerLine, shape)
                    .combinedClickable(
                        onClick = { FileOpener.open(context, path) },
                        onLongClick = {
                            clipboard.setText(AnnotatedString(path))
                            Toast.makeText(context, "已复制路径", Toast.LENGTH_SHORT).show()
                        },
                    )
                    .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = rememberSymbolPainter(pathSymbol(name)),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = name,
                    style = MiuixTheme.textStyles.footnote2,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
