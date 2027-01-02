package io.github.mangi.eta.ui.components

import android.widget.Toast
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.data.repository.ModelRepository
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.data.repository.catalog.RemoteModelFetcher
import io.github.mangi.eta.ui.screens.providers.RemoteModelImport
import io.github.mangi.eta.ui.screens.providers.RemoteModelImportSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalContext

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Constraints
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import io.github.mangi.eta.R
import io.github.mangi.eta.ui.app.LocalGlassPageBackdrop
import io.github.mangi.eta.ui.model.AgentModelOptionUi
import io.github.mangi.eta.ui.model.AgentModelPickerUiState
import io.github.mangi.eta.ui.model.filterGroups
import io.github.mangi.eta.ui.model.formatCompactTokenCount
import io.github.mangi.eta.ui.model.modelCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Router
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 聊天首页顶栏的复合标题与模型切换入口：
 * - 新对话：居中呈现轻盈的模型胶囊 `[ ✦ 模型名 ▾ ]`
 * - 对话进行中：上行会话标题，下行紧凑模型副标题，整块可点切换模型
 * - 角色对话：左侧头像直达角色详情，右侧双行展示会话标题（无标题时回落角色名）与当前模型
 */
@Composable
internal fun AgentTopBarChatHeader(
    conversationTitle: String?,
    character: RoleplayChatUi?,
    state: AgentModelPickerUiState,
    isStreaming: Boolean,
    onModelSelected: (String) -> Unit,
    onOpenCharacter: () -> Unit,
    onEditProvider: ((String) -> Unit)? = null,
    onEditModel: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalGlassPageBackdrop.current,
) {
    var showPopup by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }
    var sheetSession by remember { mutableIntStateOf(0) }
    val selected = state.selectedModel
    val enabled = !isStreaming && state.providerGroups.isNotEmpty()
    val canTriggerPicker = enabled && !state.isChanging
    LaunchedEffect(enabled) {
        if (!enabled) {
            showPopup = false
            showSheet = false
        }
    }

    val currentModel = selected?.displayName ?: stringResource(R.string.model_not_selected)
    val switchModelDescription = stringResource(R.string.model_switch_current, currentModel)
    val popupAnchor = rememberGlassPopupAnchor()
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val ink = MiuixTheme.colorScheme.onSurface.copy(alpha = 1f)
    val subtitleColor = ink.copy(alpha = if (isDark) 0.56f else 0.52f)
    val chevronColor = ink.copy(alpha = if (isDark) 0.46f else 0.42f)
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedBackdrop = backdrop ?: LocalGlassPageBackdrop.current

    val keyboardController = LocalSoftwareKeyboardController.current
    var restoreKeyboardOnSheetDone by remember { mutableStateOf(false) }
    val popupScope = rememberCoroutineScope()
    val restoreKeyboardAfterPopup = {
        popupScope.launch {
            delay(320)
            keyboardController?.show()
        }
    }
    val triggerModelPicker: () -> Unit = {
        if (canTriggerPicker) {
            keyboardController?.hide()
            if (state.modelCount <= ModelPopupLimit) {
                showPopup = true
            } else {
                sheetSession += 1
                showSheet = true
            }
        }
    }

    Box(modifier = modifier) {
        when {
            character != null -> {
                val avatarInteractionSource = remember { MutableInteractionSource() }
                val avatarBorderColor = if (isDark) {
                    Color.White.copy(alpha = 0.14f)
                } else {
                    Color.Black.copy(alpha = 0.08f)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .glassPress(avatarInteractionSource, enabled = true)
                            .clickable(
                                interactionSource = avatarInteractionSource,
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenCharacter,
                            )
                            .semantics { contentDescription = character.characterName }
                            .padding(2.dp),
                    ) {
                        CharacterAvatar(
                            name = character.characterName,
                            avatarPath = character.avatarPath,
                            size = 28.dp,
                            shape = CircleShape,
                            borderWidth = 0.5.dp,
                            borderColor = avatarBorderColor,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .glassPopupAnchor(
                                anchor = popupAnchor,
                                cornerRadius = 10.dp,
                            )
                            .clip(RoundedCornerShape(10.dp))
                            .glassPress(interactionSource, enabled = enabled)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                enabled = enabled,
                                role = Role.Button,
                                onClick = triggerModelPicker,
                            )
                            .semantics { contentDescription = switchModelDescription }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        val headerTitle = conversationTitle?.takeIf(String::isNotBlank) ?: character.characterName
                        Text(
                            text = headerTitle,
                            style = MiuixTheme.textStyles.body1.copy(
                                fontSize = 15.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ModelSubtitleRow(
                            selected = selected,
                            modelName = currentModel,
                            textColor = subtitleColor,
                            chevronColor = chevronColor,
                            showChevron = enabled,
                        )
                    }
                }
            }

            !conversationTitle.isNullOrBlank() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .glassPopupAnchor(
                            anchor = popupAnchor,
                            cornerRadius = 12.dp,
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .glassPress(interactionSource, enabled = enabled)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = enabled,
                            role = Role.Button,
                            onClick = triggerModelPicker,
                        )
                        .semantics { contentDescription = switchModelDescription }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = conversationTitle,
                        style = MiuixTheme.textStyles.body1.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ModelSubtitleRow(
                        selected = selected,
                        modelName = currentModel,
                        textColor = subtitleColor,
                        chevronColor = chevronColor,
                        showChevron = enabled,
                    )
                }
            }

            else -> {
                // 新会话胶囊是自定义可变宽 glassPanel（未经过内部 GlassButtonSurface 注册 anchor.surface），
                // 必须保持 floating = false 并把完整胶囊放进 anchorContent，让菜单材质与胶囊材质互补交叉淡变，
                // 避免收起动画末帧从菜单厚玻璃硬切回胶囊薄玻璃产生原地闪烁。
                Box(
                    modifier = Modifier
                        .glassPopupAnchor(
                            anchor = popupAnchor,
                            cornerRadius = 20.dp,
                            floating = false,
                        )
                        .glassPress(interactionSource, enabled = enabled)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = enabled,
                            role = Role.Button,
                            onClick = triggerModelPicker,
                        )
                        .semantics { contentDescription = switchModelDescription },
                ) {
                    NewConversationModelPill(
                        backdrop = resolvedBackdrop,
                        selected = selected,
                        modelName = currentModel,
                        chevronColor = chevronColor,
                        showChevron = enabled,
                    )
                }
            }
        }

        val overlayBackdrop = currentGlassOverlayBackdrop() ?: resolvedBackdrop
        val select = rememberConfirmedSelection { modelId ->
            showPopup = false
            if (modelId != null) {
                onModelSelected(modelId)
                restoreKeyboardAfterPopup()
            }
        }
        val selectedId = select.pending?.let { it.modelId } ?: state.selectedModel?.id
        val showGroupLabels = state.providerGroups.size > 1

        TopLayer {
            GlassTransformPopup(
                show = showPopup,
                onDismissRequest = { showPopup = false },
                anchor = popupAnchor,
                backdrop = overlayBackdrop,
                sizing = GlassPopupSizing(
                    minWidth = ModelPopupWidth,
                    maxWidth = 300.dp,
                    maxHeight = 380.dp,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                anchorContent = {
                    when {
                        character != null -> {
                            val headerTitle = conversationTitle?.takeIf(String::isNotBlank) ?: character.characterName
                            Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                Text(
                                    text = headerTitle,
                                    style = MiuixTheme.textStyles.body1.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ModelSubtitleRow(
                                    selected = selected,
                                    modelName = currentModel,
                                    textColor = subtitleColor,
                                    chevronColor = chevronColor,
                                    showChevron = enabled,
                                )
                            }
                        }
                        !conversationTitle.isNullOrBlank() -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = conversationTitle,
                                    style = MiuixTheme.textStyles.body1.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ModelSubtitleRow(
                                    selected = selected,
                                    modelName = currentModel,
                                    textColor = subtitleColor,
                                    chevronColor = chevronColor,
                                    showChevron = enabled,
                                )
                            }
                        }
                        else -> {
                            NewConversationModelPill(
                                backdrop = resolvedBackdrop,
                                selected = selected,
                                modelName = currentModel,
                                chevronColor = chevronColor,
                                showChevron = enabled,
                            )
                        }
                    }
                },
            ) {
                state.providerGroups.forEachIndexed { groupIndex, group ->
                    if (showGroupLabels && groupIndex > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(
                                horizontal = GlassPopupDefaults.DividerPaddingHorizontal,
                                vertical = GlassPopupDefaults.DividerPaddingVertical,
                            ),
                            thickness = GlassPopupDefaults.DividerThickness,
                        )
                    }
                    group.models.forEach { model ->
                        GlassModelPopupItem(
                            model = model,
                            summary = if (showGroupLabels) group.providerName else null,
                            selected = model.id == selectedId,
                            onClick = { select(model.id) },
                        )
                    }
                }
            }
        }

        val pullState = remember { ModelPickerPullState() }
        GlassBottomSheet(
            show = showSheet,
            backdrop = overlayBackdrop,
            progressiveBlur = false,
            title = stringResource(R.string.model_picker_title),
            onDismissRequest = { showSheet = false },
            onDismissFinished = {
                if (restoreKeyboardOnSheetDone) {
                    restoreKeyboardOnSheetDone = false
                    keyboardController?.show()
                }
            },
            insideMargin = DpSize(0.dp, 0.dp),
        ) { _ ->
            key(sheetSession) {
                ModelSheetContent(
                    state = state,
                    pullState = pullState,
                    onModelSelected = { modelId ->
                        restoreKeyboardOnSheetDone = true
                        showSheet = false
                        onModelSelected(modelId)
                    },
                    onEditProvider = onEditProvider?.let { action ->
                        { providerId -> showSheet = false; action(providerId) }
                    },
                    onEditModel = onEditModel?.let { action ->
                        { providerId, modelRowId -> showSheet = false; action(providerId, modelRowId) }
                    },
                )
            }
        }
        ModelPickerPullOverlays(state = pullState)
    }
}

