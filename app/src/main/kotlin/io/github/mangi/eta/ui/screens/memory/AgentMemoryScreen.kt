package io.github.mangi.eta.ui.screens.memory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import io.github.mangi.eta.R
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.MiuixDialogActions
import io.github.mangi.eta.ui.components.MiuixScaffold
import io.github.mangi.eta.ui.components.coui.CouiButton
import io.github.mangi.eta.ui.components.coui.CouiButtonRole
import io.github.mangi.eta.ui.components.coui.CouiConfirmDialog
import io.github.mangi.eta.ui.components.coui.CouiNoticeDialog
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffold
import io.github.mangi.eta.ui.components.coui.CouiSwitchPreference
import io.github.mangi.eta.ui.components.coui.CouiTopAppBarIconButton
import io.github.mangi.eta.ui.layout.horizontalCutoutPadding
import io.github.mangi.eta.ui.markdown.StaticMarkdown
import io.github.mangi.eta.ui.markdown.MarkdownTone
import io.github.mangi.eta.ui.model.AgentMemoryAction
import io.github.mangi.eta.ui.model.AgentMemoryUiState
import java.text.NumberFormat
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

private enum class MemoryViewMode { Preview, Edit }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgentMemoryScreen(
    state: AgentMemoryUiState,
    onAction: (AgentMemoryAction) -> Unit,
) {
    var showClearDialog by remember { mutableStateOf(false) }
    // 预览里长按章节标题时记下标题，确认后整段删掉。
    var deleteSectionTarget by remember { mutableStateOf<String?>(null) }
    var mode by rememberSaveable {
        mutableStateOf(
            if (!state.isLoading && state.savedContent.isBlank()) MemoryViewMode.Edit else MemoryViewMode.Preview,
        )
    }
    var initialModeResolved by rememberSaveable { mutableStateOf(!state.isLoading) }
    LaunchedEffect(state.isLoading) {
        if (!state.isLoading && !initialModeResolved) {
            initialModeResolved = true
            mode = if (state.savedContent.isBlank()) MemoryViewMode.Edit else MemoryViewMode.Preview
        }
    }
    val currentMode = mode
    val imeVisible = WindowInsets.isImeVisible
    val canClear = !state.isLoading && !state.isSaving && state.draft.isNotEmpty()

    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            CouiScaffold(
                title = stringResource(R.string.ui_memory_b55ff5),
                onBack = { onAction(AgentMemoryAction.NavigateBack) },
                compactTitle = true,
                actions = {
                    CouiTopAppBarIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.ui_clear_all_memory_a43bd3),
                        enabled = canClear,
                        onClick = { showClearDialog = true },
                    )
                },
            ) { contentPadding, _, nestedScrollConnection, sidePadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalCutoutPadding()
                        .padding(top = contentPadding.calculateTopPadding())
                        .padding(horizontal = sidePadding)
                        .then(if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier)
                        .imePadding()
                        .navigationBarsPadding(),
                ) {
                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        MemorySettingsGroup(state = state, onAction = onAction)
                    }
                    MemoryDocumentCard(
                        state = state,
                        mode = currentMode,
                        onModeChange = { mode = it },
                        onDraftChange = { onAction(AgentMemoryAction.DraftChanged(it)) },
                        onDeleteSection = { deleteSectionTarget = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = CouiPageDefaults.groupSpacing)
                            .padding(horizontal = CouiPageDefaults.horizontalMargin),
                    )
                    MemorySaveBar(
                        state = state,
                        onDiscard = { onAction(AgentMemoryAction.DraftChanged(state.savedContent)) },
                        onSave = { onAction(AgentMemoryAction.Save) },
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        AppearanceUiStyle.MIUIX -> {
            MiuixScaffold(
                title = stringResource(R.string.ui_memory_b55ff5),
                onBack = { onAction(AgentMemoryAction.NavigateBack) },
                actions = {
                    IconButton(
                        onClick = { showClearDialog = true },
                        enabled = canClear,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.ui_clear_all_memory_a43bd3),
                            tint = if (!state.isLoading && state.draft.isNotEmpty()) {
                                MiuixTheme.colorScheme.onSurface
                            } else {
                                MiuixTheme.colorScheme.disabledOnSurface
                            },
                        )
                    }
                },
            ) { paddingValues, scrollBehavior, sidePadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalCutoutPadding()
                        .padding(top = paddingValues.calculateTopPadding())
                        .padding(horizontal = sidePadding)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .imePadding()
                        .navigationBarsPadding(),
                ) {
                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        MemorySettingsGroup(state = state, onAction = onAction)
                    }
                    MemoryDocumentCard(
                        state = state,
                        mode = currentMode,
                        onModeChange = { mode = it },
                        onDraftChange = { onAction(AgentMemoryAction.DraftChanged(it)) },
                        onDeleteSection = { deleteSectionTarget = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    MemorySaveBar(
                        state = state,
                        onDiscard = { onAction(AgentMemoryAction.DraftChanged(state.savedContent)) },
                        onSave = { onAction(AgentMemoryAction.Save) },
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    if (showClearDialog) {
        val onConfirmClear: () -> Unit = {
            showClearDialog = false
            onAction(AgentMemoryAction.Clear)
        }
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiConfirmDialog(
                    visible = true,
                    title = stringResource(R.string.ui_clear_all_memory_a43bd3),
                    message = stringResource(R.string.ui_the_entire_contents_of_memory_md_will_be_deleted_and_83a8ac),
                    confirmText = stringResource(R.string.memory_clear),
                    confirmEnabled = !state.isSaving,
                    destructive = true,
                    onConfirm = onConfirmClear,
                    onDismissRequest = { showClearDialog = false },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                WindowDialog(
                    show = true,
                    title = stringResource(R.string.ui_clear_all_memory_a43bd3),
                    summary = stringResource(R.string.ui_the_entire_contents_of_memory_md_will_be_deleted_and_83a8ac),
                    onDismissRequest = { showClearDialog = false },
                ) {
                    MiuixDialogActions(
                        confirmText = stringResource(R.string.memory_clear),
                        destructive = true,
                        confirmEnabled = !state.isSaving,
                        onCancel = { showClearDialog = false },
                        onConfirm = onConfirmClear,
                    )
                }
            }
        }
    }

    deleteSectionTarget?.let { target ->
        val confirmDelete: () -> Unit = {
            deleteSectionTarget = null
            onAction(AgentMemoryAction.DeleteSection(target))
        }
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiConfirmDialog(
                    visible = true,
                    title = "删除这一段记忆",
                    message = "「$target」会从 MEMORY.md 里整段移除，其余内容保持不变。",
                    confirmText = "删除",
                    confirmEnabled = !state.isSaving,
                    destructive = true,
                    onConfirm = confirmDelete,
                    onDismissRequest = { deleteSectionTarget = null },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                WindowDialog(
                    show = true,
                    title = "删除这一段记忆",
                    summary = "「$target」会从 MEMORY.md 里整段移除，其余内容保持不变。",
                    onDismissRequest = { deleteSectionTarget = null },
                ) {
                    MiuixDialogActions(
                        confirmText = "删除",
                        destructive = true,
                        confirmEnabled = !state.isSaving,
                        onCancel = { deleteSectionTarget = null },
                        onConfirm = confirmDelete,
                    )
                }
            }
        }
    }

    state.notice?.let { notice ->
        when (LocalUiStyle.current) {
            AppearanceUiStyle.COUI -> {
                CouiNoticeDialog(
                    visible = true,
                    title = stringResource(R.string.ui_memory_b55ff5),
                    message = notice,
                    confirmText = stringResource(R.string.ui_knew_cb63c6),
                    onDismissRequest = { onAction(AgentMemoryAction.DismissNotice) },
                )
            }
            AppearanceUiStyle.MIUIX -> {
                WindowDialog(
                    show = true,
                    title = stringResource(R.string.ui_memory_b55ff5),
                    summary = notice,
                    onDismissRequest = { onAction(AgentMemoryAction.DismissNotice) },
                ) {
                    TextButton(
                        text = stringResource(R.string.ui_knew_cb63c6),
                        onClick = { onAction(AgentMemoryAction.DismissNotice) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemorySettingsGroup(
    state: AgentMemoryUiState,
    onAction: (AgentMemoryAction) -> Unit,
) {
    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            Group {
                CouiSwitchPreference(
                    title = stringResource(R.string.ui_enable_memory_4b69b7),
                    summary = stringResource(R.string.ui_after_closing_no_memory_will_be_injected_and_the_mod_db3d23),
                    checked = state.enabled,
                    enabled = !state.isLoading,
                    onCheckedChange = { onAction(AgentMemoryAction.ToggleEnabled(it)) },
                )
                Divider()
                CouiPreference(
                    title = stringResource(R.string.ui_core_memory_injection_budget_48b5d5),
                    summary = stringResource(R.string.memory_budget_summary, formatNumber(state.coreBudgetChars)),
                    showChevron = false,
                )
            }
        }
        AppearanceUiStyle.MIUIX -> {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ui_enable_memory_4b69b7),
                    summary = stringResource(R.string.ui_after_closing_no_memory_will_be_injected_and_the_mod_db3d23),
                    checked = state.enabled,
                    enabled = !state.isLoading,
                    onCheckedChange = { onAction(AgentMemoryAction.ToggleEnabled(it)) },
                )
                BasicComponent(
                    title = stringResource(R.string.ui_core_memory_injection_budget_48b5d5),
                    summary = stringResource(R.string.memory_budget_summary, formatNumber(state.coreBudgetChars)),
                )
            }
        }
    }
}

@Composable
private fun MemoryDocumentCard(
    state: AgentMemoryUiState,
    mode: MemoryViewMode,
    onModeChange: (MemoryViewMode) -> Unit,
    onDraftChange: (String) -> Unit,
    onDeleteSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val isCoui = LocalUiStyle.current == AppearanceUiStyle.COUI
    val overLimit = state.draftBytes > state.maxBytes
    val cardContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = if (isCoui) CouiPageDefaults.rowPadding else 10.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Notes,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.primary,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MEMORY.md",
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                Text(
                    text = "${formatBytes(state.draftBytes)} / ${formatBytes(state.maxBytes)}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (overLimit) colors.error else colors.onSurfaceVariantSummary,
                )
            }
            MemoryModeSwitch(mode = mode, enabled = !state.isLoading, onModeChange = onModeChange)
        }
        if (isCoui) {
            Divider()
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InfiniteProgressIndicator(size = 24.dp)
                }
                else -> Crossfade(targetState = mode, label = "memory_mode") { current ->
                    when (current) {
                        MemoryViewMode.Preview -> MemoryPreview(
                            content = state.draft,
                            onStartEditing = { onModeChange(MemoryViewMode.Edit) },
                            onLongPressSection = onDeleteSection,
                        )
                        MemoryViewMode.Edit -> MemoryEditor(
                            value = state.draft,
                            enabled = !state.isSaving,
                            onValueChange = onDraftChange,
                        )
                    }
                }
            }
        }
    }

    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            val pageColors = CouiPageDefaults.themeColors()
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(CouiPageDefaults.shape)
                    .background(pageColors.card),
            ) {
                cardContent()
            }
        }
        AppearanceUiStyle.MIUIX -> {
            Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                cardContent()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryPreview(
    content: String,
    onStartEditing: () -> Unit,
    onLongPressSection: (String) -> Unit,
) {
    if (content.isBlank()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onStartEditing)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.memory_empty_title),
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.ui_core_memory_user_name_long_term_preferences_aa6ff9),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }
    // 整文件铺开会很难找：按 # 分组、## 条目折成两级清单，点标题展开正文。
    val groups = remember(content) { splitMemoryGroups(content) }
    var expandedGroups by remember(content) { mutableStateOf(setOf<String>()) }
    var expandedSections by remember(content) { mutableStateOf(setOf<String>()) }
    val colors = MiuixTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        groups.forEachIndexed { groupIndex, group ->
            val title = group.title
            // 「核心记忆」是注入锚点，里面的条目直接平铺，不多包一层。
            // 只挂一个条目的分组也不套壳，标题用分组名，少一次点击。
            if (title.isPlainGroup()) {
                itemsIndexed(
                    group.sections,
                    key = { index, section -> "flat:$groupIndex:$index:${section.title}" },
                ) { index, section ->
                    val rowKey = "flat:$groupIndex:$index"
                    MemorySectionRow(
                        section = section,
                        open = rowKey in expandedSections,
                        indented = false,
                        onToggle = {
                            expandedSections = if (rowKey in expandedSections) {
                                expandedSections - rowKey
                            } else {
                                expandedSections + rowKey
                            }
                        },
                        onLongPress = { onLongPressSection(section.title) },
                    )
                }
            } else if (group.sections.size == 1) {
                val section = group.sections.single()
                val rowKey = "solo:$groupIndex"
                item(key = rowKey) {
                    MemorySectionRow(
                        section = section,
                        open = rowKey in expandedSections,
                        indented = false,
                        titleOverride = title,
                        onToggle = {
                            expandedSections = if (rowKey in expandedSections) {
                                expandedSections - rowKey
                            } else {
                                expandedSections + rowKey
                            }
                        },
                        onLongPress = { onLongPressSection(section.title) },
                    )
                }
            } else {
                // 走到这里说明 title 既非空也不是锚点分组。
                val groupTitle = title ?: return@forEachIndexed
                val groupKey = "group:$groupIndex"
                val open = groupKey in expandedGroups
                item(key = groupKey) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    expandedGroups = if (open) {
                                        expandedGroups - groupKey
                                    } else {
                                        expandedGroups + groupKey
                                    }
                                },
                                onLongClick = {},
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = groupTitle,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${group.sections.size} 项 · ${group.chars} 字",
                            style = MiuixTheme.textStyles.footnote2,
                            color = colors.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (open) "▾" else "▸",
                            style = MiuixTheme.textStyles.footnote1,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                }
                if (open) {
                    itemsIndexed(
                        group.sections,
                        key = { index, section -> "$groupKey/$index:${section.title}" },
                    ) { index, section ->
                        val sectionKey = "$groupKey/$index"
                        MemorySectionRow(
                            section = section,
                            open = sectionKey in expandedSections,
                            indented = true,
                            onToggle = {
                                expandedSections = if (sectionKey in expandedSections) {
                                    expandedSections - sectionKey
                                } else {
                                    expandedSections + sectionKey
                                }
                            },
                            onLongPress = { onLongPressSection(section.title) },
                        )
                    }
                }
            }
        }
    }
}

