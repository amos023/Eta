package io.github.mangi.eta.ui.components.chat

import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 聊天正文选区菜单：接管 SelectionContainer 的选区工具栏，显示「复制 / 引用追问 / 全选」。
 * 与语音浮窗的 AssistantTextContextMenuToolbarProvider 同一套 Compose TextContextMenu API，
 * 使用聊天界面的 Miuix 风格胶囊外观。
 */
@Stable
internal class ChatTextContextMenuProvider(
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
        val data = session.dataProvider.data()
        val copyItem = data.firstItem(TextContextMenuKeys.CopyKey)
        val selectAllItem = data.firstItem(TextContextMenuKeys.SelectAllKey)
        if (copyItem == null && selectAllItem == null) return

        val haptics = LocalHapticFeedback.current
        @Suppress("DEPRECATION")
        val clipboardManager = LocalClipboardManager.current
        val colors = MiuixTheme.colorScheme

        Layout(
            modifier = modifier,
            content = {
                Row(
                    modifier = Modifier
                        .squircleSurface(color = colors.surfaceContainer, cornerRadius = 16.dp)
                        .squircleBorder(
                            width = 0.5.dp,
                            color = colors.outline.copy(alpha = 0.55f),
                            cornerRadius = 16.dp,
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (copyItem != null) {
                        ChatTextMenuButton(
                            label = stringResource(R.string.ui_copy_4edd1d),
                            highlighted = false,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                with(copyItem) { session.onClick() }
                                session.close()
                            },
                        )
                    }
                    if (copyItem != null) {
                        ChatTextMenuButton(
                            label = stringResource(R.string.chat_quote_follow_up),
                            highlighted = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                // 先触发 Compose 默认复制动作把选区文本写入剪贴板，再读取它作为引用原文。
                                with(copyItem) { session.onClick() }
                                @Suppress("DEPRECATION")
                                val copied = runCatching { clipboardManager.getText()?.text }
                                    .getOrNull()
                                    ?.trim()
                                    .orEmpty()
                                session.close()
                                if (copied.isNotEmpty()) onQuoteSelected(copied)
                            },
                        )
                    }
                    if (selectAllItem != null) {
                        ChatTextMenuButton(
                            label = stringResource(R.string.page_select_all_3e44b2),
                            highlighted = false,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                with(selectAllItem) { session.onClick() }
                            },
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val edgeMarginPx = 12.dp.roundToPx()
            val aboveGapPx = 10.dp.roundToPx()
            // 翻转到选区下方时给拖动手柄留空间。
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

        override fun close() {
            closeChannel.trySend(Unit)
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
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) colors.primary.copy(alpha = 0.10f) else Color.Transparent)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = if (highlighted) colors.primary else colors.onSurface,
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

@Composable
internal fun rememberChatTextContextMenuProvider(
    onQuoteSelected: (String) -> Unit,
): ChatTextContextMenuProvider {
    val provider = remember(onQuoteSelected) { ChatTextContextMenuProvider(onQuoteSelected) }
    DisposableEffect(provider) {
        onDispose { provider.cancel() }
    }
    return provider
}
