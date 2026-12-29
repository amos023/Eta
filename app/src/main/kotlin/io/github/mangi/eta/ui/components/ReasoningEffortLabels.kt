package io.github.mangi.eta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.R
import io.github.mangi.eta.data.model.ReasoningEffort

/** 思考档位的界面本地化名称；wireValue 与 displayName 保留给协议与日志使用。 */
@Composable
fun ReasoningEffort.localizedLabel(): String = stringResource(
    when (this) {
        ReasoningEffort.OFF -> R.string.reasoning_effort_off
        ReasoningEffort.DEFAULT -> R.string.reasoning_effort_default
        ReasoningEffort.MINIMAL -> R.string.reasoning_effort_minimal
        ReasoningEffort.LOW -> R.string.reasoning_effort_low
        ReasoningEffort.MEDIUM -> R.string.reasoning_effort_medium
        ReasoningEffort.HIGH -> R.string.reasoning_effort_high
        ReasoningEffort.XHIGH -> R.string.reasoning_effort_xhigh
        ReasoningEffort.MAX -> R.string.reasoning_effort_max
    },
)

/** 全部档位的本地化映射；在 Composable 作用域一次性求值，供非 Composable 的下拉 label 计算使用。 */
@Composable
fun reasoningEffortLabelMap(): Map<ReasoningEffort, String> = mapOf(
    ReasoningEffort.OFF to stringResource(R.string.reasoning_effort_off),
    ReasoningEffort.DEFAULT to stringResource(R.string.reasoning_effort_default),
    ReasoningEffort.MINIMAL to stringResource(R.string.reasoning_effort_minimal),
    ReasoningEffort.LOW to stringResource(R.string.reasoning_effort_low),
    ReasoningEffort.MEDIUM to stringResource(R.string.reasoning_effort_medium),
    ReasoningEffort.HIGH to stringResource(R.string.reasoning_effort_high),
    ReasoningEffort.XHIGH to stringResource(R.string.reasoning_effort_xhigh),
    ReasoningEffort.MAX to stringResource(R.string.reasoning_effort_max),
)
