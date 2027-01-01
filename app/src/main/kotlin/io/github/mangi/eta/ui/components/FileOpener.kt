package io.github.mangi.eta.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.widthIn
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
import io.github.mangi.eta.agent.terminal.TerminalExecutionContext
import io.github.mangi.eta.agent.terminal.androidPathOf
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
 * 已装第三方管理器时直接交给它：同时装 NP 与 MT 时优先 NP 管理器（`com.wn.app.np`）。
 * 非 APK 文件在 NP 里按类型显式指定对应的预览/查看页（NP 多个通用入口过滤器重叠，
 * 只 setPackage 会再弹一次选择或落到非预览页）；没有专用预览页的格式直接走 NP 或 MT 的定位，
 * 不弹系统「打开方式」选择器。APK 一律交给系统安装器。
 */
internal object FileOpener {
    /** 首选外部打开器：NP 管理器。 */
    const val NP_PACKAGE = "com.wn.app.np"

    /** 次选外部打开器：MT 管理器。 */
    const val MT_PACKAGE = "bin.mt.plus"

    /** 兼容旧名：默认打开器仍是 NP 管理器。 */
    const val DEFAULT_PACKAGE = NP_PACKAGE

    fun open(context: Context, rawPath: String) {
        val path = rawPath.trim().trim('`', '"', '\'')
        val file = File(resolveWorkspaceHostPath(context, path))
        if (!file.exists()) {
            toast(context, "文件不存在：${file.name}")
            return
        }
        val openers = installedOpeners(context)
        if (file.isDirectory) {
            // 目录交给文件管理器；ACTION_VIEW 对目录基本没有接收方。
            for (pkg in openers) {
                if (openWith(context, Uri.fromFile(file), "*/*", pkg)) return
            }
            if (openRequester(context, Uri.fromFile(file), "*/*")) return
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
        // APK 交给系统安装器，不走第三方管理器：指定包名会把它塞进管理器的界面里。
        if (extension == "apk") {
            if (openWith(context, uri, "application/vnd.android.package-archive", null)) return
            toast(context, "没有可打开安装包的应用")
            return
        }
        val mime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "*/*"
        val npPreview = npPreviewComponent(extension)
        for (opener in openers) {
            if (opener == NP_PACKAGE) {
                if (npPreview != null) {
                    if (openNpComponent(context, npPreview, uri, mime)) return
                } else if (locateInManager(context, file, uri, NP_PACKAGE)) {
                    // 没有专用预览页的格式：直接让 NP 定位到文件所在目录。
                    return
                }
                continue
            }
            // MT：只有 NP 没装、或 NP 入口都失败时才走到。无专用预览页的格式同样直接定位。
            if (npPreview == null) {
                if (locateInManager(context, file, uri, MT_PACKAGE)) return
            } else if (openWith(context, uri, mime, opener)) {
                return
            }
        }
        // 两个管理器都没装，或它们的定位入口全部启动失败：最后才兜底系统选择器。
        if (openRequester(context, uri, mime)) return
        if (openWith(context, uri, mime, null)) return
        toast(context, "没有可打开该文件的应用")
    }

    /** 已安装的优选打开器：NP 优先，其次 MT；都没装返回空列表。 */
    private fun installedOpeners(context: Context): List<String> = buildList {
        if (isInstalled(context, NP_PACKAGE)) add(NP_PACKAGE)
        if (isInstalled(context, MT_PACKAGE)) add(MT_PACKAGE)
    }

    private fun isInstalled(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        true
    }.getOrDefault(false)

    /**
     * 让管理器直接定位到文件：NP 用专用的 NPLocateActivity；MT 没有独立定位页，用它导出的 OpenFileActivity。
     * data 传 FileProvider 的 content:// 避开 targetSdk 24+ 的 FileUriExposedException，同时带上真实路径 extra。
     */
    private fun locateInManager(context: Context, file: File, uri: Uri, pkg: String): Boolean {
        val className = if (pkg == NP_PACKAGE) {
            "player.normal.np.activity.NPLocateActivity"
        } else {
            "bin.mt.plus.OpenFileActivity"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, className)
            setDataAndType(uri, "*/*")
            putExtra("path", file.absolutePath)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 系统「打开方式」选择器。 */
    private fun openRequester(context: Context, uri: Uri, mime: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
        true
    } catch (_: Throwable) {
        false
    }

    /** 显式打开 NP 的指定预览页：显式组件不走 intent-filter 匹配，直接进对应预览。 */
    private fun openNpComponent(context: Context, component: ComponentName, uri: Uri, mime: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            this.component = component
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    /** NP 3.x 已导出且实测存在的预览/查看页（按扩展名分流）；返回 null 表示不强行塞进 NP。 */
    private fun npPreviewComponent(extension: String): ComponentName? {
        val activityClass = when (extension) {
            "pdf", "docx", "xlsx", "pptx",
            "epub", "mobi", "azw", "azw3", "fb2", "cbr", "cbz", "cbt", "cb7" ->
                "player.normal.np.activity.ExternalDocumentPreviewActivity"
            "md", "markdown", "mdown" -> "player.normal.np.activity.MarkdownPreviewActivity"
            "html", "htm" -> "player.normal.np.activity.HtmlPreviewActivity"
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "svg", "heic", "heif", "avif" ->
                "player.normal.np.activity.ExternalPhotoViewActivity"
            "psd" -> "player.normal.np.activity.ExternalPsdPreviewActivity"
            "tif", "tiff" -> "player.normal.np.activity.ExternalTiffPreviewActivity"
            "dng", "arw", "cr2", "raw" -> "player.normal.np.activity.ExternalRawPreviewActivity"
            "dds" -> "player.normal.np.activity.ExternalDdsPreviewActivity"
            "tga" -> "player.normal.np.activity.ExternalTgaPreviewActivity"
            "cdr" -> "player.normal.np.activity.ExternalCdrPreviewActivity"
            "mp3", "wav", "flac", "ogg", "m4a", "aac", "wma", "opus", "ape", "amr", "mka", "aif", "aiff", "mid", "midi" ->
                "player.normal.np.activity.ExternalMusicPreviewActivity"
            "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "mpg", "mpeg", "m4v", "ts", "m2ts", "3gp", "m3u8" ->
                "player.normal.np.player.VideoPlayerActivity"
            "dwg", "dxf" -> "player.normal.np.activity.CadPreviewActivity"
            "eml" -> "player.normal.np.activity.ExternalEmailPreviewActivity"
            "xps", "oxps" -> "player.normal.np.activity.ExternalXpsPreviewActivity"
            "json", "xml", "kt", "kts", "java", "py", "js", "ts", "jsx", "tsx", "css", "scss",
            "c", "cpp", "cc", "h", "hpp", "cs", "go", "rs", "rb", "php", "swift", "dart", "lua",
            "sh", "bash", "zsh", "bat", "cmd", "sql", "yml", "yaml", "toml", "ini", "conf", "cfg",
            "properties", "gradle", "pro", "log", "csv", "smali", "vue", "cmake", "env", "gitignore",
            "txt", "text" ->
                "player.normal.np.activity.EditActivity"
            else -> return null
        }
        return ComponentName(NP_PACKAGE, activityClass)
    }

    private fun openWith(context: Context, uri: Uri, mime: String, pkg: String?): Boolean = try {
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
 * 正文里可点击的绝对路径（含 Linux 终端的 /workspace 路径，打开时映射到宿主目录）。
 *
 * 字符集要放宽到 `+`、`(` 之类，否则 `Eta-v3.6.4+dbf4c85.apk` 会被截成
 * `Eta-v3.6.4`，点开就变成「文件不存在」。
 */
private val OPENABLE_PATH_PATTERN = Regex(
    """(?<![\w/])/(?:storage|sdcard|data|mnt|system|vendor|workspace)(?:/[^\s/<>|*?"\'（）()\[\]{}，。、；：！？]+(?: +[^\s/<>|*?"\'（）()\[\]{}，。、；：！？]+)*?)*?/[^\s/<>|*?"\'（）()\[\]{}，。、；：！？]+(?: +[^\s/<>|*?"\'（）()\[\]{}，。、；：！？]+)*\.(?:[A-Za-z][A-Za-z0-9]{0,9}|[0-9][A-Za-z]{1,8})(?=$|[\s，。、；：！？"\'`<>|*?（）()\[\]【】])""",
)

/** Linux 终端里的 /workspace 是挂载视图；点击时换算成 Android 宿主真实路径（含共享目录与 PRoot/chroot 映射）。 */
private fun resolveWorkspaceHostPath(context: Context, path: String): String {
    if (path != "/workspace" && !path.startsWith("/workspace/")) return path
    return runCatching {
        TerminalExecutionContext.capture(context).androidPathOf(path)
    }.getOrNull() ?: path
}

/** 最多展示几个路径胶囊，再多就该去会话文件里看了。 */

internal fun extractOpenablePaths(
    content: String,
    context: android.content.Context? = null,
): List<String> {
    val candidates = OPENABLE_PATH_PATTERN.findAll(content)
        .map { it.value.trimEnd('.', ',', ';', '；', ')', '）', '。', '`', '"', '\'') }
        // 正则已保证以文件扩展名收尾，目录与无扩展名文件不会出胶囊。
        .filter { path -> path.substringAfterLast('/').contains('.') }
        .distinct()
        .toList()
    // 按解析后的宿主真实路径去重：/workspace/... 与 /storage/... 可能指向同一文件，
    // 同时优先保留非 /workspace 的宿主路径用于打开与长按复制。
    val byHostPath = linkedMapOf<String, String>()
    for (path in candidates) {
        val hostPath = if (context != null) resolveWorkspaceHostPath(context, path) else path
        val exists = runCatching { File(hostPath).exists() }.getOrDefault(false)
        if (!exists) continue
        val existingDisplay = byHostPath[hostPath]
        val preferNew = path.startsWith("/storage/") || path.startsWith("/sdcard/")
        val currentIsWorkspace = existingDisplay?.startsWith("/workspace/") == true
        if (existingDisplay == null || (preferNew && currentIsWorkspace)) {
            byHostPath[hostPath] = path
        }
    }
    return byHostPath.values.toList()
}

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
        maxLines = 2,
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
                    modifier = Modifier.widthIn(max = 180.dp),
                )
            }
        }
    }
}
