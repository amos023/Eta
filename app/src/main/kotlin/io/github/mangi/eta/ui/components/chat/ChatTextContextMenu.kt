package io.github.mangi.eta.ui.components.chat

import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuData
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Reply
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 仅在点击「引用」的瞬间截获选区复制文本的内存句柄：不经过系统剪贴板，
 * 避免系统剪贴板浮窗与 ColorOS 读取剪贴板弹窗叠加产生的一长串震动。
 */
@Suppress("DEPRECATION")
@Stable
internal class SelectionCopyCapture(
    private val clipboard: Clipboard,
    private val legacy: ClipboardManager,
) : Clipboard, ClipboardManager {
    var onCapturedText: ((String) -> Unit)? = null

    override suspend fun getClipEntry(): ClipEntry? = clipboard.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val cb = onCapturedText
        if (cb != null) {
            onCapturedText = null
            cb(clipEntry?.clipData?.let { clip ->
                (0 until clip.itemCount).joinToString("") { idx ->
                    clip.getItemAt(idx).text?.toString().orEmpty()
                }
            }.orEmpty())
        } else {
            clipboard.setClipEntry(clipEntry)
        }
    }

    override fun setText(annotatedString: AnnotatedString) {
        val cb = onCapturedText
        if (cb != null) {
            onCapturedText = null
            cb(annotatedString.text)
        } else {
            legacy.setText(annotatedString)
        }
    }

    @Suppress("DEPRECATION")
    override fun getText(): AnnotatedString? = legacy.getText()

    @Suppress("DEPRECATION")
    override val nativeClipboard: NativeClipboard
        get() = clipboard.nativeClipboard
}

/**
 * 聊天正文选区菜单：接管 SelectionContainer 的选区工具栏，显示「复制 / 引用 / 全选」。
 */
@Stable
internal class ChatTextContextMenuProvider(
    val copyCapture: SelectionCopyCapture,
    private val onQuoteSelected: (String) -> Unit,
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
        val scope = rememberCoroutineScope()
        val data = session.dataProvider.data()
        val copyItem = data.firstItem(TextContextMenuKeys.CopyKey)
        val selectAllItem = data.firstItem(TextContextMenuKeys.SelectAllKey)
        if (copyItem == null && selectAllItem == null) return

        val colors = MiuixTheme.colorScheme

        Layout(
            modifier = modifier,
            content = {
                Row(
                    modifier = Modifier
                        .squircleSurface(color = colors.surfaceContainer, cornerRadius = 16.dp)
                        .squircleBorder(
                            width = 0.5.dp,
                            color = colors.outline.copy(alpha = 0.5f),
                            cornerRadius = 16.dp,
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (copyItem != null) {
                        ChatTextMenuButton(
                            icon = MiuixIcons.Symbol.Copy,
                            label = stringResource(R.string.ui_copy_4edd1d),
                            onClick = {
                                copyCapture.onCapturedText = null
                                // 复制项内部自行写剪贴板并关闭会话，不再额外加震动或重复 close。
                                with(copyItem) { session.onClick() }
                            },
                        )
                    }
                    if (copyItem != null) {
                        ChatTextMenuButton(
                            icon = MiuixIcons.Symbol.Reply,
                            label = stringResource(R.string.chat_quote_follow_up),
                            onClick = {
                                // 触发复制回调，但在内存里截走文本：不震、不弹系统剪贴板、不读系统剪贴板。
                                copyCapture.onCapturedText = { captured ->
                                    session.close()
                                    if (captured.isNotBlank()) onQuoteSelected(captured.trim())
                                }
                                with(copyItem) { session.onClick() }
                                scope.launch {
                                    delay(700)
                                    if (copyCapture.onCapturedText != null) {
                                        copyCapture.onCapturedText = null
                                        session.close()
                                    }
                                }
                            },
                        )
                    }
                    if (selectAllItem != null) {
                        ChatTextMenuButton(
                            icon = MiuixIcons.Symbol.SelectAll,
                            label = stringResource(R.string.page_select_all_3e44b2),
                            onClick = {
                                copyCapture.onCapturedText = null
                                with(selectAllItem) { session.onClick() }
                            },
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val edgeMarginPx = 12.dp.roundToPx()
            val aboveGapPx = 10.dp.roundToPx()
            val belowGapPx = 36.dp.roundToPx()
            val maxToolbarWidth = (constraints.maxWidth - edgeMarginPx * 2).coerceAtLeast(0)
            val placeable = measurables.first().measure(
                Constraints(maxWidth = maxToolbarWidth, maxHeight = constraints.maxHeight),
            )
            val viewportSize = IntSize(constraints.maxWidth, constraints.maxHeight)
            layout(viewportSize.width, viewportSize.height) {
                val coords = anchorCoordinates()?.takeIf { it.isAttached } ?: return@layout
                val selectionBounds = session.dataProvider.contentBounds(coords)
                val offset = calculateChatTextToolbarOffset(
                    selectionBounds = selectionBounds,
                    toolbarSize = IntSize(placeable.width, placeable.height),
                    viewportSize = viewportSize,
                    safeTopPx = edgeMarginPx,
                    safeBottomPx = viewportSize.height - edgeMarginPx,
                    safeStartPx = edgeMarginPx,
                    safeEndPx = viewportSize.width - edgeMarginPx,
                    aboveGapPx = aboveGapPx,
                    belowGapPx = belowGapPx,
                ) ?: return@layout
                placeable.place(offset.x, offset.y)
            }
        }
    }

    private class Session(val dataProvider: TextContextMenuDataProvider) : TextContextMenuSession {
        private val closeChannel = Channel<Unit>(Channel.CONFLATED)
        private val closed = AtomicBoolean(false)

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                closeChannel.trySend(Unit)
            }
        }

        suspend fun awaitClose() {
            closeChannel.receive()
        }
    }
}

private fun TextContextMenuData.firstItem(key: Any): TextContextMenuItem? =
    components.filterIsInstance<TextContextMenuItem>().firstOrNull { it.key == key }

@Composable
private fun ChatTextMenuButton(
    icon: VariableSymbol,
    label: String,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.onSurfaceContainer,
        )
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = colors.onSurfaceContainer,
            maxLines = 1,
        )
    }
}

