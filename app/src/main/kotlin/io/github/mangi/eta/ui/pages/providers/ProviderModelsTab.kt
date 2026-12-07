@file:android.annotation.SuppressLint("LocalContextGetResourceValueCall")

package io.github.mangi.eta.ui.pages.providers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.itos.coui.checkbox.Checkbox as CouiCheckbox
import com.itos.coui.checkbox.CouiCheckboxDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch as CouiSwitch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.auth.ProviderAuthException
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.data.model.ImageGenerationSettings
import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.ModelPricing
import io.github.mangi.eta.data.model.OfficialModelPrices
import io.github.mangi.eta.data.model.ModelReasoningCapabilities
import io.github.mangi.eta.data.model.ProviderAuthModes
import io.github.mangi.eta.data.model.GeminiProviderSetting
import io.github.mangi.eta.data.provider.ModelCapabilityPresets
import io.github.mangi.eta.data.provider.GeminiModelCapabilities
import io.github.mangi.eta.data.model.ProviderSetting
import io.github.mangi.eta.data.model.withModels
import io.github.mangi.eta.data.model.ReasoningEffort
import io.github.mangi.eta.data.repository.ModelRepository
import io.github.mangi.eta.data.repository.RemoteModelFetcher
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.EtaChoiceChip
import io.github.mangi.eta.ui.components.EtaPreferenceGroupItem
import io.github.mangi.eta.ui.components.MiuixDialogActions
import io.github.mangi.eta.ui.components.StatusError
import io.github.mangi.eta.ui.components.StatusSuccess
import io.github.mangi.eta.ui.components.coui.CouiButton
import io.github.mangi.eta.ui.components.coui.CouiButtonRole
import io.github.mangi.eta.ui.components.coui.CouiConfirmDialog
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiSearchBarBox
import io.github.mangi.eta.ui.components.coui.CouiSectionTitle
import io.github.mangi.eta.ui.components.coui.CouiTextField
import io.github.mangi.eta.ui.model.ModelSearchQuery
import io.github.mangi.eta.ui.model.formatCompactTokenCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val editableReasoningEfforts = listOf(
    ReasoningEffort.OFF,
    ReasoningEffort.MINIMAL,
    ReasoningEffort.LOW,
    ReasoningEffort.MEDIUM,
    ReasoningEffort.HIGH,
    ReasoningEffort.XHIGH,
    ReasoningEffort.MAX,
)

/**
 * 常见上下文窗口档位。取十进制整数：标称 262,144、1,048,576 的模型按 256K、1M 填写只会略早压缩，
 * 不会越过真实上限。
 */
internal val contextWindowPresets = listOf(128_000, 200_000, 256_000, 1_000_000)

private val modelDialogBodyMaxHeight = 520.dp
private val modelDialogChromeHeight = 112.dp

private fun Modifier.modelDialogScrollableBody(): Modifier = layout { measurable, constraints ->
    // 从弹窗实际约束中为标题、间距和操作栏让出空间，避免横屏时底部按钮被内容挤出边界。
    val fallbackMaxHeight = modelDialogBodyMaxHeight.roundToPx()
    val reservedHeight = modelDialogChromeHeight.roundToPx()
    val maxHeight = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight - reservedHeight)
            .coerceAtLeast(1)
            .coerceAtMost(fallbackMaxHeight)
    } else {
        fallbackMaxHeight
    }
    val placeable = measurable.measure(
        constraints.copy(
            minHeight = constraints.minHeight.coerceAtMost(maxHeight),
            maxHeight = maxHeight,
        ),
    )
    layout(placeable.width, placeable.height) {
        placeable.place(0, 0)
    }
}

internal fun contextWindowInputError(
    value: String,
    errorMessage: String = "Context window must be a positive integer",
): String? {
    val normalized = value.trim()
    return if (normalized.toIntOrNull()?.let { it > 0 } == true) {
        null
    } else {
        errorMessage
    }
}

internal fun filterProviderModels(models: List<Model>, query: String): List<Model> {
    val search = ModelSearchQuery(query)
    return models
        .sortedBy { it.sortOrder }
        .filter { model -> search.matches(model.displayName, model.modelId) }
}