/** 一行可折叠的记忆条目；分组内的条目缩进显示。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemorySectionRow(
    section: MemorySection,
    open: Boolean,
    indented: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    titleOverride: String? = null,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onLongPress)
            .padding(start = if (indented) 14.dp else 0.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = titleOverride ?: section.title,
            style = MiuixTheme.textStyles.body2,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${section.chars} 字",
            style = MiuixTheme.textStyles.footnote2,
            color = colors.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (open) "▾" else "▸",
            style = MiuixTheme.textStyles.footnote1,
            color = colors.onSurfaceVariantSummary,
        )
    }
    AnimatedVisibility(visible = open) {
        Box(modifier = Modifier.padding(start = if (indented) 14.dp else 0.dp, bottom = 10.dp)) {
            StaticMarkdown(content = section.body, tone = MarkdownTone.Answer)
        }
    }
}

/** 记忆文件里的一个 ## 条目。 */
private data class MemorySection(val title: String, val body: String, val chars: Int)

/** 一个 # 分组，title 为 null 表示这些条目在首个一级标题之前，不套分组。 */
private data class MemoryGroup(
    val title: String?,
    val sections: List<MemorySection>,
) {
    val chars: Int get() = sections.sumOf { it.chars }
}

/** 记忆首页那个分组的名字，作为注入锚点，渲染时平铺。 */
private const val CORE_GROUP_TITLE = "核心记忆"