@Composable
private fun GlassModelPopupItem(
    model: AgentModelOptionUi,
    summary: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedColor = GlassPopupDefaults.itemPressedColor()
    val pressFill by animateColorAsState(
        targetValue = if (pressed) pressedColor else Color.Transparent,
        animationSpec = if (pressed) snap() else tween(durationMillis = 150),
        label = "glassModelPopupItemPress",
    )
    val selectedColor = MiuixTheme.colorScheme.primary
    val textColor = if (selected) selectedColor else MiuixTheme.colorScheme.onSurfaceContainer
    val summaryColor = MiuixTheme.colorScheme.onSurfaceContainerVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GlassPopupDefaults.ItemMinHeight)
            .padding(horizontal = GlassPopupDefaults.ItemPressInset)
            .drawBehind {
                drawRoundRect(
                    color = pressFill,
                    cornerRadius = CornerRadius(GlassPopupDefaults.ItemPressRadius.toPx()),
                )
            }
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = GlassPopupDefaults.ItemPaddingHorizontal - GlassPopupDefaults.ItemPressInset,
                vertical = GlassPopupDefaults.ItemPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModelBrandMark(
            modelId = model.modelId,
            displayName = model.displayName,
            sourceType = model.providerSourceType,
            size = 20.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.displayName,
                fontSize = MiuixTheme.textStyles.body1.fontSize,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.body2,
                    color = summaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok, weight = SymbolWeights.Max),
            contentDescription = null,
            modifier = Modifier
                .padding(start = GlassPopupDefaults.ItemIconGap)
                .size(GlassPopupDefaults.ItemTickSize),
            tint = if (selected) selectedColor else Color.Transparent,
        )
    }
}

