package io.github.mangi.eta.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Footer
import com.itos.coui.layout.Group
import io.github.mangi.eta.data.repository.ConversationTokenUsage
import io.github.mangi.eta.data.repository.TokenUsageOverview
import io.github.mangi.eta.data.repository.TokenUsageRange
import io.github.mangi.eta.data.repository.TokenUsageRepository
import io.github.mangi.eta.ui.components.coui.CouiChipTabs
import io.github.mangi.eta.ui.components.coui.CouiPageBottomSpacer
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffoldPage
import java.util.Locale
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 用量统计：全部会话的累计 token 与逐会话明细。
 *
 * 数据来自 `conversation_messages` 的 token 列，压缩归档不删行，所以数字跨压缩只增不减。
 */
@Composable
internal fun TokenUsageScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var range by remember { mutableStateOf(TokenUsageRange.All) }
    var overview by remember { mutableStateOf<TokenUsageOverview?>(null) }

    LaunchedEffect(range) {
        overview = null
        overview = TokenUsageRepository.overview(context, range)
    }

    CouiScaffoldPage(
        title = "Token 统计",
        onBack = onBack,
    ) {
        CouiChipTabs(
            items = TokenUsageRange.values().map { it to it.label },
            selectedKey = range,
            onSelectedKeyChange = { range = it },
        )
        val data = overview
        if (data == null) {
            Group(title = "全部会话") {
                CouiPreference(
                    title = "正在统计…",
                    showChevron = false,
                )
            }
        } else if (data.conversations.isEmpty()) {
            Group(title = "全部会话") {
                CouiPreference(
                    title = if (range == TokenUsageRange.All) "还没有会话记录" else "这段时间还没有用量",
                    showChevron = false,
                )
            }
        } else {
            Group(title = "全部会话") {
                CouiPreference(
                    title = "总 Token",
                    summary = "${data.conversations.size} 个会话 · ${data.messageCount} 条消息",
                    trailing = {
                        TokenTrailing(
                            compact = formatTokensCompact(data.totalTokens),
                            exact = formatTokens(data.totalTokens),
                            emphasis = true,
                        )
                    },
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "输入",
                    summary = "含缓存读取",
                    trailing = {
                        TokenTrailing(
                            compact = formatTokensCompact(data.inputTokens),
                            exact = formatTokens(data.inputTokens),
                        )
                    },
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "缓存读取",
                    summary = data.cacheHitRatio?.let { "缓存命中 ${(it * 100).roundToInt()}%" } ?: "无缓存数据",
                    trailing = {
                        TokenTrailing(
                            compact = formatTokensCompact(data.cachedTokens),
                            exact = formatTokens(data.cachedTokens),
                        )
                    },
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "输出",
                    summary = if (data.reasoningTokens > 0L) {
                        "其中推理 ${formatTokensCompact(data.reasoningTokens)}"
                    } else {
                        null
                    },
                    trailing = {
                        TokenTrailing(
                            compact = formatTokensCompact(data.outputTokens),
                            exact = formatTokens(data.outputTokens),
                        )
                    },
                    showChevron = false,
                )
                if (data.subagentInputTokens > 0L || data.subagentOutputTokens > 0L) {
                    Divider()
                    CouiPreference(
                        title = "子智能体",
                        summary = "输入 ${formatTokensCompact(data.subagentInputTokens)} · 输出 ${
                            formatTokensCompact(data.subagentOutputTokens)
                        }",
                        trailing = {
                            TokenTrailing(
                                compact = formatTokensCompact(
                                    data.subagentInputTokens + data.subagentOutputTokens,
                                ),
                                exact = formatTokens(
                                    data.subagentInputTokens + data.subagentOutputTokens,
                                ),
                            )
                        },
                        showChevron = false,
                    )
                }
            }

            if (data.projects.size > 1 || data.projects.any { it.groupId.isNotEmpty() }) {
                Group(title = "按项目") {
                    data.projects.forEachIndexed { index, project ->
                        if (index > 0) Divider()
                        CouiPreference(
                            title = project.name,
                            summary = buildString {
                                append("${project.conversationCount} 个会话 · ${project.messageCount} 条")
                                project.cacheHitRatio?.let {
                                    append(" · 缓存命中 ${(it * 100).roundToInt()}%")
                                }
                            },
                            trailing = {
                                TokenTrailing(
                                    compact = formatTokensCompact(project.totalTokens),
                                    exact = formatTokens(project.totalTokens),
                                )
                            },
                            showChevron = false,
                        )
                    }
                }
            }

            Group(title = "各会话") {
                data.conversations.forEachIndexed { index, conversation ->
                    if (index > 0) Divider()
                    CouiPreference(
                        title = conversation.title,
                        summary = conversationSummary(conversation),
                        trailing = {
                            TokenTrailing(
                                compact = formatTokensCompact(conversation.totalTokens),
                                exact = formatTokens(conversation.totalTokens),
                            )
                        },
                        showChevron = false,
                    )
                }
            }

            Footer(
                text = "统计包含缓存读取与子智能体用量；压缩归档的消息仍计入。时间筛选按消息写入时间，" +
                    "升级前写入的旧消息没有时间，只计入「全部」。",
            )
        }
        CouiPageBottomSpacer()
    }
}

/** 右侧数值：上面是「45.33 亿」这种一眼能读的量级，下面补精确值。 */
@Composable
private fun TokenTrailing(
    compact: String,
    exact: String,
    emphasis: Boolean = false,
) {
    val colors = CouiPageDefaults.themeColors()
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = compact,
            style = MiuixTheme.textStyles.body1.copy(
                fontSize = if (emphasis) 20.sp else 15.sp,
                fontWeight = if (emphasis) FontWeight.Bold else FontWeight.SemiBold,
            ),
            color = colors.title,
        )
        Text(
            text = exact,
            style = MiuixTheme.textStyles.footnote2.copy(fontSize = 10.sp),
            color = colors.summary,
        )
    }
}

private fun conversationSummary(conversation: ConversationTokenUsage): String = buildString {
    append("${conversation.messageCount} 条")
    conversation.cacheHitRatio?.let { append(" · 缓存命中 ${(it * 100).roundToInt()}%") }
}

/** 精确值：千分位。 */
private fun formatTokens(tokens: Long): String = String.format(Locale.getDefault(), "%,d", tokens)

/** 量级值：亿 / 万，保留两位小数。 */
private fun formatTokensCompact(tokens: Long): String {
    val locale = Locale.getDefault()
    return when {
        tokens >= 100_000_000L -> String.format(locale, "%.2f 亿", tokens / 100_000_000.0)
        tokens >= 10_000L -> String.format(locale, "%.2f 万", tokens / 10_000.0)
        else -> String.format(locale, "%,d", tokens)
    }
}
