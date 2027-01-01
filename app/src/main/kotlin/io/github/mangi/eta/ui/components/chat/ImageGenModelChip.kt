package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.model.ImageGenBackend
import io.github.mangi.eta.data.model.ImageGenModelPresets
import io.github.mangi.eta.data.model.ImageGenSettings
import io.github.mangi.eta.data.repository.ImageGenSettingsRepository
import io.github.mangi.eta.ui.components.TopLayer
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 一个可选生图模型：id 用于写入设置，label 用于显示。 */
private data class ImageGenModelChoice(val id: String, val label: String)

/**
 * 输入栏右侧的生图模型快捷切换（纯图标，无胶囊背景）。
 *
 * 候选与「设置 → AI 生图」的模型下拉保持同一套规则：
 * - 关联了服务商时，用该服务商下的生图模型；
 * - 没有关联时，用当前后端的预设列表；
 * - 当前值为自定义模型 ID 且不在列表里时，补在最前面并标记为选中。
 */
@Composable
internal fun ImageGenModelChip(
    enabled: Boolean,
    glassBackdrop: (() -> top.yukonga.miuix.kmp.blur.Backdrop?)? = null,
    inputContainerTopPx: Float,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // 直接订阅设置流：设置页改开关、改提供商或改模型后，输入框图标与弹窗立即同步，无需切后台重进。
    val current by ImageGenSettingsRepository.settingsFlow()
        .collectAsStateWithLifecycle(initialValue = runCatching { SettingsDataStore.imageGenSettings() }.getOrNull())
    val settingsSnapshot = current
    var choices by remember(settingsSnapshot) { mutableStateOf<List<ImageGenModelChoice>>(emptyList()) }
    LaunchedEffect(settingsSnapshot) {
        val loaded = settingsSnapshot ?: return@LaunchedEffect
        choices = runCatching { loadModelChoices(loaded) }.getOrDefault(emptyList())
    }
    val current: ImageGenSettings = settingsSnapshot ?: return
    val generatorOn = current.enabled
    val currentModel = remember(current) { current.currentModel() }

    var showPopup by remember { mutableStateOf(false) }
    var chipTopPx by remember { mutableFloatStateOf(0f) }
    var chipBottomPx by remember { mutableFloatStateOf(0f) }
    var measuredPopupHeightPx by remember { mutableFloatStateOf(0f) }
    val interactive = enabled
    val popupAnchor = rememberGlassPopupAnchor()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(interactive) {
        if (!interactive) showPopup = false
    }

    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val ink = colors.onSurface.copy(alpha = 1f)
    val contentColor by animateColorAsState(
        targetValue = if (generatorOn) {
            colors.primary
        } else {
            ink.copy(alpha = if (isDark) 0.58f else 0.54f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "imagegen_chip_tint",
    )
    val activeLabel = choices.firstOrNull { it.id == currentModel }?.label ?: currentModel
    val accessibilityLabel = if (generatorOn) "生图模型：$activeLabel" else "生图已关闭，点按设置"
    val interactionSource = remember { MutableInteractionSource() }
    val popupLayout = rememberInputBarPopupLayout(
        inputContainerTopPx = inputContainerTopPx,
        anchorTopPx = chipTopPx,
        anchorBottomPx = chipBottomPx,
        measuredHeightPx = measuredPopupHeightPx,
    )

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .glassPopupAnchor(anchor = popupAnchor, cornerRadius = 15.dp)
                .onGloballyPositioned {
                    val bounds = it.boundsInWindow()
                    chipTopPx = bounds.top
                    chipBottomPx = bounds.bottom
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = interactive,
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showPopup = true
                    },
                )
                .semantics { contentDescription = accessibilityLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor,
            )
        }
        val overlayBackdrop = currentGlassOverlayBackdrop() ?: glassBackdrop?.invoke()
        TopLayer {
            GlassTransformPopup(
                show = showPopup && interactive,
                onDismissRequest = { showPopup = false },
                anchor = popupAnchor,
                backdrop = overlayBackdrop,
                gap = popupLayout.gap,
                sizing = GlassPopupSizing(maxHeight = popupLayout.maxHeight),
                horizontalAlignment = Alignment.End,
                onMeasured = { measuredPopupHeightPx = it.height },
                anchorContent = {
                    Box(
                        modifier = Modifier.size(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = contentColor,
                        )
                    }
                },
            ) {
                // 顶部固定：生图开关与设置入口（关闭生图时只显示这两项，不再展示模型列表）。
                GlassPopupItem(
                    text = if (generatorOn) "关闭生图" else "开启生图",
                    selected = false,
                    onClick = {
                        showPopup = false
                        scope.launch {
                            val latest = runCatching { SettingsDataStore.imageGenSettings() }
                                .getOrNull() ?: return@launch
                            val next = latest.copy(enabled = !latest.enabled)
                            runCatching { ImageGenSettingsRepository.save(next) }
                        }
                    },
                )
                GlassPopupItem(
                    text = "生图设置",
                    selected = false,
                    onClick = {
                        showPopup = false
                        onOpenSettings()
                    },
                )
                // 仅在生图已开启时展示分隔线与模型列表，模型项放在操作项下方。
                if (generatorOn) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        thickness = 0.5.dp,
                        color = MiuixTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )
                    choices.forEach { choice ->
                        GlassPopupItem(
                            text = choice.label,
                            selected = choice.id == currentModel,
                            enabled = generatorOn,
                            onClick = {
                                if (!generatorOn) return@GlassPopupItem
                                showPopup = false
                                if (choice.id == currentModel) return@GlassPopupItem
                                scope.launch {
                                    val latest = runCatching { SettingsDataStore.imageGenSettings() }
                                        .getOrNull() ?: return@launch
                                    val next = latest.withModel(choice.id)
                                    runCatching { ImageGenSettingsRepository.save(next) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 与设置页一致的候选来源：优先关联服务商的生图模型，其次内置预设。 */
private suspend fun loadModelChoices(settings: ImageGenSettings): List<ImageGenModelChoice> {
    val backend = settings.backend
    val linkedId = settings.linkedProviderId()
    val options = runCatching { ImageGenSettingsRepository.availableLinkedProviders(backend) }
        .getOrDefault(emptyList())
    val linked = when {
        linkedId == ImageGenSettings.STANDALONE_LINK_ID -> null
        linkedId.isNotBlank() -> options.firstOrNull { it.id == linkedId }
        else -> options.firstOrNull { it.hasApiKey }
    }?.takeIf { it.imageModels.isNotEmpty() }
    // 与设置页的模型下拉保持同一来源：关联了有生图模型的服务商时用其模型列表，否则用当前渠道预设；
    // 不把不在列表中的自定义模型 ID 额外插进来。
    return if (linked != null) {
        linked.imageModels.map { ImageGenModelChoice(it, it) }
    } else {
        ImageGenModelPresets.forBackend(backend).map { ImageGenModelChoice(it.id, it.label) }
    }
}

/** 当前后端生效的模型 ID。 */
private fun ImageGenSettings.currentModel(): String = when (backend) {
    ImageGenBackend.GEMINI -> gemini.model
    ImageGenBackend.OPENAI_COMPATIBLE -> openAi.model
    ImageGenBackend.XAI -> xai.model
    ImageGenBackend.DOUBAO -> doubao.model
    ImageGenBackend.QWEN -> qwen.model
    ImageGenBackend.SILICONFLOW -> siliconFlow.model
}

/** 当前后端关联的服务商 ID（空串表示未关联）。 */
private fun ImageGenSettings.linkedProviderId(): String = when (backend) {
    ImageGenBackend.GEMINI -> gemini.linkedProviderId
    ImageGenBackend.OPENAI_COMPATIBLE -> openAi.linkedProviderId
    ImageGenBackend.XAI -> xai.linkedProviderId
    ImageGenBackend.DOUBAO -> doubao.linkedProviderId
    ImageGenBackend.QWEN -> qwen.linkedProviderId
    ImageGenBackend.SILICONFLOW -> siliconFlow.linkedProviderId
}

/** 只替换当前后端的模型，其余设置原样保留。 */
private fun ImageGenSettings.withModel(modelId: String): ImageGenSettings = when (backend) {
    ImageGenBackend.GEMINI -> copy(gemini = gemini.copy(model = modelId))
    ImageGenBackend.OPENAI_COMPATIBLE -> copy(openAi = openAi.copy(model = modelId))
    ImageGenBackend.XAI -> copy(xai = xai.copy(model = modelId))
    ImageGenBackend.DOUBAO -> copy(doubao = doubao.copy(model = modelId))
    ImageGenBackend.QWEN -> copy(qwen = qwen.copy(model = modelId))
    ImageGenBackend.SILICONFLOW -> copy(siliconFlow = siliconFlow.copy(model = modelId))
}