@Composable
internal fun ProviderModelsTab(
    provider: ProviderSetting,
    scope: CoroutineScope,
    isNew: Boolean = false,
    draftModels: List<Model> = provider.models,
    onDraftModelsChange: (List<Model>) -> Unit = {},
    scrollBehavior: ScrollBehavior? = null,
    nestedScrollConnection: NestedScrollConnection? = scrollBehavior?.nestedScrollConnection,
    contentSidePadding: Dp,
) {
    val context = LocalContext.current
    val fetchScope = rememberCoroutineScope()
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow().collectAsState(initial = null)
    var isFetching by remember { mutableStateOf(false) }
    var isMutatingModel by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var editingModel by remember { mutableStateOf<Model?>(null) }
    var isCreatingModel by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var modelPendingDelete by remember { mutableStateOf<Model?>(null) }
    var selectionMode by remember(provider.id) { mutableStateOf(false) }
    // 退出多选时不清空已选集合：编辑栏和删除按钮还在退场动画里，清空会让数量闪成 0。
    // 下次进入多选会整体替换为当次长按的模型，旧集合不会带进新一轮选择。
    var selectedModelIds by remember(provider.id) { mutableStateOf(setOf<String>()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var modelSearchQuery by remember(provider.id) { mutableStateOf("") }
    var pendingImport by remember(provider.id) { mutableStateOf<RemoteModelImport?>(null) }
    val models = if (isNew) draftModels else provider.models
    val normalizedModelSearchQuery = modelSearchQuery.trim()
    val filteredModels = remember(models, modelSearchQuery) {
        filterProviderModels(models, modelSearchQuery)
    }

    val selectionBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = selectionBackState,
        isBackEnabled = selectionMode,
        onBackCompleted = {
            selectionMode = false
        },
    )

    val uiStyle = LocalUiStyle.current
    val onPullRemoteModels: () -> Unit = {
        fetchScope.launch {
            isFetching = true
            message = null
            try {
                val fetchProvider = if (isNew) {
                    provider.withModels(models)
                } else provider
                val catalog = RemoteModelFetcher.fetchCatalog(fetchProvider).getOrElse { throwable ->
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: throwable.javaClass.simpleName,
                    )
                    return@launch
                }
                if (!isNew && ProviderAuthModes.isOAuth(provider.authMode)) {
                    val sync = ModelRepository.syncRemoteCatalog(catalog)
                    RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    message = buildString {
                        append("已同步 ${sync.fetchedCount} 个远端模型")
                        // 账号目录会静默淘汰远端不再返回的模型，条数要报出来。
                        if (sync.removedCount > 0) append("，移除 ${sync.removedCount} 个下线模型")
                    }
                    return@launch
                }
                val candidates = if (isNew) {
                    catalog.models.filter { fetched -> models.none { it.modelId.equals(fetched.modelId, ignoreCase = true) } }
                } else ModelRepository.newRemoteModels(provider.id, catalog.models)
                if (candidates.isNotEmpty()) {
                    pendingImport = RemoteModelImport(catalog, candidates)
                    return@launch
                }
                if (isNew) {
                    message = if (catalog.models.isEmpty()) {
                        context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                    } else "已获取 ${catalog.models.size} 个远端模型，请选择后添加"
                    pendingImport = RemoteModelImport(catalog, candidates)
                    return@launch
                }
                val sync = ModelRepository.syncRemoteCatalog(catalog, emptySet())
                if (sync.applied) {
                    RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                }
                message = when {
                    sync.removedCount > 0 ->
                        context.getString(R.string.provider_models_removed, sync.removedCount)
                    sync.applied -> context.getString(R.string.provider_models_up_to_date)
                    else -> context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                message = context.getString(
                    R.string.provider_error,
                    throwable.message ?: context.getString(R.string.provider_sync_failed),
                )
            } finally {
                isFetching = false
            }
        }
    }
    val onOpenAddCustomModel: () -> Unit = {
        editorError = null
        isCreatingModel = true
        editingModel = Model(
            id = "",
            modelId = "",
            displayName = context.getString(R.string.page_custom_model_25be0f),
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .then(if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier),
            contentPadding = PaddingValues(
                start = contentSidePadding,
                end = contentSidePadding,
            ),
            overscrollEffect = null,
        ) {
            item(key = "actions", contentType = "section") {
                AnimatedVisibility(
                    visible = !selectionMode,
                    enter = expandVertically(selectionMotion(), expandFrom = Alignment.Top) +
                        fadeIn(selectionFade(delayMillis = SelectionMotionMillis / 3)),
                    exit = shrinkVertically(selectionMotion(), shrinkTowards = Alignment.Top) +
                        fadeOut(selectionFade()),
                ) {
                    ProviderSection(title = stringResource(R.string.ui_model_management_183414)) {
                        val pullTitle = if (isFetching) context.getString(R.string.page_retrieving_a880c9)
                        else context.getString(R.string.page_automatically_pull_from_remote_f883d0)
                        val pullSummary = stringResource(R.string.provider_models_endpoint_summary, provider.baseUrl)
                        val customTitle = stringResource(R.string.ui_add_custom_model_a5ddc0)
                        val customSummary = stringResource(R.string.ui_manually_fill_in_the_display_name_and_model_id_077a7b)
                        if (uiStyle == AppearanceUiStyle.COUI) {
                            CouiPreference(
                                title = pullTitle,
                                summary = pullSummary,
                                enabled = !isFetching && !isMutatingModel,
                                onClick = onPullRemoteModels,
                            )
                            Divider()
                            CouiPreference(
                                title = customTitle,
                                summary = customSummary,
                                enabled = !isFetching && !isMutatingModel,
                                onClick = onOpenAddCustomModel,
                            )
                        } else {
                            ArrowPreference(
                                title = pullTitle,
                                summary = pullSummary,
                                enabled = !isFetching && !isMutatingModel,
                                onClick = onPullRemoteModels,
                            )
                            ArrowPreference(
                                title = customTitle,
                                summary = customSummary,
                                enabled = !isFetching && !isMutatingModel,
                                onClick = onOpenAddCustomModel,
                            )
                        }
                        message?.let {
                            Text(
                                text = it,
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (it.startsWith(context.getString(R.string.page_fail_3e3c80))) StatusError else StatusSuccess,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }

            item(key = "model_search", contentType = "search") {
                if (uiStyle == AppearanceUiStyle.COUI) {
                    CouiSearchBarBox(
                        query = modelSearchQuery,
                        onQueryChange = { modelSearchQuery = it },
                        placeholder = stringResource(R.string.ui_search_model_df5586),
                    )
                } else {
                    InputField(
                        query = modelSearchQuery,
                        onQueryChange = { modelSearchQuery = it },
                        onSearch = {},
                        expanded = false,
                        onExpandedChange = {},
                        label = stringResource(R.string.ui_search_model_df5586),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(top = 4.dp, bottom = 8.dp),
                    )
                }
            }

            val modelListTitle = if (normalizedModelSearchQuery.isBlank()) {
                context.getString(R.string.provider_model_list_count, models.size)
            } else {
                context.getString(
                    R.string.provider_model_list_matches,
                    filteredModels.size,
                    models.size,
                )
            }
            if (models.isEmpty() || filteredModels.isEmpty()) {
                item(key = "models_empty", contentType = "empty") {
                    ProviderSection(
                        title = modelListTitle,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (models.isEmpty()) {
                                    context.getString(R.string.page_there_is_no_model_yet_please_pull_it_from_the_remote_ced865)
                                } else {
                                    context.getString(R.string.page_no_matching_model_found_ae7e96)
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            } else {
                item(key = "models_title", contentType = "section_title") {
                    if (selectionMode) {
                        val visibleIds = filteredModels.mapTo(mutableSetOf()) { it.id }
                        val allVisibleSelected = visibleIds.isNotEmpty() && selectedModelIds.containsAll(visibleIds)
                        val selectedTitle = pluralStringResource(
                            R.plurals.provider_models_selected,
                            selectedModelIds.size,
                            selectedModelIds.size,
                        )
                        val actionLabel = stringResource(
                            if (allVisibleSelected) R.string.page_select_none_ba20eb else R.string.page_select_all_3e44b2,
                        )
                        val onToggleSelectAll: () -> Unit = {
                            selectedModelIds = if (allVisibleSelected) {
                                selectedModelIds - visibleIds
                            } else {
                                selectedModelIds + visibleIds
                            }
                        }
                        if (uiStyle == AppearanceUiStyle.COUI) {
                            CouiSectionTitle(text = selectedTitle) {
                                SelectionHeaderAction(
                                    text = actionLabel,
                                    color = MiuixTheme.colorScheme.primary,
                                    enabled = !isFetching && !isMutatingModel && visibleIds.isNotEmpty(),
                                    onClick = onToggleSelectAll,
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SmallTitle(
                                    text = selectedTitle,
                                    modifier = Modifier.weight(1f),
                                )
                                SelectionHeaderAction(
                                    text = actionLabel,
                                    color = MiuixTheme.colorScheme.primary,
                                    enabled = !isFetching && !isMutatingModel && visibleIds.isNotEmpty(),
                                    onClick = onToggleSelectAll,
                                )
                            }
                        }
                    } else if (uiStyle == AppearanceUiStyle.COUI) {
                        CouiSectionTitle(text = modelListTitle)
                    } else {
                        SmallTitle(modelListTitle)
                    }
                }
                itemsIndexed(
                    items = filteredModels,
                    key = { _, model -> "model:${model.id}" },
                    contentType = { _, _ -> "model" },
                ) { index, model ->
                    EtaPreferenceGroupItem(
                        isFirst = index == 0,
                        isLast = index == filteredModels.lastIndex,
                    ) {
                        ModelListItem(
                            model = model,
                            enabled = !isFetching && !isMutatingModel,
                            isSelected = model.id == selectedModelId,
                            selectionMode = selectionMode,
                            checked = model.id in selectedModelIds,
                            onToggleChecked = {
                                selectedModelIds = if (model.id in selectedModelIds) {
                                    selectedModelIds - model.id
                                } else {
                                    selectedModelIds + model.id
                                }
                            },
                            onEnterSelection = {
                                selectionMode = true
                                selectedModelIds = setOf(model.id)
                            },
                            onEdit = {
                                editorError = null
                                isCreatingModel = false
                                editingModel = model
                            },
                            onSetCurrent = {
                                if (isNew) {
                                    message = "请先创建服务商，再切换当前模型"
                                } else scope.launch {
                                    try {
                                        RuntimeConfigRepository.setSelectedModelId(model.id)
                                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: ProviderAuthException) {
                                        message = context.getString(
                                            R.string.provider_error,
                                            failure.message ?: context.getString(R.string.state_ui_model_switching_failed_please_try_again_later_4af439),
                                        )
                                    } catch (_: Exception) {
                                        message = context.getString(
                                            R.string.provider_error,
                                            context.getString(R.string.state_ui_model_switching_failed_please_try_again_later_4af439),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
                item(key = "models_section_gap", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            item(key = "bottom_spacer", contentType = "spacer") {
                // 多选操作栏悬浮在底部时，预留高度避免遮挡最后一个列表项；其余情况与大圆角屏幕下沿保持间距
                Spacer(
                    modifier = Modifier
                        .height(if (selectionMode) 88.dp else 24.dp)
                        .navigationBarsPadding(),
                )
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(selectionMotion()) { it } + fadeIn(selectionFade()),
            exit = slideOutVertically(selectionMotion()) { it } + fadeOut(selectionFade()),
        ) {
            ModelDeleteBar(
                selectedCount = selectedModelIds.size,
                enabled = !isFetching && !isMutatingModel,
                onCancel = { selectionMode = false },
                onDelete = { showBatchDeleteDialog = true },
            )
        }
    }

    editingModel?.let { model ->
        ModelEditDialog(
            nativeGemini = provider is GeminiProviderSetting,
            model = model,
            isNew = isCreatingModel,
            isSaving = isMutatingModel,
            error = editorError,
            onDismiss = {
                if (!isMutatingModel) editingModel = null
            },
            onSubmit = { updated ->
                if (isMutatingModel) return@ModelEditDialog
                if (isNew) {
                    val next = if (isCreatingModel) models + updated.copy(
                        id = updated.id.ifBlank { ModelRepository.newId() },
                        source = io.github.mangi.eta.data.model.ModelSource.MANUAL,
                        sortOrder = models.size,
                    ) else models.map { if (it.id == updated.id) updated else it }
                    onDraftModelsChange(next)
                    editingModel = null
                    message = context.getString(R.string.provider_model_saved, updated.displayName)
                    return@ModelEditDialog
                }
                scope.launch {
                    isMutatingModel = true
                    editorError = null
                    try {
                        val saved = ModelRepository.saveModel(provider.id, updated)
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                        editingModel = null
                        message = context.getString(R.string.provider_model_saved, saved.displayName)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        editorError = throwable.message ?: context.getString(R.string.page_save_failed_40525a)
                    } finally {
                        isMutatingModel = false
                    }
                }
            },
            onDelete = if (isCreatingModel) null else {
                {
                    modelPendingDelete = model
                    editingModel = null
                }
            },
        )
    }

    modelPendingDelete?.let { model ->
        val deleteConfirmText = if (isMutatingModel) context.getString(R.string.page_deleting_6f941d) else context.getString(R.string.page_delete_3755f5)
        val onConfirmDeleteModel: () -> Unit = {
            scope.launch {
                isMutatingModel = true
                try {
                    if (isNew) {
                        onDraftModelsChange(models.filterNot { it.id == model.id })
                    } else {
                        ModelRepository.deleteModel(provider.id, model.id)
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    }
                    message = context.getString(R.string.provider_model_deleted, model.displayName)
                    modelPendingDelete = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: context.getString(R.string.provider_delete_failed),
                    )
                    modelPendingDelete = null
                } finally {
                    isMutatingModel = false
                }
            }
        }
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiConfirmDialog(
                    visible = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    message = stringResource(R.string.provider_model_delete_summary, model.displayName),
                    confirmText = deleteConfirmText,
                    confirmEnabled = !isMutatingModel,
                    cancelEnabled = !isMutatingModel,
                    destructive = true,
                    onConfirm = onConfirmDeleteModel,
                    onDismissRequest = { if (!isMutatingModel) modelPendingDelete = null },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                OverlayDialog(
                    show = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    summary = stringResource(R.string.provider_model_delete_summary, model.displayName),
                    onDismissRequest = { if (!isMutatingModel) modelPendingDelete = null },
                ) {
                    MiuixDialogActions(
                        confirmText = deleteConfirmText,
                        cancelEnabled = !isMutatingModel,
                        confirmEnabled = !isMutatingModel,
                        destructive = true,
                        onCancel = { modelPendingDelete = null },
                        onConfirm = onConfirmDeleteModel,
                    )
                }
            }
        }
    }

    if (showBatchDeleteDialog) {
        val batchConfirmText = if (isMutatingModel) context.getString(R.string.page_deleting_6f941d) else context.getString(R.string.page_delete_3755f5)
        val batchSummary = pluralStringResource(
            R.plurals.provider_selected_delete_summary,
            selectedModelIds.size,
            selectedModelIds.size,
        )
        val onConfirmBatchDelete: () -> Unit = {
            scope.launch {
                val deletedCount = selectedModelIds.size
                isMutatingModel = true
                try {
                    if (isNew) {
                        onDraftModelsChange(models.filterNot { it.id in selectedModelIds })
                    } else {
                        ModelRepository.deleteModels(provider.id, selectedModelIds)
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    }
                    message = context.resources.getQuantityString(
                        R.plurals.provider_models_deleted,
                        deletedCount,
                        deletedCount,
                    )
                    showBatchDeleteDialog = false
                    selectionMode = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: context.getString(R.string.provider_delete_failed),
                    )
                    showBatchDeleteDialog = false
                } finally {
                    isMutatingModel = false
                }
            }
        }
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiConfirmDialog(
                    visible = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    message = batchSummary,
                    confirmText = batchConfirmText,
                    confirmEnabled = !isMutatingModel,
                    cancelEnabled = !isMutatingModel,
                    destructive = true,
                    onConfirm = onConfirmBatchDelete,
                    onDismissRequest = { if (!isMutatingModel) showBatchDeleteDialog = false },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                OverlayDialog(
                    show = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    summary = batchSummary,
                    onDismissRequest = { if (!isMutatingModel) showBatchDeleteDialog = false },
                ) {
                    MiuixDialogActions(
                        confirmText = batchConfirmText,
                        cancelEnabled = !isMutatingModel,
                        confirmEnabled = !isMutatingModel,
                        destructive = true,
                        onCancel = { showBatchDeleteDialog = false },
                        onConfirm = onConfirmBatchDelete,
                    )
                }
            }
        }
    }

    RemoteModelImportSheet(
        pending = pendingImport,
        onDismissRequest = { pendingImport = null },
        onConfirm = { pending, adopted ->
            pendingImport = null
            scope.launch {
                isMutatingModel = true
                try {
                    if (isNew) {
                        val merged = ModelRepository.mergeDraftRemoteModels(
                            existing = models,
                            fetched = pending.catalog.models,
                            adoptedModelIds = adopted,
                            authMode = provider.authMode,
                        )
                        val addedCount = merged.size - models.size
                        onDraftModelsChange(merged)
                        message = if (addedCount > 0) "已暂存 $addedCount 个模型" else context.getString(R.string.provider_models_up_to_date)
                        return@launch
                    }
                    val sync = ModelRepository.syncRemoteCatalog(pending.catalog, adopted)
                    if (sync.applied) {
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    }
                    message = when {
                        !sync.applied -> context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                        sync.addedCount > 0 && sync.removedCount > 0 -> context.getString(
                            R.string.provider_models_added_and_removed,
                            sync.addedCount,
                            sync.removedCount,
                        )
                        sync.addedCount > 0 -> context.resources.getQuantityString(
                            R.plurals.provider_models_added,
                            sync.addedCount,
                            sync.addedCount,
                        )
                        sync.removedCount > 0 ->
                            context.getString(R.string.provider_models_removed, sync.removedCount)
                        else -> context.getString(R.string.provider_models_up_to_date)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: context.getString(R.string.provider_sync_failed),
                    )
                } finally {
                    isMutatingModel = false
                }
            }
        },
    )
}

/** 进出多选的统一节奏：强调型减速曲线，起步干脆、收尾柔和，几处动画共用同一时长。 */
private const val SelectionMotionMillis = 360
private val SelectionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun <T> selectionMotion() = tween<T>(SelectionMotionMillis, easing = SelectionEasing)

private fun selectionFade(delayMillis: Int = 0) =
    tween<Float>(SelectionMotionMillis / 2, delayMillis = delayMillis, easing = LinearEasing)

@Composable
private fun SelectionHeaderAction(
    text: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.subtitle,
        color = if (enabled) color else MiuixTheme.colorScheme.disabledOnSecondaryVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/** 多选模式底部使用 Miuix 原生 FloatingToolbar 居中悬浮，避开手机屏幕底部大圆角裁切区。 */
@Composable
private fun ModelDeleteBar(
    selectedCount: Int,
    enabled: Boolean,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val active = enabled && selectedCount > 0
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPadding = if (navBarBottom > 0.dp) 20.dp + navBarBottom else 28.dp
    FloatingToolbar(
        outSidePadding = PaddingValues(
            start = 24.dp,
            top = 8.dp,
            end = 24.dp,
            bottom = bottomPadding,
        ),
        showDivider = true,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onCancel,
                cornerRadius = FloatingToolbarDefaults.CornerRadius,
                minHeight = 38.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            )
            TextButton(
                text = if (selectedCount > 0) {
                    pluralStringResource(R.plurals.provider_delete_models_action, selectedCount, selectedCount)
                } else {
                    stringResource(R.string.page_delete_3755f5)
                },
                enabled = active,
                onClick = onDelete,
                cornerRadius = FloatingToolbarDefaults.CornerRadius,
                minHeight = 38.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                colors = ButtonDefaults.textButtonColorsPrimary(
                    color = MiuixTheme.colorScheme.error,
                    textColor = MiuixTheme.colorScheme.onError,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ModelListItem(
    model: Model,
    enabled: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    checked: Boolean,
    onToggleChecked: () -> Unit,
    onEnterSelection: () -> Unit,
    onEdit: () -> Unit,
    onSetCurrent: () -> Unit,
    /** 非 null 时行尾多一个垃圾桶，直接进删除确认，不必先开编辑框。 */
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = enabled,
                onClick = if (selectionMode) onToggleChecked else onSetCurrent,
                onLongClick = {
                    if (selectionMode) onToggleChecked() else onEnterSelection()
                },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.displayName,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = if (isSelected && !selectionMode) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = model.modelId,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                capabilityTags(model).forEach { tag ->
                    TagChip(text = tag)
                }
                if (isSelected) {
                    TagChip(text = stringResource(R.string.ui_current_25e74d), tone = TagChipTone.Emphasized)
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (selectionMode) {
            when (LocalUiStyle.current) {
                AppearanceUiStyle.COUI -> {
                    val dark = CouiTheme.isDark
                    val colors = CouiPageDefaults.themeColors(dark)
                    CouiCheckbox(
                        modifier = Modifier.size(24.dp),
                        checked = checked,
                        enabled = enabled,
                        colors = CouiCheckboxDefaults.colors(colors.accent, dark),
                        shape = CouiCheckboxDefaults.shape,
                        borderShape = CouiCheckboxDefaults.borderShape,
                    )
                }
                AppearanceUiStyle.MIUIX -> {
                    Checkbox(
                        state = if (checked) ToggleableState.On else ToggleableState.Off,
                        onClick = onToggleChecked,
                        enabled = enabled,
                    )
                }
            }
        } else {
            if (onDelete != null) {
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.ui_delete_model_cf24da),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
            }
            IconButton(onClick = onEdit, enabled = enabled) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.ui_edit_model_parameters_ba4864),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        }
    }
}

@Composable
private fun ModelEditDialog(
    nativeGemini: Boolean,
    model: Model,
    isNew: Boolean,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (Model) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    val initialCapabilities = if (nativeGemini) GeminiModelCapabilities.resolveReasoning(model)
        else model.effectiveReasoningCapabilities
    val availableEfforts = if (nativeGemini) GeminiModelCapabilities.configurableEfforts else editableReasoningEfforts
    var displayName by remember(model.id, isNew) { mutableStateOf(model.displayName) }
    var modelId by remember(model.id, isNew) { mutableStateOf(model.modelId) }
    var contextWindowOverrideText by remember(model.id, isNew) {
        // 早先拉取、未写入窗口的模型也带着远端标注，打开编辑时直接预填；
        // 库里什么都没有时按模型名给一份预设建议值，保存后才落库。
        val stored = model.contextWindowOverride ?: model.contextWindow
        val suggested = ModelCapabilityPresets.forModel(model.modelId)?.contextWindow
        mutableStateOf((stored ?: suggested)?.toString().orEmpty())
    }
    var reasoningOverrideActive by remember(model.id, isNew) {
        mutableStateOf(
            model.reasoningOverride != null || model.reasoningCapabilitiesOverride != null
        )
    }
    var reasoningEnabled by remember(model.id, isNew) {
        mutableStateOf(
            if (nativeGemini) model.reasoningOverride ?: initialCapabilities?.supportedEfforts.orEmpty().isNotEmpty()
            else model.supportsReasoning
        )
    }
    var selectedReasoningEfforts by remember(model.id, isNew) {
        val capabilities = initialCapabilities
            ?: ModelCapabilityPresets.forModel(model.modelId)?.toCapabilities()
        mutableStateOf(
            capabilities
                ?.selectableEfforts
                ?.toSet()
                .orEmpty() + ReasoningEffort.DEFAULT
        )
    }
    // 生图模型由「新增生图模型」入口单独建供应商，不再提供单模型级开关；
    // 但生图调用需要的默认尺寸 · 格式 · 接口地址仍需可编辑。
    val imageGenerationEnabled = model.supportsImageGeneration
    var imageSizeText by remember(model.id, isNew) { mutableStateOf(model.defaultImageSize.orEmpty()) }
    var imageFormatText by remember(model.id, isNew) { mutableStateOf(model.defaultImageFormat.orEmpty()) }
    var imageEndpointText by remember(model.id, isNew) { mutableStateOf(model.imageEndpoint.orEmpty()) }
    // 计费单价：中转站和官方站同模型不同价，所以挂在模型上单独填，单位是每百万 token。
    // 计费单价：中转站按「官方价 × 倍率」卖，所以除了直接填价，还支持只填一个倍率。
    val officialPrice = remember(model.modelId) { OfficialModelPrices.find(model.modelId) }
    var priceMode by remember(model.id, isNew) {
        mutableStateOf(model.pricing?.mode ?: ModelPricing.MODE_MANUAL)
    }
    var multiplierText by remember(model.id, isNew) {
        val stored = model.pricing?.takeIf { it.isMultiplierMode }?.multiplier
        mutableStateOf(formatPriceInput(if (stored != null && stored > 0.0) stored else 1.0))
    }
    var priceInputText by remember(model.id, isNew) {
        mutableStateOf(
            formatPriceInput(
                model.pricing?.baseInputPerMillion
                    ?: model.pricing?.inputPerMillion
                    ?: officialPrice?.inputPerMillion,
            ),
        )
    }
    var priceCachedText by remember(model.id, isNew) {
        mutableStateOf(
            formatPriceInput(
                model.pricing?.baseCachedInputPerMillion
                    ?: model.pricing?.cachedInputPerMillion
                    ?: officialPrice?.cachedInputPerMillion,
            ),
        )
    }
    var priceOutputText by remember(model.id, isNew) {
        mutableStateOf(
            formatPriceInput(
                model.pricing?.baseOutputPerMillion
                    ?: model.pricing?.outputPerMillion
                    ?: officialPrice?.outputPerMillion,
            ),
        )
    }
    var priceCurrency by remember(model.id, isNew) {
        mutableStateOf(
            model.pricing?.currency ?: officialPrice?.currency ?: ModelPricing.DEFAULT_CURRENCY,
        )
    }
    fun editedPricing(): ModelPricing? {
        val input = priceInputText.trim().toDoubleOrNull() ?: 0.0
        val cached = priceCachedText.trim().toDoubleOrNull() ?: 0.0
        val output = priceOutputText.trim().toDoubleOrNull() ?: 0.0
        if (priceMode == ModelPricing.MODE_MULTIPLIER) {
            val multiplier = multiplierText.trim().toDoubleOrNull() ?: 0.0
            if (multiplier <= 0.0) return null
            // 基准价留空时交给内置参考价，这里存 0 表示「用官方的」。
            return ModelPricing(
                mode = ModelPricing.MODE_MULTIPLIER,
                multiplier = multiplier,
                baseInputPerMillion = input.coerceAtLeast(0.0),
                baseCachedInputPerMillion = cached.coerceAtLeast(0.0),
                baseOutputPerMillion = output.coerceAtLeast(0.0),
                currency = priceCurrency,
            )
        }
        if (input <= 0.0 && cached <= 0.0 && output <= 0.0) return null
        return ModelPricing(
            inputPerMillion = input.coerceAtLeast(0.0),
            cachedInputPerMillion = cached.coerceAtLeast(0.0),
            outputPerMillion = output.coerceAtLeast(0.0),
            currency = priceCurrency,
        )
    }
    val contextError = contextWindowInputError(contextWindowOverrideText)
    // 生图模型不参与对话，不需要上下文窗口：调用图像接口只用 model/prompt/size/n，
    // 因此不校验窗口，保存按钮也不会因为窗口留空而禁用。
    val isImageModel = imageGenerationEnabled
    val contextRequired = !isImageModel
    val effectiveContextError = contextError.takeIf { contextRequired }

    // 手填 Model ID 时按预设即时预填上下文窗口与思考档位：
    // 用户手动改过的值不覆盖，只在“空着”或“仍是上一个建议值”时跟着换。
    fun applyPresetForModelId(id: String) {
        val preset = ModelCapabilityPresets.forModel(id) ?: return
        val current = contextWindowOverrideText.trim().toIntOrNull()
        val previousSuggestion = ModelCapabilityPresets.forModel(model.modelId)?.contextWindow
        if (contextWindowOverrideText.isBlank() || (current != null && current == previousSuggestion)) {
            preset.contextWindow?.let { contextWindowOverrideText = it.toString() }
        }
        if (!reasoningOverrideActive) {
            val capabilities = preset.toCapabilities()
            if (capabilities.supportedEfforts.isNotEmpty()) {
                reasoningEnabled = true
                selectedReasoningEfforts = capabilities.selectableEfforts.toSet() + ReasoningEffort.DEFAULT
            }
        }
    }

    fun resetAutomaticReasoning() {
        reasoningOverrideActive = false
        val automaticCapabilities = if (nativeGemini) GeminiModelCapabilities.resolveReasoning(
            model.copy(modelId = modelId, reasoningOverride = null, reasoningCapabilitiesOverride = null),
        ) else model.reasoningCapabilities
        reasoningEnabled = if (nativeGemini) automaticCapabilities?.supportedEfforts.orEmpty().isNotEmpty()
            else model.reasoning == true
        selectedReasoningEfforts = automaticCapabilities
            ?.selectableEfforts
            ?.toSet()
            .orEmpty() + ReasoningEffort.DEFAULT
    }

    fun updated(): Model = model.copy(
        displayName = displayName.trim(),
        modelId = modelId.trim(),
        contextWindowOverride = contextWindowOverrideText.trim()
            .takeIf(String::isNotEmpty)
            ?.toInt(),
        reasoningOverride = reasoningEnabled.takeIf { reasoningOverrideActive },
        // 识别标记不再由弹窗编辑；生图生成参数仍按输入写回。
        imageGeneration = model.imageGeneration,
        imageGenerationOverride = model.imageGenerationOverride,
        imageEndpoint = imageEndpointText.trim().takeIf(String::isNotEmpty),
        defaultImageSize = imageSizeText.trim().takeIf(String::isNotEmpty),
        defaultImageFormat = imageFormatText.trim().takeIf(String::isNotEmpty),
        pricing = editedPricing(),
        reasoningCapabilitiesOverride = if (reasoningOverrideActive && reasoningEnabled) {
            val canDisable = !nativeGemini && ReasoningEffort.OFF in selectedReasoningEfforts
            (model.effectiveReasoningCapabilities ?: ModelReasoningCapabilities()).copy(
                supportedEfforts = availableEfforts.filter { effort ->
                    effort != ReasoningEffort.OFF && effort in selectedReasoningEfforts
                },
                defaultEffort = model.effectiveReasoningCapabilities
                    ?.defaultEffort
                    ?.takeIf { it in selectedReasoningEfforts },
                defaultEnabled = true,
                mandatory = !canDisable,
                canDisable = canDisable,
            )
        } else {
            null
        },
    )

    val dialogTitle = if (isNew) context.getString(R.string.page_add_model_532a64) else context.getString(R.string.page_edit_model_29e31e)
    val confirmText = if (isSaving) context.getString(R.string.page_saving_d70d42) else context.getString(R.string.page_save_fadf24)
    val confirmEnabled = !isSaving &&
        displayName.isNotBlank() &&
        modelId.isNotBlank() &&
        effectiveContextError == null
    val contextValue = contextWindowOverrideText.toIntOrNull()
    val thinkingTitle = if (nativeGemini) "配置思考档位" else stringResource(R.string.ui_support_thinking_5b9e4c)
    val thinkingSummary = if (nativeGemini) {
        "关闭时仅使用 Default，不发送档位参数；不会关闭模型自身的思考。"
    } else if (reasoningOverrideActive) {
        stringResource(R.string.page_covered_model_automatic_capabilities_3fa7d4)
    } else {
        stringResource(if (model.reasoning == true) R.string.provider_auto_reasoning_detected
            else R.string.provider_auto_reasoning_unknown)
    }

    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            val dark = CouiTheme.isDark
            val colors = CouiPageDefaults.themeColors(dark)
            val contextRightLabel = when {
                contextWindowOverrideText.isBlank() -> null
                effectiveContextError != null -> stringResource(R.string.provider_context_window_invalid)
                contextValue != null -> stringResource(R.string.provider_context_window_value, formatCompactTokenCount(contextValue))
                else -> null
            }
            CouiConfirmDialog(
                visible = true,
                title = dialogTitle,
                message = null,
                confirmText = confirmText,
                confirmEnabled = confirmEnabled,
                cancelEnabled = !isSaving,
                onConfirm = { onSubmit(updated()) },
                onDismissRequest = { if (!isSaving) onDismiss() },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CouiTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = stringResource(R.string.ui_display_name_ed16be),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    CouiTextField(
                        value = modelId,
                        onValueChange = { value -> modelId = value; applyPresetForModelId(value) },
                        label = "Model ID",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    // 生图模型不需要上下文窗口，整个区块收起，避免让人以为要填。
                    if (contextRequired) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CouiTextField(
                                value = contextWindowOverrideText,
                                onValueChange = { value -> contextWindowOverrideText = value.filter(Char::isDigit) },
                                label = stringResource(R.string.ui_context_length_tokens_227860),
                                rightLabel = contextRightLabel,
                                rightLabelColor = if (effectiveContextError != null && contextWindowOverrideText.isNotBlank()) {
                                    StatusError
                                } else {
                                    colors.summary
                                },
                                placeholder = stringResource(R.string.provider_context_window_hint),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                contextWindowPresets.forEach { preset ->
                                    EtaChoiceChip(
                                        text = formatCompactTokenCount(preset),
                                        selected = contextValue == preset,
                                        onClick = { contextWindowOverrideText = preset.toString() },
                                        enabled = !isSaving,
                                    )
                                }
                            }
                        }

                        Divider(startIndent = 0.dp, endIndent = 0.dp)
                    }

                    // 计费单价：全部塞进三行，避免一列输入框把弹窗撑长。
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val multiplierMode = priceMode == ModelPricing.MODE_MULTIPLIER
                        val officialInputHint = officialPrice?.let {
                            formatPriceInput(it.inputPerMillion)
                        }?.takeIf { it.isNotBlank() } ?: "0"
                        val officialCachedHint = officialPrice?.let {
                            formatPriceInput(it.cachedInputPerMillion)
                        }?.takeIf { it.isNotBlank() } ?: "0"
                        val officialOutputHint = officialPrice?.let {
                            formatPriceInput(it.outputPerMillion)
                        }?.takeIf { it.isNotBlank() } ?: "0"
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EtaChoiceChip(
                                text = "按价格",
                                selected = !multiplierMode,
                                onClick = { priceMode = ModelPricing.MODE_MANUAL },
                                enabled = !isSaving,
                            )
                            EtaChoiceChip(
                                text = "按倍率",
                                selected = multiplierMode,
                                onClick = { priceMode = ModelPricing.MODE_MULTIPLIER },
                                enabled = !isSaving,
                            )
                            ModelPricing.CURRENCIES.forEach { currency ->
                                EtaChoiceChip(
                                    text = currency,
                                    selected = priceCurrency == currency,
                                    onClick = { priceCurrency = currency },
                                    enabled = !isSaving,
                                )
                            }
                        }
                        if (multiplierMode) {
                            CouiTextField(
                                value = multiplierText,
                                onValueChange = { value -> multiplierText = filterPriceInput(value) },
                                label = "倍率（0.6 表示 6 折）",
                                rightLabel = OfficialModelPrices.multiplierLabel(
                                    multiplierText.trim().toDoubleOrNull() ?: 0.0,
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CouiTextField(
                                value = priceInputText,
                                onValueChange = { value -> priceInputText = filterPriceInput(value) },
                                modifier = Modifier.weight(1f),
                                label = "输入",
                                placeholder = officialInputHint,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                            )
                            CouiTextField(
                                value = priceOutputText,
                                onValueChange = { value -> priceOutputText = filterPriceInput(value) },
                                modifier = Modifier.weight(1f),
                                label = "输出",
                                placeholder = officialOutputHint,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                            CouiTextField(
                                value = priceCachedText,
                                onValueChange = { value -> priceCachedText = filterPriceInput(value) },
                                modifier = Modifier.weight(1f),
                                label = "缓存",
                                placeholder = officialCachedHint,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                            )
                        }
                        val previewPricing = editedPricing()?.resolve(model.modelId)
                        if (previewPricing != null) {
                            // 三段等宽铺满整行，右侧不再留空。
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    "输入" to previewPricing.inputPerMillion,
                                    "输出" to previewPricing.outputPerMillion,
                                    "缓存" to previewPricing.cachedInputPerMillion,
                                ).forEach { (label, price) ->
                                    Text(
                                        text = label + " " + formatUnitPrice(price, previewPricing.currency),
                                        modifier = Modifier.weight(1f),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "填好价格后显示实际单价",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Divider(startIndent = 0.dp, endIndent = 0.dp)

                    // 生图模型不参与对话，没有推理档位，整块思考配置隐藏。
                    if (!isImageModel) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isSaving) {
                                    reasoningOverrideActive = true
                                    reasoningEnabled = !reasoningEnabled
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                CouiText(
                                    text = thinkingTitle,
                                    kind = CouiTextKind.ItemTitle,
                                    color = colors.title,
                                )
                                CouiText(
                                    text = thinkingSummary,
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            CouiSwitch(
                                checked = reasoningEnabled,
                                onCheckedChange = { enabled ->
                                    reasoningOverrideActive = true
                                    reasoningEnabled = enabled
                                },
                                dark = dark,
                                colors = CouiSwitchDefaults.colors(colors.accent, dark),
                                enabled = !isSaving,
                            )
                        }

                        if (reasoningEnabled && availableEfforts.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                availableEfforts.forEach { effort ->
                                    val checked = effort in selectedReasoningEfforts
                                    EtaChoiceChip(
                                        text = effort.displayName,
                                        selected = checked,
                                        onClick = {
                                            reasoningOverrideActive = true
                                            selectedReasoningEfforts = if (checked) {
                                                selectedReasoningEfforts - effort
                                            } else {
                                                selectedReasoningEfforts + effort
                                            }
                                        },
                                        enabled = !isSaving,
                                    )
                                }
                            }
                            CouiText(
                                text = if (nativeGemini) "可手动选择档位，是否支持由服务端校验。Default 始终可用。"
                                else stringResource(R.string.ui_only_check_the_ranges_actually_supported_by_the_mode_2c343d),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        }
                    }
                    }

                    // 生图模型的尺寸、画质统一在「生图设置」里配，模型级不再单独设默认值。
                    error?.let { message ->
                        CouiText(
                            text = message,
                            kind = CouiTextKind.ItemSummary,
                            color = StatusError,
                        )
                    }

                    if (reasoningOverrideActive || onDelete != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (reasoningOverrideActive) {
                                CouiButton(
                                    text = stringResource(R.string.ui_restore_automatic_8d4e1e),
                                    enabled = !isSaving,
                                    onClick = ::resetAutomaticReasoning,
                                    minHeight = 38.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            onDelete?.let { delete ->
                                CouiButton(
                                    text = stringResource(R.string.ui_delete_model_cf24da),
                                    enabled = !isSaving,
                                    role = CouiButtonRole.Destructive,
                                    onClick = delete,
                                    minHeight = 38.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        AppearanceUiStyle.MIUIX -> {
            OverlayDialog(
                show = true,
                title = dialogTitle,
                onDismissRequest = { if (!isSaving) onDismiss() },
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .modelDialogScrollableBody()
                            .scrollEndHaptic()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        TextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = stringResource(R.string.ui_display_name_ed16be),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextField(
                            value = modelId,
                            onValueChange = { value -> modelId = value; applyPresetForModelId(value) },
                            label = "Model ID",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        // 生图模型同样收起窗口区块。
                        if (contextRequired) {
                            TextField(
                                value = contextWindowOverrideText,
                                onValueChange = { value -> contextWindowOverrideText = value.filter(Char::isDigit) },
                                label = stringResource(R.string.ui_context_length_tokens_227860),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 10.dp),
                            ) {
                                contextWindowPresets.forEach { preset ->
                                    EtaChoiceChip(
                                        text = formatCompactTokenCount(preset),
                                        selected = contextValue == preset,
                                        onClick = { contextWindowOverrideText = preset.toString() },
                                        enabled = !isSaving,
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    contextWindowOverrideText.isBlank() ->
                                        stringResource(R.string.provider_context_window_hint)
                                    effectiveContextError != null ->
                                        stringResource(R.string.provider_context_window_invalid)
                                    contextValue != null && contextValue !in contextWindowPresets ->
                                        stringResource(R.string.provider_context_window_value, formatCompactTokenCount(contextValue))
                                    else -> stringResource(R.string.provider_context_window_usage)
                                },
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (effectiveContextError != null && contextWindowOverrideText.isNotBlank()) {
                                    StatusError
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        // 计费单价：三行放下全部配置，不再一列到底。
                        val multiplierMode = priceMode == ModelPricing.MODE_MULTIPLIER
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EtaChoiceChip(
                                text = "按价格",
                                selected = !multiplierMode,
                                onClick = { priceMode = ModelPricing.MODE_MANUAL },
                                enabled = !isSaving,
                            )
                            EtaChoiceChip(
                                text = "按倍率",
                                selected = multiplierMode,
                                onClick = { priceMode = ModelPricing.MODE_MULTIPLIER },
                                enabled = !isSaving,
                            )
                            ModelPricing.CURRENCIES.forEach { currency ->
                                EtaChoiceChip(
                                    text = currency,
                                    selected = priceCurrency == currency,
                                    onClick = { priceCurrency = currency },
                                    enabled = !isSaving,
                                )
                            }
                        }
                        if (multiplierMode) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextField(
                                value = multiplierText,
                                onValueChange = { value -> multiplierText = filterPriceInput(value) },
                                label = "倍率（0.6 表示 6 折）",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextField(
                                value = priceInputText,
                                onValueChange = { value -> priceInputText = filterPriceInput(value) },
                                label = "输入",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            TextField(
                                value = priceOutputText,
                                onValueChange = { value -> priceOutputText = filterPriceInput(value) },
                                label = "输出",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            TextField(
                                value = priceCachedText,
                                onValueChange = { value -> priceCachedText = filterPriceInput(value) },
                                label = "缓存",
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val previewPricing = editedPricing()?.resolve(model.modelId)
                        if (previewPricing != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    "输入" to previewPricing.inputPerMillion,
                                    "输出" to previewPricing.outputPerMillion,
                                    "缓存" to previewPricing.cachedInputPerMillion,
                                ).forEach { (label, price) ->
                                    Text(
                                        text = label + " " + formatUnitPrice(price, previewPricing.currency),
                                        modifier = Modifier.weight(1f),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "填好价格后显示实际单价",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, top = 6.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isSaving) {
                                    reasoningOverrideActive = true
                                    reasoningEnabled = !reasoningEnabled
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = thinkingTitle,
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = thinkingSummary,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = reasoningEnabled,
                                onCheckedChange = { enabled ->
                                    reasoningOverrideActive = true
                                    reasoningEnabled = enabled
                                },
                                enabled = !isSaving,
                            )
                        }
                        if (reasoningEnabled) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 10.dp),
                            ) {
                                availableEfforts.forEach { effort ->
                                    val checked = effort in selectedReasoningEfforts
                                    EtaChoiceChip(
                                        text = effort.displayName,
                                        selected = checked,
                                        onClick = {
                                            reasoningOverrideActive = true
                                            selectedReasoningEfforts = if (checked) {
                                                selectedReasoningEfforts - effort
                                            } else {
                                                selectedReasoningEfforts + effort
                                            }
                                        },
                                        enabled = !isSaving,
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (nativeGemini) "可手动选择档位，是否支持由服务端校验。Default 始终可用。"
                            else stringResource(R.string.ui_only_check_the_ranges_actually_supported_by_the_mode_2c343d),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                        error?.let { message ->
                            Text(
                                text = message,
                                style = MiuixTheme.textStyles.footnote2,
                                color = StatusError,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        if (reasoningOverrideActive || onDelete != null) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp).offset(x = (-4).dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (reasoningOverrideActive) {
                                    Text(
                                        text = stringResource(R.string.ui_restore_automatic_8d4e1e),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                enabled = !isSaving,
                                                onClick = ::resetAutomaticReasoning,
                                            )
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                    )
                                }
                                onDelete?.let { delete ->
                                    Text(
                                        text = stringResource(R.string.ui_delete_model_cf24da),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.error,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !isSaving, onClick = delete)
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                    MiuixDialogActions(
                        confirmText = confirmText,
                        confirmEnabled = confirmEnabled,
                        cancelEnabled = !isSaving,
                        onCancel = onDismiss,
                        onConfirm = { onSubmit(updated()) },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun capabilityTags(model: Model): List<String> {
    val context = LocalContext.current
    return buildList {
    add(
        model.effectiveContextWindow?.let { contextWindow ->
            stringResource(
                R.string.provider_context_tag,
                formatCompactTokenCount(contextWindow),
            )
        } ?: context.getString(R.string.page_context_unknown_b6ae7b)
    )
    if (model.supportsReasoning) add(context.getString(R.string.page_support_thinking_5b9e4c))
    }
}

/**
 * 配置页里的模型管理：拉取、手动添加、搜索、列表与编辑全部就位，
 * 不用先跳到独立页面才能拉模型。
 */
@Composable
internal fun ProviderModelsSection(
    provider: ProviderSetting,
    isNew: Boolean,
    draftModels: List<Model>,
    onDraftModelsChange: (List<Model>) -> Unit,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow().collectAsState(initial = null)
    val models = if (isNew) draftModels else provider.models
    var isFetching by remember { mutableStateOf(false) }
    var isMutatingModel by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var editingModel by remember { mutableStateOf<Model?>(null) }
    var isCreatingModel by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var modelPendingDelete by remember { mutableStateOf<Model?>(null) }
    var modelSearchQuery by remember(provider.id) { mutableStateOf("") }
    var pendingImport by remember(provider.id) { mutableStateOf<RemoteModelImport?>(null) }
    val normalizedQuery = modelSearchQuery.trim()
    val filteredModels = remember(models, modelSearchQuery) {
        filterProviderModels(models, modelSearchQuery)
    }

    val onPullRemoteModels: () -> Unit = {
        scope.launch {
            isFetching = true
            message = null
            try {
                val fetchProvider = if (isNew) provider.withModels(models) else provider
                val catalog = RemoteModelFetcher.fetchCatalog(fetchProvider).getOrElse { throwable ->
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: throwable.javaClass.simpleName,
                    )
                    return@launch
                }
                if (!isNew && ProviderAuthModes.isOAuth(provider.authMode)) {
                    val sync = ModelRepository.syncRemoteCatalog(catalog)
                    RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    message = buildString {
                        append("已同步 ${sync.fetchedCount} 个远端模型")
                        if (sync.removedCount > 0) append("，移除 ${sync.removedCount} 个下线模型")
                    }
                    return@launch
                }
                val candidates = if (isNew) {
                    catalog.models.filter { fetched -> models.none { it.modelId.equals(fetched.modelId, ignoreCase = true) } }
                } else {
                    ModelRepository.newRemoteModels(provider.id, catalog.models)
                }
                if (candidates.isNotEmpty()) {
                    pendingImport = RemoteModelImport(catalog, candidates)
                    return@launch
                }
                if (isNew) {
                    message = if (catalog.models.isEmpty()) {
                        context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                    } else "已获取 ${catalog.models.size} 个远端模型，请选择后添加"
                    pendingImport = RemoteModelImport(catalog, candidates)
                    return@launch
                }
                val sync = ModelRepository.syncRemoteCatalog(catalog, emptySet())
                if (sync.applied) {
                    RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                }
                message = when {
                    sync.removedCount > 0 ->
                        context.getString(R.string.provider_models_removed, sync.removedCount)
                    sync.applied -> context.getString(R.string.provider_models_up_to_date)
                    else -> context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                message = context.getString(
                    R.string.provider_error,
                    throwable.message ?: context.getString(R.string.provider_sync_failed),
                )
            } finally {
                isFetching = false
            }
        }
    }
    val onOpenAddCustomModel: () -> Unit = {
        editorError = null
        isCreatingModel = true
        editingModel = Model(
            id = "",
            modelId = "",
            displayName = context.getString(R.string.page_custom_model_25be0f),
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        ProviderSection(title = stringResource(R.string.ui_model_management_183414)) {
            val pullTitle = if (isFetching) {
                context.getString(R.string.page_retrieving_a880c9)
            } else {
                context.getString(R.string.page_automatically_pull_from_remote_f883d0)
            }
            val pullSummary = stringResource(R.string.provider_models_endpoint_summary, provider.baseUrl)
            val customTitle = stringResource(R.string.ui_add_custom_model_a5ddc0)
            val customSummary = stringResource(R.string.ui_manually_fill_in_the_display_name_and_model_id_077a7b)
            if (uiStyle == AppearanceUiStyle.COUI) {
                CouiPreference(
                    title = pullTitle,
                    summary = pullSummary,
                    enabled = !isFetching && !isMutatingModel,
                    onClick = onPullRemoteModels,
                )
                Divider()
                CouiPreference(
                    title = customTitle,
                    summary = customSummary,
                    enabled = !isFetching && !isMutatingModel,
                    onClick = onOpenAddCustomModel,
                )
            } else {
                ArrowPreference(
                    title = pullTitle,
                    summary = pullSummary,
                    enabled = !isFetching && !isMutatingModel,
                    onClick = onPullRemoteModels,
                )
                ArrowPreference(
                    title = customTitle,
                    summary = customSummary,
                    enabled = !isFetching && !isMutatingModel,
                    onClick = onOpenAddCustomModel,
                )
            }
            message?.let {
                Text(
                    text = it,
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (it.startsWith(context.getString(R.string.page_fail_3e3c80))) {
                        StatusError
                    } else {
                        StatusSuccess
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        if (uiStyle == AppearanceUiStyle.COUI) {
            // 上下都用分区标题的同一档间距，避免上紧下松。
            CouiSearchBarBox(
                query = modelSearchQuery,
                onQueryChange = { modelSearchQuery = it },
                placeholder = stringResource(R.string.ui_search_model_df5586),
                modifier = Modifier.padding(top = CouiPageDefaults.categoryTopSpacing),
            )
        } else {
            InputField(
                query = modelSearchQuery,
                onQueryChange = { modelSearchQuery = it },
                onSearch = {},
                expanded = false,
                onExpandedChange = {},
                label = stringResource(R.string.ui_search_model_df5586),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp),
            )
        }

        val modelListTitle = if (normalizedQuery.isBlank()) {
            context.getString(R.string.provider_model_list_count, models.size)
        } else {
            context.getString(
                R.string.provider_model_list_matches,
                filteredModels.size,
                models.size,
            )
        }
        if (models.isEmpty() || filteredModels.isEmpty()) {
            ProviderSection(title = modelListTitle) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (models.isEmpty()) {
                            context.getString(R.string.page_there_is_no_model_yet_please_pull_it_from_the_remote_ced865)
                        } else {
                            context.getString(R.string.page_no_matching_model_found_ae7e96)
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            if (uiStyle == AppearanceUiStyle.COUI) {
                CouiSectionTitle(text = modelListTitle)
            } else {
                SmallTitle(modelListTitle)
            }
            filteredModels.forEachIndexed { index, model ->
                EtaPreferenceGroupItem(
                    isFirst = index == 0,
                    isLast = index == filteredModels.lastIndex,
                ) {
                    ModelListItem(
                        model = model,
                        enabled = !isFetching && !isMutatingModel,
                        isSelected = model.id == selectedModelId,
                        selectionMode = false,
                        checked = false,
                        onToggleChecked = {},
                        // 长按与行尾垃圾桶都直接进删除确认，不必先开编辑框。
                        onEnterSelection = { modelPendingDelete = model },
                        onDelete = { modelPendingDelete = model },
                        onEdit = {
                            editorError = null
                            isCreatingModel = false
                            editingModel = model
                        },
                        onSetCurrent = {
                            if (isNew) {
                                message = "请先创建服务商，再切换当前模型"
                            } else scope.launch {
                                try {
                                    RuntimeConfigRepository.setSelectedModelId(model.id)
                                    RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: ProviderAuthException) {
                                    message = context.getString(
                                        R.string.provider_error,
                                        failure.message ?: context.getString(R.string.state_ui_model_switching_failed_please_try_again_later_4af439),
                                    )
                                } catch (_: Exception) {
                                    message = context.getString(
                                        R.string.provider_error,
                                        context.getString(R.string.state_ui_model_switching_failed_please_try_again_later_4af439),
                                    )
                                }
                            }
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    editingModel?.let { model ->
        ModelEditDialog(
            nativeGemini = provider is GeminiProviderSetting,
            model = model,
            isNew = isCreatingModel,
            isSaving = isMutatingModel,
            error = editorError,
            onDismiss = {
                if (!isMutatingModel) editingModel = null
            },
            onSubmit = { updated ->
                if (isMutatingModel) return@ModelEditDialog
                if (isNew) {
                    val next = if (isCreatingModel) models + updated.copy(
                        id = updated.id.ifBlank { ModelRepository.newId() },
                        source = io.github.mangi.eta.data.model.ModelSource.MANUAL,
                        sortOrder = models.size,
                    ) else models.map { if (it.id == updated.id) updated else it }
                    onDraftModelsChange(next)
                    editingModel = null
                    message = context.getString(R.string.provider_model_saved, updated.displayName)
                    return@ModelEditDialog
                }
                scope.launch {
                    isMutatingModel = true
                    editorError = null
                    try {
                        val saved = ModelRepository.saveModel(provider.id, updated)
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                        editingModel = null
                        message = context.getString(R.string.provider_model_saved, saved.displayName)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        editorError = throwable.message ?: context.getString(R.string.page_save_failed_40525a)
                    } finally {
                        isMutatingModel = false
                    }
                }
            },
            onDelete = if (isCreatingModel) null else {
                {
                    modelPendingDelete = model
                    editingModel = null
                }
            },
        )
    }

    modelPendingDelete?.let { model ->
        val deleteConfirmText = if (isMutatingModel) {
            context.getString(R.string.page_deleting_6f941d)
        } else {
            context.getString(R.string.page_delete_3755f5)
        }
        val onConfirmDeleteModel: () -> Unit = {
            scope.launch {
                isMutatingModel = true
                try {
                    if (isNew) {
                        onDraftModelsChange(models.filterNot { it.id == model.id })
                    } else {
                        ModelRepository.deleteModel(provider.id, model.id)
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    }
                    message = context.getString(R.string.provider_model_deleted, model.displayName)
                    modelPendingDelete = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: context.getString(R.string.provider_delete_failed),
                    )
                    modelPendingDelete = null
                } finally {
                    isMutatingModel = false
                }
            }
        }
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiConfirmDialog(
                    visible = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    message = stringResource(R.string.provider_model_delete_summary, model.displayName),
                    confirmText = deleteConfirmText,
                    confirmEnabled = !isMutatingModel,
                    cancelEnabled = !isMutatingModel,
                    destructive = true,
                    onConfirm = onConfirmDeleteModel,
                    onDismissRequest = { if (!isMutatingModel) modelPendingDelete = null },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                OverlayDialog(
                    show = true,
                    title = stringResource(R.string.ui_delete_model_cf24da),
                    summary = stringResource(R.string.provider_model_delete_summary, model.displayName),
                    onDismissRequest = { if (!isMutatingModel) modelPendingDelete = null },
                ) {
                    MiuixDialogActions(
                        confirmText = deleteConfirmText,
                        cancelEnabled = !isMutatingModel,
                        confirmEnabled = !isMutatingModel,
                        destructive = true,
                        onCancel = { modelPendingDelete = null },
                        onConfirm = onConfirmDeleteModel,
                    )
                }
            }
        }
    }

    RemoteModelImportSheet(
        pending = pendingImport,
        onDismissRequest = { pendingImport = null },
        onConfirm = { pending, adopted ->
            pendingImport = null
            scope.launch {
                isMutatingModel = true
                try {
                    if (isNew) {
                        val merged = ModelRepository.mergeDraftRemoteModels(
                            existing = models,
                            fetched = pending.catalog.models,
                            adoptedModelIds = adopted,
                            authMode = provider.authMode,
                        )
                        val addedCount = merged.size - models.size
                        onDraftModelsChange(merged)
                        message = if (addedCount > 0) {
                            "已暂存 $addedCount 个模型"
                        } else {
                            context.getString(R.string.provider_models_up_to_date)
                        }
                        return@launch
                    }
                    val sync = ModelRepository.syncRemoteCatalog(pending.catalog, adopted)
                    if (sync.applied) {
                        RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
                    }
                    message = when {
                        !sync.applied -> context.getString(R.string.page_the_remote_end_did_not_return_a_usable_conversation__781487)
                        sync.addedCount > 0 && sync.removedCount > 0 -> context.getString(
                            R.string.provider_models_added_and_removed,
                            sync.addedCount,
                            sync.removedCount,
                        )
                        sync.addedCount > 0 -> context.resources.getQuantityString(
                            R.plurals.provider_models_added,
                            sync.addedCount,
                            sync.addedCount,
                        )
                        sync.removedCount > 0 ->
                            context.getString(R.string.provider_models_removed, sync.removedCount)
                        else -> context.getString(R.string.provider_models_up_to_date)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    message = context.getString(
                        R.string.provider_error,
                        throwable.message ?: context.getString(R.string.provider_sync_failed),
                    )
                } finally {
                    isMutatingModel = false
                }
            }
        },
    )
}

/** 单价输入：只留数字和一个小数点。 */
private fun filterPriceInput(raw: String): String {
    val builder = StringBuilder()
    var dot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> builder.append(ch)
            (ch == '.' || ch == '。') && !dot -> {
                dot = true
                builder.append('.')
            }
        }
    }
    return builder.toString()
}

/** 把已存单价写成输入框内容；0 或空显示为空串，避免一堆 0.00。 */
private fun formatPriceInput(value: Double?): String {
    if (value == null || value <= 0.0) return ""
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString().trimEnd('0').trimEnd('.')
}

/** 单价展示：去掉末尾多余的 0，0.500 显示成 0.5，2.00 显示成 2。 */
private fun formatUnitPrice(value: Double, currency: String): String {
    val symbol = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
    val text = when {
        value <= 0.0 -> "0"
        value >= 100.0 -> String.format(java.util.Locale.US, "%.0f", value)
        value >= 1.0 -> String.format(java.util.Locale.US, "%.2f", value)
        else -> String.format(java.util.Locale.US, "%.3f", value)
    }.let { formatted ->
        if (formatted.contains('.')) formatted.trimEnd('0').trimEnd('.') else formatted
    }
    return symbol + text
}
