package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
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
 * 输入框上方的下一步预测胶囊：点击后把文字填进输入框并唤起键盘，不直接发送。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NextStepChips(
    prompts: List<String>,
    enabled: Boolean,
    onPick: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = enabled && prompts.isNotEmpty(),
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
        // 按实测宽度分行：短指令一行排得下三条；偏长时前两条一行、第三条与「换一批」另一行，
        // 保证「换一批」永远贴着最后一条预测，不会单独占一行。
        NextStepChipFlow(
            prompts = prompts,
            onPick = onPick,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun NextStepChip(text: String, onClick: () -> Unit) {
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
            .clickable(onClick = onClick)
            .widthIn(max = 248.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.MagicWand),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = colors.primary,
        )
        Spacer(modifier = Modifier.width(6.dp))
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

@Composable
private fun NextStepRefreshChip(onClick: () -> Unit) {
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
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = colors.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "换一批",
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
 * 预测胶囊的自适应排布：
 * - 依次测量每个胶囊的真实宽度，放不下就换行（最多两行）；
 * - 「换一批」始终追加在最后一条预测同一行，不会单独掉到第三行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextStepChipFlow(
    prompts: List<String>,
    onPick: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val maxWidth = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val rowGap = 8.dp.roundToPx()

        // 先测量预测项与「换一批」，拿到各自宽度后排布。
        val promptNodes = prompts.map { prompt ->
            subcompose("p_$prompt") { NextStepChip(text = prompt, onClick = { onPick(prompt) }) }
                .first().measure(Constraints())
        }
        val refreshPlaceable = subcompose("refresh") { NextStepRefreshChip(onClick = onRefresh) }
            .first().measure(Constraints())

        val rows = mutableListOf<MutableList<androidx.compose.ui.layout.Placeable>>()
        var current = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var usedWidth = 0
        fun flush() {
            if (current.isNotEmpty()) {
                rows += current
                current = mutableListOf()
                usedWidth = 0
            }
        }
        promptNodes.forEachIndexed { index, p ->
            val isLastPrompt = index == promptNodes.lastIndex
            // 最后一条预测要把「换一批」的宽度一起算进来，确保两者同行时放得下。
            val reserved = if (isLastPrompt) refreshPlaceable.width + gap else 0
            val needed = if (usedWidth == 0) {
                p.width + reserved
            } else {
                usedWidth + gap + p.width + reserved
            }
            val canWrap = rows.isEmpty()
            if (usedWidth > 0 && needed > maxWidth && canWrap) {
                flush()
            }
            current += p
            usedWidth += if (usedWidth == 0) p.width else gap + p.width
        }
        // 「换一批」并入最后一行。
        current += refreshPlaceable
        usedWidth += if (usedWidth == 0) refreshPlaceable.width else gap + refreshPlaceable.width
        flush()

        val rowHeights = rows.map { row -> row.maxOf { it.height } }
        val totalHeight = rowHeights.sum() + rowGap * (rows.size - 1).coerceAtLeast(0)
        layout(maxWidth, totalHeight.coerceAtLeast(0)) {
            var y = 0
            rows.forEachIndexed { rowIndex, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y + (rowHeights[rowIndex] - placeable.height) / 2)
                    x += placeable.width + gap
                }
                y += rowHeights[rowIndex] + rowGap
            }
        }
    }
}
