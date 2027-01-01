package io.github.mangi.eta.ui.components.chat

import android.content.ClipData
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuData
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mangi.eta.R
import kotlinx.coroutines.channels.Channel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 聊天输入框专用的上下文菜单：
 * - 普通文本菜单照常显示「粘贴 / 全选 / 剪切 / 复制」；
 * - 当剪贴板里含图片时，把菜单中的「粘贴」项换成自定义回调：点击后直接读取剪贴板中的图片 URI，
 *   走与「加号 → 添加图片」完全相同的 onAttachImage 通道添加为附件，不往文本框里塞 URI 字符串。
 * 仅包裹输入框的文本区域，不影响聊天气泡原有的「复制 / 引用 / 全选」菜单。
 */
@Stable
internal class ComposerImagePasteMenuProvider(
    private val onAttachImage: (String) -> Unit,
) : TextContextMenuProvider {
    private val mutatorMutex = MutatorMutex()
    private var activeSession by mutableStateOf<Session?>(null)

    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        val session = Session(dataProvider)
        mutatorMutex.mutate {
            try {
                activeSession = session
                session.awaitClose()
            } finally {
                if (activeSession === session) activeSession = null
            }
        }
    }

    fun cancel() {
        activeSession?.close()
    }

    @Composable
    fun Overlay(
        anchorCoordinates: () -> LayoutCoordinates?,
        modifier: Modifier = Modifier,
    ) {
        val session = activeSession ?: return
        val context = LocalContext.current
        val clipboard = LocalClipboard.current
        val data = session.dataProvider.data()

        var imageUris by remember(session) { mutableStateOf<List<Uri>>(emptyList()) }
        LaunchedEffect(session, context) {
            imageUris = runCatching {
                extractImageUris(context, clipboard.getClipEntry()?.clipData)
            }.getOrDefault(emptyList())
        }

        val hasImages = imageUris.isNotEmpty()
        val entries = buildEntries(data.components, hasImages = hasImages)
        if (entries.isEmpty()) return

        val pasteLabel = stringResource(R.string.composer_paste_image)
        val colors = MiuixTheme.colorScheme
        val statusBars = WindowInsets.statusBars
        val navigationBars = WindowInsets.navigationBars
        val ime = WindowInsets.ime
        val edgeMarginDp = 12.dp
        val aboveGapDp = 12.dp
        val belowGapDp = 36.dp
        Layout(
            modifier = modifier,
            content = {
                Row(
                    modifier = Modifier
                        .squircleSurface(color = colors.surfaceContainer, cornerRadius = 14.dp)
                        .squircleBorder(width = 0.5.dp, color = colors.outline.copy(alpha = 0.5f), cornerRadius = 14.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    entries.forEach { entry ->
                        when (entry) {
                            is ComposerMenuEntry.Item -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .semantics { role = Role.Button }
                                        .clickable { with(entry.item) { session.onClick() } }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.item.label,
                                        style = MiuixTheme.textStyles.body2.copy(fontSize = 13.5.sp, lineHeight = 16.sp),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                            is ComposerMenuEntry.PasteImages -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .semantics { role = Role.Button }
                                        .clickable {
                                            val uris = imageUris
                                            session.close()
                                            uris.forEach { uri -> onAttachImage(uri.toString()) }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (entry.label == "paste") pasteLabel else entry.label,
                                        style = MiuixTheme.textStyles.body2.copy(fontSize = 13.5.sp, lineHeight = 16.sp),
                                        color = colors.primary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val edgeMarginPx = edgeMarginDp.roundToPx()
            val placeable = measurables.first().measure(
                Constraints(maxWidth = (constraints.maxWidth - edgeMarginPx * 2).coerceAtLeast(0), maxHeight = constraints.maxHeight),
            )
            val viewportSize = androidx.compose.ui.unit.IntSize(constraints.maxWidth, constraints.maxHeight)
            layout(viewportSize.width, viewportSize.height) {
                val coords = anchorCoordinates()?.takeIf { it.isAttached } ?: return@layout
                val selectionBounds = session.dataProvider.contentBounds(coords)
                val safeTop = statusBars.getTop(this) + edgeMarginPx
                val safeBottom = viewportSize.height -
                    maxOf(ime.getBottom(this), navigationBars.getBottom(this)) - edgeMarginPx
                val offset = calculateChatTextToolbarOffset(
                    selectionBounds = selectionBounds,
                    toolbarSize = androidx.compose.ui.unit.IntSize(placeable.width, placeable.height),
                    viewportSize = viewportSize,
                    safeTopPx = safeTop,
                    safeBottomPx = safeBottom,
                    safeStartPx = edgeMarginPx,
                    safeEndPx = viewportSize.width - edgeMarginPx,
                    aboveGapPx = aboveGapDp.roundToPx(),
                    belowGapPx = belowGapDp.roundToPx(),
                ) ?: return@layout
                placeable.place(offset.x, offset.y)
            }
        }
    }

    private sealed interface ComposerMenuEntry {
        data class Item(val item: TextContextMenuItem) : ComposerMenuEntry
        data class PasteImages(val label: String) : ComposerMenuEntry
    }

    private fun buildEntries(components: List<androidx.compose.foundation.text.contextmenu.data.TextContextMenuComponent>, hasImages: Boolean): List<ComposerMenuEntry> {
        if (!hasImages) {
            return components.mapNotNull { (it as? TextContextMenuItem)?.let { item -> ComposerMenuEntry.Item(item) } }
        }
        val out = mutableListOf<ComposerMenuEntry>()
        var pasteReplaced = false
        components.forEach { component ->
            if (component is TextContextMenuItem) {
                val isPaste = isPasteLabel(component.label)
                if (!pasteReplaced && isPaste) {
                    // 标记 "paste" 时使用本地化的「粘贴图片」文案，也可以直接沿用原标签
                    out += ComposerMenuEntry.PasteImages("paste")
                    pasteReplaced = true
                } else {
                    out += ComposerMenuEntry.Item(component)
                }
            }
        }
        if (!pasteReplaced) out.add(0, ComposerMenuEntry.PasteImages("paste"))
        return out
    }

    private class Session(val dataProvider: TextContextMenuDataProvider) : TextContextMenuSession {
        private val closeChannel = Channel<Unit>(capacity = Channel.CONFLATED)
        override fun close() {
            closeChannel.trySend(Unit)
        }
        suspend fun awaitClose() {
            closeChannel.receive()
        }
    }
}

private fun isPasteLabel(label: String): Boolean {
    val value = label.trim().lowercase()
    return value == "paste" || value == "粘贴" || value == "貼上"
}

internal fun extractImageUris(context: Context, clip: ClipData?): List<Uri> {
    if (clip == null || clip.itemCount == 0) return emptyList()
    val resolver = context.contentResolver
    val result = linkedSetOf<Uri>()
    for (i in 0 until clip.itemCount) {
        val item = clip.getItemAt(i) ?: continue
        val uri = item.uri ?: continue
        val resolvedType = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
        if (resolvedType.startsWith("image/")) result += uri
    }
    return result.toList()
}

@Composable
internal fun rememberComposerImagePasteMenuProvider(onAttachImage: (String) -> Unit): ComposerImagePasteMenuProvider {
    val provider = remember(onAttachImage) { ComposerImagePasteMenuProvider(onAttachImage) }
    DisposableEffect(provider) {
        onDispose { provider.cancel() }
    }
    return provider
}


internal val LocalComposerImagePasteMenuProvider = compositionLocalOf<ComposerImagePasteMenuProvider?> { null }