@Composable
private fun NewConversationModelPill(
    backdrop: Backdrop?,
    selected: AgentModelOptionUi?,
    modelName: String,
    chevronColor: Color,
    showChevron: Boolean,
    modifier: Modifier = Modifier,
) {
    val pillShape = remember { GlassShape(20.dp) }
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 40.dp)
            .glassPanel(
                backdrop = backdrop,
                shape = pillShape,
                style = GlassDefaults.Style,
                material = GlassTopAppBarDefaults.buttonMaterial(),
                stroke = GlassTopAppBarDefaults.buttonStroke(),
                shadow = GlassShadows.Float,
                shading = false,
                fallback = Modifier
                    .clip(CircleShape)
                    .background(GlassTopAppBarDefaults.buttonFill()),
            )
            .padding(start = 13.dp, end = if (showChevron) 10.dp else 14.dp, top = 8.dp, bottom = 8.dp),
    ) {
        ModelBrandMark(
            modelId = selected?.modelId,
            displayName = selected?.displayName ?: modelName,
            sourceType = selected?.providerSourceType,
            size = 15.dp,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = modelName,
            style = MiuixTheme.textStyles.body2.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        if (showChevron) {
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = chevronColor,
            )
        }
    }
}

@Composable
private fun ModelSubtitleRow(
    selected: AgentModelOptionUi?,
    modelName: String,
    textColor: Color,
    chevronColor: Color,
    showChevron: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 1.dp),
    ) {
        ModelBrandMark(
            modelId = selected?.modelId,
            displayName = selected?.displayName ?: modelName,
            sourceType = selected?.providerSourceType,
            size = 11.dp,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = modelName,
            style = MiuixTheme.textStyles.footnote2.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 168.dp),
        )
        if (showChevron) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = chevronColor,
            )
        }
    }
}

internal data class ModelPickerFollowOption(
    val title: String,
    val subtitle: String?,
    val modelId: String?,
    val sourceType: String?,
)

private sealed interface ModelSheetEntry {
    val key: String

    data class Follow(val option: ModelPickerFollowOption) : ModelSheetEntry {
        override val key: String get() = "follow_primary"
    }

    data class Header(
        val providerId: String,
        val name: String,
        val collapsed: Boolean,
        val isCurrent: Boolean = false,
    ) : ModelSheetEntry {
        override val key: String get() = "header:$providerId"
    }

    data class Option(val model: AgentModelOptionUi) : ModelSheetEntry {
        override val key: String get() = "model:${model.providerId}:${model.id}"
    }
}

private data class ModelSheetGroupSection(
    val providerId: String,
    val header: ModelSheetEntry.Header?,
    val options: List<ModelSheetEntry.Option>,
)

