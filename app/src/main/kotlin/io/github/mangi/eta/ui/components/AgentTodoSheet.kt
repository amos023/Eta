package io.github.mangi.eta.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import io.github.mangi.eta.data.db.ConversationTodoEntity
import io.github.mangi.eta.data.db.EtaDatabase
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.coui.CouiConfirmDialog
import io.github.mangi.eta.ui.components.coui.CouiIcon
import io.github.mangi.eta.ui.components.coui.CouiNoticeDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 输入框 @ 候选项：只带标题，插入的也是标题。 */
internal data class TodoMentionItem(val id: String, val title: String)

/** 顶栏菜单与聊天页之间的打开请求通道。 */
internal object AgentTodoNavigation {

    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val openRequests = requests.asSharedFlow()

    fun requestOpen() {
        requests.tryEmit(Unit)
    }
}

/**
 * 待办清单面板：只显示当前会话的待办，一个会话一份。
 *
 * 点圆点切换完成状态（完成移入折叠区，记录保留），长按删除由二次确认弹窗守住。
 * 清单走 Room 的 Flow，Agent 在别的回合写入待办时这里会自己刷新。
 */
@Composable
internal fun AgentTodoSheet(
    visible: Boolean,
    conversationId: String?,
    onOpenMessage: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    if (!visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { EtaDatabase.get(context).conversationDao() }
    // null 表示「还没读到库」：首帧不能当成空清单，否则面板会先闪一下
    // 「还没有待办」再跳成列表。
    val todosFlow = remember(dao, conversationId) {
        val id = conversationId
        if (id.isNullOrBlank()) flowOf<List<ConversationTodoEntity>>(emptyList())
        else dao.todosForConversationFlow(id)
    }
    val todos by todosFlow.collectAsState(initial = null)
    val projectFlow = remember(dao, conversationId) {
        val id = conversationId
        if (id.isNullOrBlank()) flowOf<List<ConversationTodoEntity>>(emptyList())
        else dao.projectTodosFlow(id)
    }
    val projectTodos by projectFlow.collectAsState(initial = emptyList())
    var showDone by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ConversationTodoEntity?>(null) }

    val loaded = todos
    val open = loaded.orEmpty().filter { it.status != "done" }
    val done = loaded.orEmpty().filter { it.status == "done" }

    fun toggle(todo: ConversationTodoEntity, completed: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) {
                if (completed) dao.completeTodo(todo.id, System.currentTimeMillis())
                else dao.reopenTodo(todo.id)
            }
        }
    }

    if (LocalUiStyle.current == AppearanceUiStyle.COUI) {
        CouiNoticeDialog(
            visible = true,
            title = "待办清单",
            message = null,
            confirmText = "关闭",
            onDismissRequest = onDismissRequest,
        ) {
            CouiTodoBody(
                loaded = loaded,
                open = open,
                done = done,
                showDone = showDone,
                onToggleShowDone = { showDone = !showDone },
                onToggle = ::toggle,
                onLongPress = { deleteTarget = it },
                onOpen = { todo -> todo.sourceMessageId.takeIf { it.isNotBlank() }?.let(onOpenMessage) },
                projectTodos = projectTodos,
            )
        }
    } else {
        OverlayBottomSheet(
            show = true,
            title = "待办清单",
            onDismissRequest = onDismissRequest,
            insideMargin = DpSize(0.dp, 0.dp),
        ) {
            MiuixTodoBody(
                loaded = loaded,
                open = open,
                done = done,
                showDone = showDone,
                onToggleShowDone = { showDone = !showDone },
                onToggle = ::toggle,
                onLongPress = { deleteTarget = it },
                onOpen = { todo -> todo.sourceMessageId.takeIf { it.isNotBlank() }?.let(onOpenMessage) },
                projectTodos = projectTodos,
            )
        }
    }

    deleteTarget?.let { todo ->
        val remove = {
            val id = todo.id
            deleteTarget = null
            scope.launch { withContext(Dispatchers.IO) { dao.deleteTodo(id) } }
            Unit
        }
        if (LocalUiStyle.current == AppearanceUiStyle.COUI) {
            CouiConfirmDialog(
                visible = true,
                title = "删除待办",
                message = "「${todo.title}」会从清单里彻底移除。",
                confirmText = "删除",
                destructive = true,
                onConfirm = remove,
                onDismissRequest = { deleteTarget = null },
            )
        } else {
            Dialog(onDismissRequest = { deleteTarget = null }) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(text = "删除待办", style = MiuixTheme.textStyles.body1)
                    Text(
                        text = "「${todo.title}」会从清单里彻底移除。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = "取消",
                            style = MiuixTheme.textStyles.body2,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { deleteTarget = null }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                        Text(
                            text = "删除",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { remove() }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/* ── COUI 版内容 ─────────────────────────────────────────────────────── */

@Composable
private fun CouiTodoBody(
    loaded: List<ConversationTodoEntity>?,
    open: List<ConversationTodoEntity>,
    done: List<ConversationTodoEntity>,
    showDone: Boolean,
    onToggleShowDone: () -> Unit,
    onToggle: (ConversationTodoEntity, Boolean) -> Unit,
    onLongPress: (ConversationTodoEntity) -> Unit,
    onOpen: (ConversationTodoEntity) -> Unit,
    projectTodos: List<ConversationTodoEntity>,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors(dark)
    if (loaded == null) {
        Spacer(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp))
        return
    }
    if (open.isEmpty() && done.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiIcon(
                imageVector = Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = colors.summary,
            )
            CouiText(text = "还没有待办", kind = CouiTextKind.ItemTitle, color = colors.title)
            CouiText(
                text = "跟我说「加入待办」「别忘了」，这个会话的待办会记在这里",
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = if (open.isEmpty()) "全部完成" else "${open.size} 项未完成",
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            modifier = Modifier.weight(1f),
        )
        if (done.isNotEmpty()) {
            CouiText(
                text = if (showDone) "收起已完成" else "已完成 ${done.size}",
                kind = CouiTextKind.ItemSummary,
                color = colors.title,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleShowDone)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
        if (projectTodos.isNotEmpty()) {
            item(key = "project_header") {
                CouiText(
                    text = "本项目",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(projectTodos, key = { "project-${it.id}" }) { todo ->
                CouiTodoRow(
                    todo = todo,
                    checked = false,
                    onToggle = { onToggle(todo, true) },
                    onLongPress = { onLongPress(todo) },
                    onClick = { onOpen(todo) },
                    subtitle = todo.conversationName,
                )
            }
            item(key = "project_gap") {
                CouiText(
                    text = "本会话",
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
            }
        }
        items(open, key = { it.id }) { todo ->
            CouiTodoRow(
                todo = todo,
                checked = false,
                onToggle = { onToggle(todo, true) },
                onLongPress = { onLongPress(todo) },
                onClick = { onOpen(todo) },
            )
        }
        if (showDone) {
            items(done, key = { it.id }) { todo ->
                CouiTodoRow(
                    todo = todo,
                    checked = true,
                    onToggle = { onToggle(todo, false) },
                    onLongPress = { onLongPress(todo) },
                    onClick = { onOpen(todo) },
                )
            }
        }
    }
    CouiText(
        text = "输入框里打 @ 可以把待办插进当前消息",
        kind = CouiTextKind.ItemSummary,
        color = colors.summary,
        modifier = Modifier.padding(top = 8.dp, start = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CouiTodoRow(
    todo: ConversationTodoEntity,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    val colors = CouiPageDefaults.themeColors(CouiTheme.isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            CouiText(
                text = todo.title,
                kind = CouiTextKind.ItemTitle,
                color = if (checked) colors.summary else colors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                CouiText(
                    text = subtitle,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CouiIcon(
            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (checked) "标记未完成" else "标记完成",
            tint = if (checked) colors.title else colors.summary,
            modifier = Modifier
                .padding(start = 12.dp)
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle),
        )
    }
}

/* ── MIUIX 版内容 ────────────────────────────────────────────────────── */

@Composable
private fun MiuixTodoBody(
    loaded: List<ConversationTodoEntity>?,
    open: List<ConversationTodoEntity>,
    done: List<ConversationTodoEntity>,
    showDone: Boolean,
    onToggleShowDone: () -> Unit,
    onToggle: (ConversationTodoEntity, Boolean) -> Unit,
    onLongPress: (ConversationTodoEntity) -> Unit,
    onOpen: (ConversationTodoEntity) -> Unit,
    projectTodos: List<ConversationTodoEntity>,
) {
    if (loaded == null) {
        Spacer(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp))
        return
    }
    if (open.isEmpty() && done.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(40.dp),
            )
            Text(text = "还没有待办", style = MiuixTheme.textStyles.body1)
            Text(
                text = "跟我说「加入待办」「别忘了」，这个会话的待办会记在这里",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (open.isEmpty()) "全部完成" else "${open.size} 项未完成",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        if (done.isNotEmpty()) {
            Text(
                text = if (showDone) "收起已完成" else "已完成 ${done.size}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleShowDone)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
        if (projectTodos.isNotEmpty()) {
            item(key = "project_header") {
                Text(
                    text = "本项目",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(projectTodos, key = { "project-${it.id}" }) { todo ->
                MiuixTodoRow(
                    todo = todo,
                    checked = false,
                    onToggle = { onToggle(todo, true) },
                    onLongPress = { onLongPress(todo) },
                    onClick = { onOpen(todo) },
                    subtitle = todo.conversationName,
                )
            }
            item(key = "project_gap") {
                Text(
                    text = "本会话",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
            }
        }
        items(open, key = { it.id }) { todo ->
            MiuixTodoRow(
                todo = todo,
                checked = false,
                onToggle = { onToggle(todo, true) },
                onLongPress = { onLongPress(todo) },
                onClick = { onOpen(todo) },
            )
        }
        if (showDone) {
            items(done, key = { it.id }) { todo ->
                MiuixTodoRow(
                    todo = todo,
                    checked = true,
                    onToggle = { onToggle(todo, false) },
                    onLongPress = { onLongPress(todo) },
                    onClick = { onOpen(todo) },
                )
            }
        }
    }
    Text(
        text = "输入框里打 @ 可以把待办插进当前消息",
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(top = 8.dp, start = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiuixTodoRow(
    todo: ConversationTodoEntity,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = todo.title,
                style = MiuixTheme.textStyles.body2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (checked) "标记未完成" else "标记完成",
            tint = if (checked) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier
                .padding(start = 12.dp)
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle),
        )
    }
}
