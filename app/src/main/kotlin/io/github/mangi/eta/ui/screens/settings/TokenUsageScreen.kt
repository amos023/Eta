package io.github.mangi.eta.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Footer
import com.itos.coui.layout.Group
import io.github.mangi.eta.data.repository.TokenUsageOverview
import io.github.mangi.eta.data.repository.TokenUsageRepository
import io.github.mangi.eta.ui.components.coui.CouiPageBottomSpacer
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffoldPage
import kotlin.math.roundToInt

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
    var overview by remember { mutableStateOf<TokenUsageOverview?>(null) }

    LaunchedEffect(Unit) {
        overview = TokenUsageRepository.overview(context)
    }

    CouiScaffoldPage(
        title = "用量统计",
        onBack = onBack,
    ) {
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
                    title = "还没有会话记录",
                    showChevron = false,
                )
            }
        } else {
            Group(title = "全部会话") {
                CouiPreference(
                    title = "总 Token",
                    summary = "${data.conversations.size} 个会话 · ${data.messageCount} 条消息",
                    value = formatTokens(data.totalTokens),
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "输入",
                    summary = "含缓存读取",
                    value = formatTokens(data.inputTokens),
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "缓存读取",
                    summary = data.cacheHitRatio?.let { "命中 ${(it * 100).roundToInt()}%" } ?: "无缓存数据",
                    value = formatTokens(data.cachedTokens),
                    showChevron = false,
                )
                Divider()
                CouiPreference(
                    title = "输出",
                    summary = if (data.reasoningTokens > 0L) {
                        "其中推理 ${formatTokens(data.reasoningTokens)}"
                    } else {
                        null
                    },
                    value = formatTokens(data.outputTokens),
                    showChevron = false,
                )
                if (data.subagentInputTokens > 0L || data.subagentOutputTokens > 0L) {
                    Divider()
                    CouiPreference(
                        title = "子智能体",
                        summary = "输入 ${formatTokens(data.subagentInputTokens)} · 输出 ${formatTokens(data.subagentOutputTokens)}",
                        value = formatTokens(data.subagentInputTokens + data.subagentOutputTokens),
                        showChevron = false,
                    )
                }
            }

            Group(title = "各会话") {
                data.conversations.forEachIndexed { index, conversation ->
                    if (index > 0) Divider()
                    CouiPreference(
                        title = conversation.title,
                        summary = buildString {
                            append("${conversation.messageCount} 条消息")
                            append(" · 输入 ${formatTokens(conversation.inputTokens)}")
                            append(" · 输出 ${formatTokens(conversation.outputTokens)}")
                            if (conversation.subagentInputTokens > 0L || conversation.subagentOutputTokens > 0L) {
                                append(
                                    " · 子智能体 ${
                                        formatTokens(
                                            conversation.subagentInputTokens + conversation.subagentOutputTokens,
                                        )
                                    }",
                                )
                            }
                        },
                        value = formatTokens(conversation.totalTokens),
                        showChevron = false,
                    )
                }
            }

            Footer(
                text = "统计包含缓存读取与子智能体用量；压缩归档的消息仍计入，数字只增不减。",
            )
        }
        CouiPageBottomSpacer()
    }
}

private fun formatTokens(tokens: Long): String = String.format(java.util.Locale.getDefault(), "%,d", tokens)
