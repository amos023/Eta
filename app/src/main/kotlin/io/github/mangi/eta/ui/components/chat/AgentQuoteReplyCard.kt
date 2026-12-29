package io.github.mangi.eta.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mangi.eta.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val QuoteCardCornerRadius = 18.dp

/**
 * 输入框上方的多段引用卡片：与输入框本体同样使用 Miuix `.glassPanel`。
 * 单段保持紧凑单条，多段按序号逐条列出并支持单段删除或一键清空。
 */
@Composable
internal fun AgentQuoteReplyCard(
    quotes: List<String>,
    onClear: () -> Unit,
    onRemoveAt: (Int) -> Unit,
    glassBackdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
) {
    if (quotes.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val cardShape = GlassShape(QuoteCardCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                backdrop = glassBackdrop,
                shape = cardShape,
                style = GlassDefaults.style(isDark),
                material = GlassMaterials.puredThinGlass(isDark),
                stroke = GlassEdgeStrokes.forTheme(
                    isDark = isDark,
                    light = GlassEdgeStrokes.SmallLight,
                    dark = GlassEdgeStrokes.SmallDark,
                ),
                shadow = GlassShadows.Regular,
                shading = false,
                fallback = Modifier
                    .squircleSurface(
                        color = colors.surfaceContainer,
                        cornerRadius = QuoteCardCornerRadius,
                    )
                    .squircleBorder(
                        width = 0.5.dp,
                        color = colors.outline.copy(alpha = 0.5f),
                        cornerRadius = QuoteCardCornerRadius,
                    ),
            ),
    ) {
        if (quotes.size == 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.primary),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.chat_quote_card_title),
                        style = MiuixTheme.textStyles.footnote1.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colors.primary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = cleanQuotePreview(quotes.first()),
                        style = MiuixTheme.textStyles.footnote1.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = colors.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                QuoteCloseButton(
                    contentDescription = stringResource(R.string.chat_quote_clear_desc),
                    onClick = onClear,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.chat_quote_multi_title, quotes.size),
                        style = MiuixTheme.textStyles.footnote1.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colors.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.chat_quote_clear_all),
                        style = MiuixTheme.textStyles.footnote1,
                        color = colors.onSurfaceVariantSummary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                quotes.forEachIndexed { index, quote ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MiuixTheme.textStyles.footnote1.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                            modifier = Modifier.width(18.dp),
                        )
                        Text(
                            text = cleanQuotePreview(quote),
                            style = MiuixTheme.textStyles.footnote1.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = colors.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        QuoteCloseButton(
                            contentDescription = stringResource(R.string.chat_quote_clear_desc),
                            onClick = { onRemoveAt(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteCloseButton(
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
            contentDescription = contentDescription,
            modifier = Modifier.size(13.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
        )
    }
}

/** 卡片预览去掉 Markdown 反引号、加粗星号和标题引用前缀，避免露出源码符号。 */
internal fun cleanQuotePreview(text: String): String =
    text
        .replace("`", "")
        .replace("**", "")
        .replace("__", "")
        .lines()
        .joinToString(" ") { line ->
            line.replace(Regex("^\\s*(?:#+\\s*|>\\s*|[-*]\\s+)"), "")
        }
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(160)
