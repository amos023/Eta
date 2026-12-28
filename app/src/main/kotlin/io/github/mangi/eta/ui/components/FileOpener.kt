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
 * 已装第三方管理器时直接交给它：同时装 NP 与 MT 时优先 NP 管理器（`com.wn.app.np`），
 * 只装了 MT 管理器（`bin.mt.plus`）就用 MT；两者都没装才弹系统「打开方式」选择器。
 * APK 一律交给系统安装器。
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
        val file = File(path)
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
        for (opener in openers) {
            // 直接交给选中的管理器：系统会在包内按 MIME 匹配对应界面（NP 有各类预览页）。
            if (openWith(context, uri, mime, opener)) return
            if (opener == NP_PACKAGE && locateInManager(context, file)) return
        }
        // 两个管理器都没装，或管理器拒收该文件：交给系统选择器。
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

    /** 最后一档：打开不了就让 NP 定位到文件所在位置，而不是只弹一句提示。 */
    private fun locateInManager(context: Context, file: File): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(NP_PACKAGE, "player.normal.np.activity.NPLocateActivity")
            setDataAndType(Uri.fromFile(file), "*/*")
            putExtra("path", file.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
