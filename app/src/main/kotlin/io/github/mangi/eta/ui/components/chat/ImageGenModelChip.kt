package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mangi.eta.R
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.model.ImageGenBackend
import io.github.mangi.eta.data.model.ImageGenModelPresets
import io.github.mangi.eta.data.model.ImageGenSettings
import io.github.mangi.eta.data.repository.ImageGenSettingsRepository
import io.github.mangi.eta.ui.components.TopLayer
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 输入栏的生图模型快捷切换：只在已启用 AI 生图且当前后端有多个预设时出现，
 * 直接读写「设置 → AI 生图」里当前后端选中的模型，两处始终一致。
 */
@Composable
internal fun ImageGenModelChip(
    enabled: Boolean,
    glassBackdrop: (() -> top.yukonga.miuix.kmp.blur.Backdrop?)? = null,
    inputContainerTopPx: Float,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<ImageGenSettings?>(null) }
    LaunchedEffect(Unit) {
        settings = runCatching { SettingsDataStore.imageGenSettings() }.getOrNull()
    }
    val current = settings ?: return
    if (!current.enabled) return
    val presets = remember(current.backend) { ImageGenModelPresets.forBackend(current.backend) }
    if (presets.size < 2) return
    val currentModel = remember(current) { current.currentModel() }
    val activePreset = presets.firstOrNull { it.id == currentModel }
    val label = activePreset?.label ?: currentModel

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
    val contentColor = colors.primary
    val bgColor by animateColorAsState(
        targetValue = colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f),
        animationSpec = tween(durationMillis = 160),
        label = "imagegen_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = colors.primary.copy(alpha = if (isDark) 0.30f else 0.22f),
        animationSpec = tween(durationMillis = 160),
        label = "imagegen_border",
    )
    val accessibilityLabel = "生图模型：$label"
    val interactionSource = remember { MutableInteractionSource() }
    val popupLayout = rememberInputBarPopupLayout(
        inputContainerTopPx = inputContainerTopPx,
        anchorTopPx = chipTopPx,
        anchorBottomPx = chipBottomPx,
        measuredHeightPx = measuredPopupHeightPx,
    )
    val chipContent: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_atom),
                contentDescription = null,
                modifier = Modifier.size(14.5.dp),
                tint = contentColor,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .glassPopupAnchor(anchor = popupAnchor, cornerRadius = 15.dp)
                .onGloballyPositioned {
                    val bounds = it.boundsInWindow()
                    chipTopPx = bounds.top
                    chipBottomPx = bounds.bottom
                }
                .heightIn(min = 30.dp)
                .clip(CircleShape)
                .background(bgColor, CircleShape)
                .border(0.5.dp, borderColor, CircleShape)
                .glassPress(interactionSource, enabled = interactive)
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
                .semantics { contentDescription = accessibilityLabel }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            chipContent()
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
                onMeasured = { measuredPopupHeightPx = it.height },
                anchorContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 30.dp)
                            .clip(CircleShape)
                            .background(bgColor, CircleShape)
                            .border(0.5.dp, borderColor, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        chipContent()
                    }
                },
            ) {
                presets.forEach { preset ->
                    GlassPopupItem(
                        text = preset.label,
                        selected = preset.id == currentModel,
                        onClick = {
                            showPopup = false
                            if (preset.id == currentModel) return@GlassPopupItem
                            scope.launch {
                                val latest = runCatching { SettingsDataStore.imageGenSettings() }
                                    .getOrNull() ?: return@launch
                                val next = latest.withModel(preset.id)
                                runCatching { ImageGenSettingsRepository.save(next) }
                                settings = next
                            }
                        },
                    )
                }
            }
        }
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

/** 只替换当前后端的模型，其余设置原样保留。 */
private fun ImageGenSettings.withModel(modelId: String): ImageGenSettings = when (backend) {
    ImageGenBackend.GEMINI -> copy(gemini = gemini.copy(model = modelId))
    ImageGenBackend.OPENAI_COMPATIBLE -> copy(openAi = openAi.copy(model = modelId))
    ImageGenBackend.XAI -> copy(xai = xai.copy(model = modelId))
    ImageGenBackend.DOUBAO -> copy(doubao = doubao.copy(model = modelId))
    ImageGenBackend.QWEN -> copy(qwen = qwen.copy(model = modelId))
    ImageGenBackend.SILICONFLOW -> copy(siliconFlow = siliconFlow.copy(model = modelId))
}