@Composable
private fun ModelSheetContent(
    state: AgentModelPickerUiState,
    pullState: ModelPickerPullState,
    onModelSelected: (String) -> Unit,
    onEditProvider: ((String) -> Unit)? = null,
    onEditModel: ((String, String) -> Unit)? = null,
) {
    ModelPickerSheetContent(
        pickerState = state,
        pullState = pullState,
        selectedModelId = state.selectedModel?.id,
        followOption = null,
        onSelectModel = { modelId ->
            if (modelId != null) onModelSelected(modelId)
        },
        onEditProvider = onEditProvider,
        onEditModel = onEditModel,
    )
}

@Composable
internal fun ModelPickerSheetContent(
    pickerState: AgentModelPickerUiState,
    selectedModelId: String?,
    followOption: ModelPickerFollowOption?,
    onSelectModel: (String?) -> Unit,
    pullState: ModelPickerPullState? = null,
    onEditProvider: ((String) -> Unit)? = null,
    onEditModel: ((String, String) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var providerFilter by remember { mutableStateOf<String?>(null) }
    var providerMenu by remember { mutableStateOf<PickerProviderMenuTarget?>(null) }
    var modelMenu by remember { mutableStateOf<PickerModelMenuTarget?>(null) }
    val headerBounds = remember { mutableMapOf<String, Rect>() }
    val modelBounds = remember { mutableMapOf<String, Rect>() }
    var pendingDeleteProvider by remember { mutableStateOf<PickerMenuDeleteTarget?>(null) }
    var pendingDeleteModel by remember { mutableStateOf<PickerModelDeleteTarget?>(null) }
    val sheetKeyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        sheetKeyboard?.hide()
    }
    val fetchScope = rememberCoroutineScope()
    val context = LocalContext.current
    // 供应商分组的折叠状态：默认全部折叠，仅当前会话所用模型所在的供应商自动展开；
    // 用户手动展开/折叠过的供应商会持久记住，之后一直按手动状态显示。
    val pickerPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(MODEL_PICKER_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var manuallyCollapsedProviderIds by remember {
        mutableStateOf(pickerPrefs.getStringSet(KEY_COLLAPSED_PROVIDERS, emptySet()).orEmpty().toSet())
    }
    var manuallyExpandedProviderIds by remember {
        mutableStateOf(pickerPrefs.getStringSet(KEY_EXPANDED_PROVIDERS, emptySet()).orEmpty().toSet())
    }
    val currentProviderId = pickerState.selectedModel?.providerId
    val showFollowRow = followOption != null && query.isBlank() && providerFilter == null
    val groupSections = remember(
        pickerState.providerGroups,
        query,
        providerFilter,
        manuallyCollapsedProviderIds,
        manuallyExpandedProviderIds,
        currentProviderId,
    ) {
        pickerState.filterGroups(query)
            .filter { providerFilter == null || it.providerId == providerFilter }
            .map { group ->
                val isCollapsed = query.isBlank() && providerFilter == null && when (group.providerId) {
                    in manuallyCollapsedProviderIds -> true
                    in manuallyExpandedProviderIds -> false
                    else -> group.providerId != currentProviderId
                }
                ModelSheetGroupSection(
                    providerId = group.providerId,
                    header = if (providerFilter == null) {
                        ModelSheetEntry.Header(group.providerId, group.providerName, isCollapsed, isCurrent = group.providerId == currentProviderId)
                    } else {
                        null
                    },
                    options = if (isCollapsed) emptyList() else group.models.map(ModelSheetEntry::Option),
                )
            }
    }

    fun toggleGroupCollapsed(providerId: String, currentlyCollapsed: Boolean) {
        if (currentlyCollapsed) {
            manuallyExpandedProviderIds = manuallyExpandedProviderIds + providerId
            manuallyCollapsedProviderIds = manuallyCollapsedProviderIds - providerId
        } else {
            manuallyCollapsedProviderIds = manuallyCollapsedProviderIds + providerId
            manuallyExpandedProviderIds = manuallyExpandedProviderIds - providerId
        }
        pickerPrefs.edit()
            .putStringSet(KEY_COLLAPSED_PROVIDERS, manuallyCollapsedProviderIds)
            .putStringSet(KEY_EXPANDED_PROVIDERS, manuallyExpandedProviderIds)
            .apply()
    }

    val requestGroupFetch: ((String) -> Unit)? = pullState?.let { st ->
        { providerId: String ->
            if (providerId !in st.fetchingProviderIds) {
                st.fetchingProviderIds = st.fetchingProviderIds + providerId
                fetchScope.launch {
                    try {
                        val (_, catalog, candidates) = fetchProviderCatalogNow(providerId)
                        if (candidates.isEmpty()) {
                            val removedNames = withContext(Dispatchers.IO) {
                                ModelRepository.syncRemoteCatalog(catalog, emptySet())
                                val list = deleteStaleModelsAfterPull(providerId, catalog.models.map { it.modelId })
                                RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                                list
                            }
                            if (removedNames.isNotEmpty()) {
                                st.retainedDeletedNotice = "以下 ${removedNames.size} 个旧模型在本次远端拉取结果里已不存在，已删除：\n\n" +
                                    removedNames.joinToString("\n")
                                st.deletedNotice = st.retainedDeletedNotice
                            } else {
                                Toast.makeText(context, "模型已是最新，无新增模型", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            st.pendingImport = RemoteModelImport(catalog, candidates)
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        val detail = throwable.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
                        Toast.makeText(context, "拉取失败：$detail", Toast.LENGTH_SHORT).show()
                    } finally {
                        st.fetchingProviderIds = st.fetchingProviderIds - providerId
                    }
                }
            }
        }
    }

    val selectedGroupIndex = groupSections.indexOfFirst { section ->
        section.options.any { it.model.id == selectedModelId }
    }
    val initialItemIndex = when {
        selectedModelId == null && showFollowRow -> 0
        selectedGroupIndex >= 0 -> selectedGroupIndex + if (showFollowRow) 1 else 0
        else -> 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialItemIndex)
    LaunchedEffect(listState) {
        snapshotFlow { query to providerFilter }.drop(1).collect { listState.scrollToItem(0) }
    }
    val select = rememberConfirmedSelection(onSelectModel)
    val effectiveSelectedId = select.pending?.let { it.modelId } ?: selectedModelId
    val isFollowSelected = if (select.pending != null) {
        select.pending?.modelId == null
    } else {
        selectedModelId == null
    }
    val density = LocalDensity.current
    val sheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.68f

    // 固定为屏高的 68%，不随内容多少伸缩（与上游原版一致）。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetHeight),
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetHeight)
            .navigationBarsPadding(),
    ) {
        InputField(
            query = query,
            onQueryChange = { query = it },
            onSearch = {},
            expanded = false,
            onExpandedChange = {},
            label = stringResource(R.string.ui_search_model_df5586),
            color = glassOverlayFieldBackgroundColor(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 8.dp),
        )
        if (pickerState.providerGroups.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                item(key = "all") {
                    ChoiceChip(
                        text = stringResource(R.string.model_picker_filter_all),
                        selected = providerFilter == null,
                        onClick = { providerFilter = null },
                    )
                }
                items(pickerState.providerGroups, key = { it.providerId }) { group ->
                    ChoiceChip(
                        text = group.providerName,
                        selected = providerFilter == group.providerId,
                        onClick = {
                            providerFilter = if (providerFilter == group.providerId) null else group.providerId
                        },
                    )
                }
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
            // 固定高度下让列表填满剩余空间，避免内容少时下方留白（与上游一致）。
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (showFollowRow && followOption != null) {
                item(key = "follow_primary") {
                    ModelPickerOptionRow(
                        title = followOption.title,
                        subtitle = followOption.subtitle,
                        modelId = followOption.modelId,
                        sourceType = followOption.sourceType,
                        selected = isFollowSelected,
                        onClick = { select(null) },
                        horizontalPadding = 16.dp,
                    )
                }
            }
            if (groupSections.isEmpty() && !showFollowRow) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.page_no_matching_model_found_ae7e96),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                    )
                }
            }
            items(groupSections, key = { it.providerId }) { section ->
                val colors = MiuixTheme.colorScheme
                val cardShape = RoundedCornerShape(16.dp)
                val cardBg = if (colors.background.luminance() < 0.5f) colors.surfaceContainer else Color.White
                val isCollapsed = section.header?.collapsed ?: false
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .squircleSurface(color = cardBg, cornerRadius = 16.dp)
                        .clip(cardShape)
                        .padding(bottom = if (section.options.isNotEmpty()) 4.dp else 0.dp),
                ) {
                    section.header?.let { header ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { headerBounds[header.providerId] = it.boundsInWindow() },
                        ) {
                            ModelProviderLabel(
                                name = header.name,
                                collapsed = header.collapsed,
                                isCurrent = header.isCurrent,
                                horizontalPadding = 14.dp,
                                isFetching = pullState?.let { header.providerId in it.fetchingProviderIds } == true,
                                onFetch = requestGroupFetch?.let { fetch -> { fetch(header.providerId) } },
                                onToggle = { toggleGroupCollapsed(header.providerId, header.collapsed) },
                                onLongClick = onEditProvider?.let {
                                    {
                                        val b = headerBounds[header.providerId]
                                        if (b != null) {
                                            val builtIn = ProviderRepository.cachedProviders()
                                                .firstOrNull { p -> p.id == header.providerId }?.isBuiltIn == true
                                            providerMenu = PickerProviderMenuTarget(header.providerId, header.name, builtIn, b)
                                        }
                                    }
                                },
                            )
                        }
                    }
                    val taggedOptions = section.options.map { it to modelBrandTagOf(it.model.modelId, it.model.displayName) }
                    val distinctBrandCount = taggedOptions.map { it.second.key }.distinct().size
                    val showBrandHeaders = section.options.size >= 4 && distinctBrandCount >= 2
                    val orderedTagged = if (showBrandHeaders) {
                        val orderMap = linkedMapOf<String, Int>()
                        taggedOptions.forEach { (_, tag) -> if (tag.key !in orderMap) orderMap[tag.key] = orderMap.size }
                        taggedOptions.sortedBy { (_, tag) -> orderMap[tag.key] ?: Int.MAX_VALUE }
                    } else {
                        taggedOptions
                    }
                    orderedTagged.forEachIndexed { index, (option, tag) ->
                        if (showBrandHeaders && (index == 0 || orderedTagged[index - 1].second.key != tag.key)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, top = if (index == 0) 2.dp else 8.dp, bottom = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ModelBrandMark(
                                    modelId = option.model.modelId,
                                    sourceType = null,
                                    size = 13.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tag.label,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                )
                            }
                        }
                        val model = option.model
                        val itemKey = option.key
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { modelBounds[itemKey] = it.boundsInWindow() },
                        ) {
                            ModelPickerOptionRow(
                                title = model.displayName,
                                contextWindow = model.contextWindow,
                                subtitle = model.modelId.takeIf { !it.equals(model.displayName, ignoreCase = true) },
                                modelId = model.modelId,
                                sourceType = model.providerSourceType,
                                selected = model.id == effectiveSelectedId,
                                horizontalPadding = 8.dp,
                                onClick = { select(model.id) },
                                onLongClick = onEditModel?.let {
                                    {
                                        val b = modelBounds[itemKey]
                                        if (b != null) {
                                            modelMenu = PickerModelMenuTarget(model.providerId, model.id, model.displayName, b)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    Layout(
        content = {
            Box(modifier = Modifier.fillMaxSize()) {
                providerMenu?.let { target ->
                    GlassDropdownPopup(
                        show = true,
                        onDismissRequest = { providerMenu = null },
                        anchorBounds = target.bounds,
                        backdrop = currentGlassOverlayBackdrop() ?: LocalGlassPageBackdrop.current,
                        content = {
                            if (onEditProvider != null) {
                                GlassPopupItem(
                                    text = stringResource(R.string.model_picker_edit_provider),
                                    icon = rememberSymbolVector(MiuixIcons.Symbol.Edit),
                                    onClick = {
                                        providerMenu = null
                                        onEditProvider(target.providerId)
                                    },
                                )
                            }
                            if (!target.isBuiltIn) {
                                if (onEditProvider != null) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(
                                            horizontal = GlassPopupDefaults.DividerPaddingHorizontal,
                                            vertical = GlassPopupDefaults.DividerPaddingVertical,
                                        ),
                                        thickness = GlassPopupDefaults.DividerThickness,
                                    )
                                }
                                GlassPopupItem(
                                    text = stringResource(R.string.model_picker_delete_provider),
                                    icon = rememberSymbolVector(MiuixIcons.Symbol.Delete),
                                    contentColor = MiuixTheme.colorScheme.error,
                                    onClick = {
                                        providerMenu = null
                                        pendingDeleteProvider = PickerMenuDeleteTarget(target.providerId, target.providerName)
                                    },
                                )
                            }
                        },
                    )
                }
                modelMenu?.let { target ->
                    GlassDropdownPopup(
                        show = true,
                        onDismissRequest = { modelMenu = null },
                        anchorBounds = target.bounds,
                        backdrop = currentGlassOverlayBackdrop() ?: LocalGlassPageBackdrop.current,
                        content = {
                            if (onEditModel != null) {
                                GlassPopupItem(
                                    text = stringResource(R.string.page_edit_model_29e31e),
                                    icon = rememberSymbolVector(MiuixIcons.Symbol.Edit),
                                    onClick = {
                                        modelMenu = null
                                        onEditModel(target.providerId, target.modelRowId)
                                    },
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(
                                    horizontal = GlassPopupDefaults.DividerPaddingHorizontal,
                                    vertical = GlassPopupDefaults.DividerPaddingVertical,
                                ),
                                thickness = GlassPopupDefaults.DividerThickness,
                            )
                            GlassPopupItem(
                                text = stringResource(R.string.ui_delete_model_cf24da),
                                icon = rememberSymbolVector(MiuixIcons.Symbol.Delete),
                                contentColor = MiuixTheme.colorScheme.error,
                                onClick = {
                                    modelMenu = null
                                    pendingDeleteModel = PickerModelDeleteTarget(
                                        providerId = target.providerId,
                                        modelRowId = target.modelRowId,
                                        displayName = target.displayName,
                                    )
                                },
                            )
                        },
                    )
                }
            }
        },
        modifier = Modifier.align(Alignment.TopStart),
    ) { measurables, constraints ->
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = constraints.maxWidth,
            minHeight = 0,
            maxHeight = constraints.maxHeight,
        )
        val placeable = measurables.first().measure(childConstraints)
        layout(0, 0) {
            placeable.place(0, 0)
        }
    }

    GlassDialog(
        show = pendingDeleteProvider != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.model_picker_delete_provider),
        summary = stringResource(
            R.string.provider_delete_summary,
            pendingDeleteProvider?.providerName.orEmpty(),
        ),
        onDismissRequest = { pendingDeleteProvider = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { pendingDeleteProvider = null },
            onConfirm = {
                val target = pendingDeleteProvider
                if (target != null) {
                    fetchScope.launch {
                        withContext(Dispatchers.IO) {
                            ProviderRepository.deleteProvider(target.providerId)
                            RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                        }
                        pendingDeleteProvider = null
                    }
                } else {
                    pendingDeleteProvider = null
                }
            },
        )
    }
    GlassDialog(
        show = pendingDeleteModel != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.ui_delete_model_cf24da),
        summary = stringResource(
            R.string.model_picker_delete_model_summary,
            pendingDeleteModel?.displayName.orEmpty(),
        ),
        onDismissRequest = { pendingDeleteModel = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { pendingDeleteModel = null },
            onConfirm = {
                val target = pendingDeleteModel
                if (target != null) {
                    fetchScope.launch {
                        withContext(Dispatchers.IO) {
                            ModelRepository.deleteModel(target.providerId, target.modelRowId)
                            RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                        }
                        pendingDeleteModel = null
                    }
                } else {
                    pendingDeleteModel = null
                }
            },
        )
    }
}
}