/** 追加内容的落点，还没归类的条目，同样平铺显示条目名。 */
private const val UNGROUPED_TITLE = "未分组"

/** 这两个分组只是锚点，不当作可折叠的分组标题。 */
private fun String?.isPlainGroup(): Boolean =
    this == null || this == CORE_GROUP_TITLE || this == UNGROUPED_TITLE

/**
 * 一级标题分组、二级标题成条目。
 *
 * 老格式（只有 ##、没有 #）会全部落进 title=null 的那组，按原样平铺，不会丢内容；
 * 模型把条目写在第一个 # 之前的也归到这一组，同样不会被吞掉。
 */
private fun splitMemoryGroups(content: String): List<MemoryGroup> {
    val groups = mutableListOf<MemoryGroup>()
    var groupTitle: String? = null
    val sections = mutableListOf<MemorySection>()
    var title: String? = null
    val buffer = StringBuilder()
    // 直接写在分组标题下、没归到任何 ## 的散段落，兜成一个「概述」条目，避免肉眼可见的内容被吞掉。
    val loose = StringBuilder()

    fun flushSection() {
        val current = title ?: return
        val body = buffer.toString().trim()
        sections += MemorySection(current, body, body.length)
        buffer.clear()
        title = null
    }

    fun flushLoose() {
        val body = loose.toString().trim()
        loose.clear()
        if (body.isNotEmpty()) {
            sections += MemorySection("概述", body, body.length)
        }
    }

    fun flushGroup() {
        flushSection()
        flushLoose()
        if (sections.isNotEmpty()) {
            groups += MemoryGroup(groupTitle, sections.toList())
            sections.clear()
        }
        groupTitle = null
    }

    content.lineSequence().forEach { line ->
        when {
            line.startsWith("## ") -> {
                flushSection()
                title = line.removePrefix("## ").trim()
            }
            // 一级标题只在它自己独占时才当分组；「## 」已在上一分支先行匹配。
            line.startsWith("# ") -> {
                flushGroup()
                groupTitle = line.removePrefix("# ").trim()
            }
            title != null -> buffer.appendLine(line)
            else -> loose.appendLine(line)
        }
    }
    flushGroup()
    return groups
}

