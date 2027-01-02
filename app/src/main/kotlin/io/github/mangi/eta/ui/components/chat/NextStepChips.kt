package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.MagicWand
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 输入框上方的下一步预测胶囊：点击后把文字填进输入框并唤起键盘；长按直接发送该条预测。
 */
@Composable
internal fun NextStepChips(
    prompts: List<String>,
    enabled: Boolean,
    refreshing: Boolean = false,
    onPick: (String) -> Unit,
    onLongPress: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = enabled && (prompts.isNotEmpty() || refreshing),
        enter = fadeIn(tween(160)) + expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            expandFrom = Alignment.Bottom,
        ),
        exit = fadeOut(tween(110)) + shrinkVertically(
            animationSpec = tween(170),
            shrinkTowards = Alignment.Bottom,
        ),
        modifier = modifier,
    ) {
        // 始终单行且不超出屏幕：按实测宽度收下放得下的预测项，「换一批」优先保留。
        NextStepFittedRow(
            prompts = prompts,
            refreshing = refreshing,
            onPick = onPick,
            onLongPress = onLongPress,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NextStepChip(
    text: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer)
            .border(
                width = 0.5.dp,
                color = colors.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
            )
            .semantics { role = Role.Button }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .widthIn(max = 248.dp)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.MagicWand),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = colors.primary,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1.copy(
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 只保留刷新图标：省下的宽度让给预测文案，避免「换一批」三个字挤占同一条胶囊行。
 * 无障碍名称仍为「换一批」。
 */
@Composable
private fun NextStepRefreshChip(onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer)
            .border(
                width = 0.5.dp,
                color = colors.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
            )
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
            contentDescription = "换一批",
            modifier = Modifier.size(14.dp),
            tint = colors.onSurfaceVariantSummary,
        )
    }
}

/** 「换一批」后的加载态：刷新图标持续自旋 + 提示文字。 */
@Composable
private fun NextStepLoadingChip() {
    val colors = MiuixTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "next_step_loading")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "next_step_loading_angle",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.7f))
            .border(
                width = 0.5.dp,
                color = colors.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
            contentDescription = null,
            modifier = Modifier
                .size(13.dp)
                .graphicsLayer { rotationZ = angle },
            tint = colors.primary,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "正在重新预测…",
            style = MiuixTheme.textStyles.footnote1.copy(
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
            ),
            color = colors.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}


/**
 * 单行自适应：按实测宽度依次收下放得下的预测项，放不下的跳过继续看后面的（可能更短）。
 * 右侧刷新图标固定贴最右保留位置，预测胶囊从左排布；放不下的跳过看后面更短的，整行始终在一屏内。
 */
@Composable
private fun NextStepFittedRow(
    prompts: List<String>,
    refreshing: Boolean,
    onPick: (String) -> Unit,
    onLongPress: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val maxWidth = constraints.maxWidth
        val gap = 6.dp.roundToPx()

        if (refreshing) {
            val placeable = subcompose("loading") { NextStepLoadingChip() }
                .first().measure(Constraints())
            layout(maxWidth, placeable.height) { placeable.placeRelative(maxWidth - placeable.width, 0) }
        } else {
            val refreshPlaceable = subcompose("refresh") { NextStepRefreshChip(onClick = onRefresh) }
                .first().measure(Constraints())
            // 刷新图标固定贴最右，预测可用宽度到「刷新图标左边界 - gap」为止。
            val refreshLeft = (maxWidth - refreshPlaceable.width).coerceAtLeast(0)

            val kept = mutableListOf<androidx.compose.ui.layout.Placeable>()
            var used = 0
            for ((index, prompt) in prompts.withIndex()) {
                val placeable = subcompose("p$index") {
                    NextStepChip(
                        text = prompt,
                        onClick = { onPick(prompt) },
                        onLongClick = { onLongPress(prompt) },
                    )
                }.first().measure(Constraints())
                val needed = if (kept.isEmpty()) placeable.width else used + gap + placeable.width
                if (needed + gap + refreshPlaceable.width > maxWidth) continue
                kept += placeable
                used = needed
            }

            val height = kept.maxOfOrNull { it.height } ?: refreshPlaceable.height

            layout(maxWidth, height) {
                var x = 0
                kept.forEach { placeable ->
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += placeable.width + gap
                }
                refreshPlaceable.placeRelative(refreshLeft, (height - refreshPlaceable.height) / 2)
            }
        }
    }
}