private data class PickerProviderMenuTarget(
    val providerId: String,
    val providerName: String,
    val isBuiltIn: Boolean,
    val bounds: Rect,
)

private data class PickerModelMenuTarget(
    val providerId: String,
    val modelRowId: String,
    val displayName: String,
    val bounds: Rect,
)

private data class PickerMenuDeleteTarget(val providerId: String, val providerName: String)

private data class PickerModelDeleteTarget(
    val providerId: String,
    val modelRowId: String,
    val displayName: String,
)

private class PendingModelSelection(val modelId: String?)

/**
 * 点选后先把对勾移到新模型上，停留片刻再收起弹层，让人看清选中了谁。
 * 弹层收起会让作用域随组合一起离开，未完成的确认随之取消，不会回写已关闭的界面。
 */
private class ConfirmedSelection(
    private val onConfirm: (String?) -> Unit,
    private val launch: (suspend () -> Unit) -> Unit,
) {
    var pending by mutableStateOf<PendingModelSelection?>(null)
        private set

    operator fun invoke(modelId: String?) {
        if (pending != null) return
        pending = PendingModelSelection(modelId)
        launch {
            try {
                delay(SelectionConfirmMs)
                onConfirm(modelId)
                // 等待关闭动画完成后再清状态，避免淡出期间对勾回跳，也防止未销毁宿主再次打开时锁定点击。
                delay(400L)
            } finally {
                pending = null
            }
        }
    }
}