/** 计算选区工具栏左上角偏移：优先在选区上方，空间不足时翻到下方并避让拖动手柄。 */
internal fun calculateChatTextToolbarOffset(
    selectionBounds: Rect,
    toolbarSize: IntSize,
    viewportSize: IntSize,
    safeTopPx: Int,
    safeBottomPx: Int,
    safeStartPx: Int,
    safeEndPx: Int,
    aboveGapPx: Int,
    belowGapPx: Int,
): IntOffset? {
    if (viewportSize.width <= 0 || viewportSize.height <= 0) return null
    if (toolbarSize.width <= 0 || toolbarSize.height <= 0) return null
    if (
        selectionBounds.left.isNaN() ||
        selectionBounds.top.isNaN() ||
        selectionBounds.right.isNaN() ||
        selectionBounds.bottom.isNaN()
    ) return null
    if (selectionBounds.width <= 0f && selectionBounds.height <= 0f) return null

    val maxX = (safeEndPx - toolbarSize.width).coerceAtLeast(safeStartPx)
    val maxY = (safeBottomPx - toolbarSize.height).coerceAtLeast(safeTopPx)
    val centeredX = (selectionBounds.center.x - toolbarSize.width * 0.5f).roundToInt()
    val x = centeredX.coerceIn(safeStartPx, maxX)

    val aboveY = selectionBounds.top.roundToInt() - toolbarSize.height - aboveGapPx
    val belowY = selectionBounds.bottom.roundToInt() + belowGapPx
    val y = when {
        aboveY >= safeTopPx -> aboveY.coerceAtMost(maxY)
        belowY + toolbarSize.height <= safeBottomPx -> belowY.coerceAtLeast(safeTopPx)
        else -> aboveY.coerceIn(safeTopPx, maxY)
    }
    return IntOffset(x, y)
}

@Suppress("DEPRECATION")
@Composable
internal fun rememberChatTextContextMenuProvider(
    onQuoteSelected: (String) -> Unit,
): ChatTextContextMenuProvider {
    val clipboard = LocalClipboard.current
    val legacyClipboard = LocalClipboardManager.current
    val copyCapture = remember(clipboard, legacyClipboard) {
        SelectionCopyCapture(clipboard, legacyClipboard)
    }
    val provider = remember(copyCapture, onQuoteSelected) {
        ChatTextContextMenuProvider(copyCapture, onQuoteSelected)
    }
    DisposableEffect(provider) {
        onDispose { provider.cancel() }
    }
    return provider
}
