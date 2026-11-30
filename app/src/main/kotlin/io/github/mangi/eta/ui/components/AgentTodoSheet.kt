package io.github.mangi.eta.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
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
import io.github.mangi.eta.data.db.ConversationTodoEntity
import io.github.mangi.eta.data.db.EtaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
 * 会话待办面板：全局一份清单，每条记着来自哪个会话。
 *
 * 点圆点切换完成状态（完成移入折叠区，记录保留），长按删除由二次确认弹窗守住。
 */
@Composable
internal fun AgentTodoSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
) {
    if (!visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var todos by remember { mutableStateOf<List<ConversationTodoEntity>>(emptyList()) }
    var showDone by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ConversationTodoEntity?>(null) }

    suspend fun reload() {
        todos = withContext(Dispatchers.IO) {
            EtaDatabase.get(context).conversationDao().todos()
        }
    }

    LaunchedEffect(visible) { if (visible) reload() }

    val open = todos.filter { it.status != "done" }
    val done = todos.filter { it.status == "done" }

    OverlayBottomSheet(
        show = true,
        title = "会话待办",
        onDismissRequest = onDismissRequest,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            if (open.isEmpty() && done.isEmpty()) {
                item {
                    Text(
                        text = "还没有待办。跟我说「加入待办」，就会记在这里。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                    )
                }
            }
            items(open, key = { it.id }) { todo ->
                TodoRow(
                    todo = todo,
                    checked = false,
                    onToggle = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                EtaDatabase.get(context).conversationDao()
                                    .completeTodo(todo.id, System.currentTimeMillis())
                            }
                            reload()
                        }
                    },
                    onLongPress = { deleteTarget = todo },
                )
            }
            if (done.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDone = !showDone }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (showDone) "已完成 ${done.size}（点此收起）" else "已完成 ${done.size}（点此展开）",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                if (showDone) {
                    items(done, key = { it.id }) { todo ->
                        TodoRow(
                            todo = todo,
                            checked = true,
                            onToggle = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        EtaDatabase.get(context).conversationDao().reopenTodo(todo.id)
                                    }
                                    reload()
                                }
                            },
                            onLongPress = { deleteTarget = todo },
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { todo ->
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
                            .clickable {
                                val id = todo.id
                                deleteTarget = null
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        EtaDatabase.get(context).conversationDao().deleteTodo(id)
                                    }
                                    reload()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodoRow(
    todo: ConversationTodoEntity,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (checked) "标记未完成" else "标记完成",
            tint = if (checked) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = todo.conversationName.ifBlank { "未知会话" },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = todo.title,
                style = MiuixTheme.textStyles.body2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (todo.detail.isNotBlank()) {
                Text(
                    text = todo.detail,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
