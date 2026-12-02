package io.github.mangi.eta.ui.components

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.coui.CouiIcon
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import top.yukonga.miuix.kmp.basic.Icon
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

    /** 已知类型直接交给 NP 的专用预览页，省掉系统「打开方式」选择器。 */
    private val directComponents = mapOf(
        "html" to android.content.ComponentName(DEFAULT_PACKAGE, "player.normal.np.activity.HtmlPreviewActivity"),
        "htm" to android.content.ComponentName(DEFAULT_PACKAGE, "player.normal.np.activity.HtmlPreviewActivity"),
        "md" to android.content.ComponentName(DEFAULT_PACKAGE, "player.normal.np.activity.MarkdownPreviewActivity"),
        "markdown" to android.content.ComponentName(DEFAULT_PACKAGE, "player.normal.np.activity.MarkdownPreviewActivity"),
    )

    fun open(context: Context, rawPath: String, preferredPackage: String = DEFAULT_PACKAGE) {
        val path = rawPath.trim().trim('`', '"', '\'')
        val file = File(path)
        if (!file.exists()) {
            toast(context, "文件不存在：${file.name}")
            return
        }
        if (file.isDirectory) {
            // 目录交给文件管理器；ACTION_VIEW 对目录基本没有接收方。
            if (openWith(context, android.net.Uri.fromFile(file), "*/*", preferredPackage)) return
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
        // 优先 NP 的专用预览页（html / markdown）。
        directComponents[extension]?.let { component ->
            if (openComponent(context, uri, mime, component)) return
        }
        // 其余类型也直接打开：自己挑一个匹配的 activity，不再让系统弹「打开方式」。
        if (openDirect(context, uri, mime)) return
        if (openWith(context, uri, mime, preferredPackage)) return
        if (openWith(context, uri, mime, null)) return
        if (locateInManager(context, file)) return
        toast(context, "没有可打开该文件的应用")
    }

    /** 最后一档：打开不了就让 NP 定位到文件所在位置，而不是只弹一句提示。 */
    private fun locateInManager(context: Context, file: File): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            component = android.content.ComponentName(DEFAULT_PACKAGE, "player.normal.np.activity.NPLocateActivity")
            setDataAndType(android.net.Uri.fromFile(file), "*/*")
            putExtra("path", file.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 直接打开：在匹配的 activity 里优先选 NP，其次任意一个，跳过系统选择器。 */
    private fun openDirect(context: Context, uri: android.net.Uri, mime: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val resolved = runCatching {
            context.packageManager.queryIntentActivities(intent, 0)
        }.getOrNull().orEmpty()
        val target = resolved.firstOrNull { it.activityInfo.packageName == DEFAULT_PACKAGE }
            ?: resolved.firstOrNull()
            ?: return false
        val explicit = Intent(intent).apply {
            component = android.content.ComponentName(target.activityInfo.packageName, target.activityInfo.name)
        }
        return runCatching { context.startActivity(explicit) }.isSuccess
    }

    /** 指定组件的打开；组件不存在或拒收时返回 false，交回通用流程。 */
    private fun openComponent(
        context: Context,
        uri: android.net.Uri,
        mime: String,
        component: android.content.ComponentName,
    ): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            this.component = component
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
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
        .map { it.value.trimEnd('.', ',', ';', '；', ')', '）', '。', '`', '"', '\'') }
        // 末段必须像个文件名，避免把 /data/data/xxx 这种目录当成可点文件。
        .filter { path -> path.substringAfterLast('/').contains('.') }
        .distinct()
        .take(MAX_PATH_CHIPS)
        .toList()

/** 按扩展名挑一个能一眼认出的图标。 */
private fun pathIcon(name: String): ImageVector = when (name.substringAfterLast('.', "").lowercase()) {
    "html", "htm", "md", "json", "kt", "java", "py", "js", "ts", "css", "xml", "yml", "yaml", "sh", "txt" ->
        Icons.Rounded.Code
    "png", "jpg", "jpeg", "webp", "gif", "svg", "heic" -> Icons.Rounded.Image
    "pdf" -> Icons.Rounded.PictureAsPdf
    else -> Icons.Rounded.InsertDriveFile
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
    val isCoui = LocalUiStyle.current == AppearanceUiStyle.COUI
    val couiColors = CouiPageDefaults.themeColors(CouiTheme.isDark)
    val shape = RoundedCornerShape(10.dp)
    FlowRow(
        modifier = modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        paths.forEach { path ->
            val name = path.substringAfterLast('/')
            val pill = Modifier
                .clip(shape)
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, shape)
                .combinedClickable(
                    onClick = { FileOpener.open(context, path) },
                    onLongClick = {
                        clipboard.setText(AnnotatedString(path))
                        Toast.makeText(context, "已复制路径", Toast.LENGTH_SHORT).show()
                    },
                )
                .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
            Row(
                modifier = pill,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = MiuixTheme.colorScheme.primary
                if (isCoui) {
                    CouiIcon(
                        imageVector = pathIcon(name),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = tint,
                    )
                } else {
                    Icon(
                        imageVector = pathIcon(name),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (isCoui) {
                    CouiText(
                        text = name,
                        kind = CouiTextKind.ItemSummary,
                        color = couiColors.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = name,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
