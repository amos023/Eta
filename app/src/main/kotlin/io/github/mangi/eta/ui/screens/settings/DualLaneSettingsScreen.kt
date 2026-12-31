package io.github.mangi.eta.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mangi.eta.R
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.data.model.DualLaneSettings
import io.github.mangi.eta.data.model.enabledModel
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.ui.components.FooterHint
import io.github.mangi.eta.ui.components.OptionalModelPickerContent
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import io.github.mangi.eta.ui.model.AgentModelPickerProjector
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 主/支线双线模式设置。
 *
 * 打开后主线只负责陪聊与定方案，干活的任务派给隐藏的支线会话执行，
 * 主线在支线运行期间仍可继续对话。
 */
@Composable
internal fun DualLaneSettingsScreen(
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val primaryProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val primaryModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val dualLane by RuntimeConfigRepository.dualLaneSettingsFlow()
        .collectAsStateWithLifecycle(initialValue = DualLaneSettings())
    var enabled by remember { mutableStateOf(Prefs.isEnabled(Prefs.Keys.AGENT_DUAL_LANE_ENABLED)) }
    var pickingTarget by remember { mutableStateOf<String?>(null) }

    val pickerState = remember(providers, primaryProviderId, primaryModelId) {
        AgentModelPickerProjector.project(providers, primaryProviderId, primaryModelId)
    }
    val followTitle = stringResource(R.string.conversation_title_settings_follow_conversation)
    val followSubtitle = stringResource(R.string.conversation_title_settings_follow_conversation_hint)
    val mainModelSummary = remember(providers, dualLane.mainModelId, primaryModelId) {
        val id = dualLane.mainModelId?.takeIf { it.isNotBlank() }
            ?: primaryModelId
        providers.enabledModel(id)?.model?.displayName?.ifBlank { providers.enabledModel(id)?.model?.modelId }
            ?: followTitle
    }
    val branchModelSummary = remember(providers, dualLane.branchModelId, primaryModelId) {
        val id = dualLane.branchModelId?.takeIf { it.isNotBlank() }
            ?: primaryModelId
        providers.enabledModel(id)?.model?.displayName?.ifBlank { providers.enabledModel(id)?.model?.modelId }
            ?: followTitle
    }

    fun save(next: DualLaneSettings) {
        scope.launch { RuntimeConfigRepository.setDualLaneSettings(next) }
    }

    val onSelectModel: (String?) -> Unit = { modelId ->
        val target = pickingTarget
        pickingTarget = null
        when (target) {
            "main" -> save(dualLane.copy(mainModelId = modelId))
            "branch" -> save(dualLane.copy(branchModelId = modelId))
        }
    }

    if (pickingTarget != null) {
        GlassBottomSheet(
            show = true,
            backdrop = currentGlassOverlayBackdrop(),
            progressiveBlur = false,
            title = if (pickingTarget == "main") {
                stringResource(R.string.dual_lane_main_model)
            } else {
                stringResource(R.string.dual_lane_branch_model)
            },
            onDismissRequest = { pickingTarget = null },
            insideMargin = DpSize(0.dp, 0.dp),
        ) { _ ->
            OptionalModelPickerContent(
                pickerState = pickerState,
                selectedSecondaryModelId = when (pickingTarget) {
                    "main" -> dualLane.mainModelId
                    "branch" -> dualLane.branchModelId
                    else -> null
                },
                followTitle = followTitle,
                followSubtitle = followSubtitle,
                onSelectModel = onSelectModel,
            )
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.dual_lane_title),
        onBack = onBack,
    ) {
        item(key = "dual_lane_group") {
            SmallTitle(stringResource(R.string.dual_lane_group))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.dual_lane_enabled),
                    summary = stringResource(R.string.dual_lane_enabled_summary),
                    checked = enabled,
                    onCheckedChange = { checked ->
                        enabled = checked
                        Prefs.setEnabled(Prefs.Keys.AGENT_DUAL_LANE_ENABLED, checked)
                    },
                )
                ArrowPreference(
                    title = stringResource(R.string.dual_lane_main_model),
                    summary = mainModelSummary,
                    enabled = enabled,
                    onClick = { pickingTarget = "main" },
                )
                ArrowPreference(
                    title = stringResource(R.string.dual_lane_branch_model),
                    summary = branchModelSummary,
                    enabled = enabled,
                    onClick = { pickingTarget = "branch" },
                )
            }
            FooterHint(text = stringResource(R.string.dual_lane_note))
        }
    }
}