@Composable
private fun rememberConfirmedSelection(onConfirm: (String?) -> Unit): ConfirmedSelection {
    val scope = rememberCoroutineScope()
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    return remember { ConfirmedSelection({ currentOnConfirm(it) }) { block -> scope.launch { block() } } }
}

/** 拉取同步后删除所有不在远端本次拉取结果里的本地旧模型，返回被删模型名称列表。 */
private suspend fun deleteStaleModelsAfterPull(providerId: String, remoteModelIds: List<String>): List<String> =
    withContext(Dispatchers.IO) {
        val remoteKeys = remoteModelIds.mapTo(mutableSetOf()) { it.trim().lowercase() }
        val stale = ModelRepository.modelsByProvider(providerId)
            .filter { it.modelId.trim().lowercase() !in remoteKeys }
        if (stale.isNotEmpty()) ModelRepository.deleteModels(providerId, stale.mapTo(mutableSetOf()) { it.id })
        stale.map { it.displayName.ifBlank { it.modelId } }
    }

@androidx.compose.runtime.Stable
internal class ModelPickerPullState {
    var pendingImport by mutableStateOf<RemoteModelImport?>(null)
    var fetchingProviderIds by mutableStateOf<Set<String>>(emptySet())
    var deletedNotice by mutableStateOf<String?>(null)
    var retainedDeletedNotice by mutableStateOf("")
}