@Composable
private fun MemoryEditor(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = null, indication = null) { focusRequester.requestFocus() }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = stringResource(R.string.ui_core_memory_user_name_long_term_preferences_aa6ff9),
                style = MemoryTextStyle(),
                color = colors.onSurfaceVariantSummary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            textStyle = MemoryTextStyle().copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
    }
}

@Composable
private fun MemoryTextStyle() = MiuixTheme.textStyles.body2.copy(lineHeight = 22.sp)

@Composable
private fun MemoryModeSwitch(
    mode: MemoryViewMode,
    enabled: Boolean,
    onModeChange: (MemoryViewMode) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .squircleSurface(color = colors.surfaceContainerHigh, cornerRadius = 12.dp)
            .padding(3.dp),
    ) {
        MemoryViewMode.entries.forEach { option ->
            val selected = option == mode
            val background by animateColorAsState(
                if (selected) colors.surface else colors.surfaceContainerHigh,
                label = "memory_mode_tab",
            )
            Box(
                modifier = Modifier
                    .squircleSurface(color = background, cornerRadius = 9.dp)
                    .clickable(enabled = enabled && !selected) { onModeChange(option) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (option == MemoryViewMode.Preview) R.string.memory_mode_preview else R.string.memory_mode_edit,
                    ),
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun MemorySaveBar(
    state: AgentMemoryUiState,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
) {
    val overLimit = state.draftBytes > state.maxBytes
    val uiStyle = LocalUiStyle.current
    AnimatedVisibility(
        visible = !state.isLoading && (state.hasUnsavedChanges || state.isSaving),
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (uiStyle == AppearanceUiStyle.COUI) CouiPageDefaults.horizontalMargin else 12.dp)
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(
                            if (overLimit) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (overLimit) R.string.memory_over_limit else R.string.memory_unsaved_changes),
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (overLimit) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                )
            }
            val discardText = stringResource(R.string.memory_discard)
            val saveText = stringResource(if (state.isSaving) R.string.memory_saving else R.string.memory_save)
            if (uiStyle == AppearanceUiStyle.COUI) {
                CouiButton(
                    text = discardText,
                    enabled = !state.isSaving,
                    onClick = onDiscard,
                    minHeight = 36.dp,
                )
                CouiButton(
                    text = saveText,
                    enabled = state.canSave,
                    onClick = onSave,
                    role = CouiButtonRole.Primary,
                    minHeight = 36.dp,
                )
            } else {
                TextButton(
                    text = discardText,
                    enabled = !state.isSaving,
                    onClick = onDiscard,
                    minHeight = 36.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                )
                TextButton(
                    text = saveText,
                    enabled = state.canSave,
                    onClick = onSave,
                    minHeight = 36.dp,
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

private fun formatBytes(bytes: Int): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> "%.1f KiB".format(bytes / 1_024.0)
    bytes % (1_024 * 1_024) == 0 -> "${bytes / (1_024 * 1_024)} MiB"
    else -> "%.2f MiB".format(bytes / (1_024.0 * 1_024.0))
}

private fun formatNumber(value: Int): String = NumberFormat.getIntegerInstance().format(value)