@Composable
private fun ModelPickerPullOverlays(state: ModelPickerPullState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val guard = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    RemoteModelImportSheet(
        pending = state.pendingImport,
        onDismissRequest = { state.pendingImport = null },
        onConfirm = { target, adopted ->
            state.pendingImport = null
            if (!guard.getAndSet(true)) {
                scope.launch {
                    try {
                        val (sync, removed) = withContext(Dispatchers.IO) {
                            val r = ModelRepository.syncRemoteCatalog(target.catalog, adopted)
                            val n = deleteStaleModelsAfterPull(
                                target.catalog.connection.id,
                                target.catalog.models.map { it.modelId },
                            )
                            if (r.applied || n.isNotEmpty()) {
                                RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                            }
                            r to n
                        }
                        if (removed.isNotEmpty()) {
                            state.retainedDeletedNotice = "已添加 ${sync.addedCount} 个模型。\n\n以下 ${removed.size} 个旧模型在远端已不存在，已一并删除：\n\n" +
                                removed.joinToString("\n")
                            state.deletedNotice = state.retainedDeletedNotice
                        } else {
                            Toast.makeText(context, "已添加 ${sync.addedCount} 个模型", Toast.LENGTH_SHORT).show()
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        val detail = throwable.message?.takeIf { it.isNotBlank() } ?: "保存失败"
                        Toast.makeText(context, "添加失败：$detail", Toast.LENGTH_SHORT).show()
                    } finally {
                        guard.set(false)
                    }
                }
            }
        },
    )

    GlassDialog(
        show = state.deletedNotice != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = "已删除过期旧模型",
        summary = state.retainedDeletedNotice,
        onDismissRequest = { state.deletedNotice = null },
        onDismissFinished = { if (state.deletedNotice == null) state.retainedDeletedNotice = "" },
    ) {
        GlassDialogButton(
            onClick = { state.deletedNotice = null },
            role = GlassDialogButtonRole.Normal,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.ui_misc_got_it),
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private suspend fun fetchProviderCatalogNow(providerId: String) =
    withContext(Dispatchers.IO) {
        val provider = requireNotNull(ProviderRepository.providerById(providerId)) { "服务商连接不存在" }
        val catalog = RemoteModelFetcher.fetchCatalog(provider).getOrThrow()
        val candidates = ModelRepository.newRemoteModels(providerId, catalog.models)
        Triple(provider, catalog, candidates)
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModelProviderLabel(
    name: String,
    collapsed: Boolean,
    isCurrent: Boolean,
    isFetching: Boolean,
    onFetch: (() -> Unit)?,
    onToggle: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 24.dp,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = tween(200),
        label = "ModelProviderChevron",
    )
    val contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onToggle,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onToggle,
                    )
                },
            )
            .padding(horizontal = horizontalPadding)
            .padding(top = 8.dp, bottom = if (collapsed) 8.dp else 2.dp)
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 与侧边栏一致：当前会话选中的分组显示一个 6.dp 主题蓝圆点；其他组留同样宽度的占位，标题保持左对齐。
        Box(
            modifier = Modifier
                .size(14.dp)
                .padding(start = 0.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = name,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onFetch != null) {
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !isFetching,
                        role = Role.Button,
                        onClick = onFetch,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                    contentDescription = "拉取该供应商模型",
                    modifier = Modifier.size(16.dp),
                    tint = if (isFetching) contentColor.copy(alpha = 0.35f) else contentColor,
                )
            }
        }
        Spacer(Modifier.width(2.dp))
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
            contentDescription = if (collapsed) "展开供应商模型" else "折叠供应商模型",
            modifier = Modifier
                .size(16.dp)
                .rotate(chevronRotation),
            tint = contentColor,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModelPickerOptionRow(
    title: String,
    contextWindow: Int? = null,
    subtitle: String?,
    modelId: String?,
    sourceType: String?,
    selected: Boolean,
    onClick: () -> Unit,
    horizontalPadding: Dp = 12.dp,
    onLongClick: (() -> Unit)? = null,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (selected) {
        MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.08f)
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
    val checkPainter = rememberSymbolPainter(MiuixIcons.Symbol.Ok)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 2.dp)
            .then(
                if (selected) {
                    Modifier.squircleSurface(color = containerColor, cornerRadius = 14.dp)
                } else {
                    Modifier.clip(RoundedCornerShape(14.dp))
                },
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModelBrandMark(
            modelId = modelId,
            displayName = title,
            sourceType = sourceType,
            size = 20.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (contextWindow != null && contextWindow > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatCompactTokenCount(contextWindow),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                painter = checkPainter,
                contentDescription = stringResource(R.string.ui_current_model_a0af8f),
                modifier = Modifier.size(18.dp),
                tint = contentColor,
            )
        }
    }
}

@Composable
internal fun ModelBrandMark(
    modelId: String?,
    sourceType: String?,
    size: Dp,
    displayName: String? = null,
) {
    val logo = modelOrProviderBrandLogoRes(modelId, sourceType, displayName)
    if (logo != null) {
        Image(
            painter = painterResource(logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(MiuixTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Router),
                contentDescription = null,
                modifier = Modifier.size(size * 0.56f),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

private val ModelPopupWidth = 248.dp

/** 不超过这个数量时弹窗一眼就能看完，不需要搜索。 */
private const val ModelPopupLimit = 8

private const val SelectionConfirmMs = 140L

private const val MODEL_PICKER_PREFS = "eta_model_picker_prefs"
private const val KEY_COLLAPSED_PROVIDERS = "collapsed_provider_ids"
private const val KEY_EXPANDED_PROVIDERS = "expanded_provider_ids"
