package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.model.catalog.AgentTaskChecklistToolCatalog
import io.github.mangi.eta.agent.model.catalog.TaskChecklistItem
import io.github.mangi.eta.agent.model.catalog.TaskChecklistState
import io.github.mangi.eta.agent.model.catalog.TaskItemStatus
import io.github.mangi.eta.ui.model.AgentChatMessageUi
import io.github.mangi.eta.ui.model.ToolActivityMessageUi
import io.github.mangi.eta.ui.model.ToolActivityStatusUi
import io.github.mangi.eta.ui.model.UserMessageUi
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ChecklistCornerRadius = 16.dp

/**
 * 取当前这一轮（最后一次用户消息之后）最新的任务清单状态。
 *
 * 回合结束正文落地后依然保留显示（已完成步骤不会闪没）；用户发出下一条消息时，
 * 最后一次用户消息的位置越过清单消息，底部进度条自动隐藏。
 */
internal fun activeTaskChecklistFromMessages(
    messages: List<AgentChatMessageUi>,
): Pair<String, TaskChecklistState>? {
    var lastUserIdx = -1
    for (i in messages.lastIndex downTo 0) {
        val m = messages[i]
        if (m is UserMessageUi && lastUserIdx < 0) lastUserIdx = i
        if (m is ToolActivityMessageUi && m.toolName == AgentTaskChecklistToolCatalog.NAME) {
            if (lastUserIdx >= 0 && i < lastUserIdx) return null
            val state = AgentTaskChecklistToolCatalog.decode(m.command) ?: return null
            if (state.items.isEmpty()) return null
            return m.id to state
        }
    }
    return null
}

/** 工作过程时间线里的「任务清单 · n/N」节点，展开后是逐步骤勾选列表。 */
@Composable
internal fun TaskChecklistCard(
    message: ToolActivityMessageUi,
    checklist: TaskChecklistState,
    modifier: Modifier = Modifier,
) {
    val running = message.status == ToolActivityStatusUi.Running
    var manualExpanded by rememberSaveable(message.id) { mutableStateOf<Boolean?>(null) }
    val expanded = manualExpanded ?: (message.status == ToolActivityStatusUi.Running)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "task_checklist_chevron",
    )
    val colors = MiuixTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { manualExpanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.task_checklist_progress_title, checklist.completed, checklist.total),
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = if (running) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = checklist.title
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "· $subtitle",
                    style = MiuixTheme.textStyles.footnote1,
                    color = colors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                contentDescription = null,
                modifier = Modifier.size(15.dp).rotate(chevronRotation),
                tint = colors.onSurfaceVariantActions,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(150)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, top = 4.dp, bottom = 6.dp),
            ) {
                TaskChecklistSteps(items = checklist.items)
            }
        }
    }
}

/** 输入框上方的悬浮进度条面板：运行中与回合结束后都展示，直到新用户消息或手动关闭。 */
@Composable
internal fun AgentTaskChecklistDockCard(
    sourceId: String,
    checklist: TaskChecklistState,
    isStreaming: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var dismissedSourceId by remember { mutableStateOf<String?>(null) }
    if (dismissedSourceId == sourceId) return

    val colors = MiuixTheme.colorScheme
    val progress by animateFloatAsState(
        targetValue = checklist.progress,
        animationSpec = tween(durationMillis = 240),
        label = "task_checklist_progress",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "task_checklist_dock_chevron",
    )
    val active = checklist.activeItem
    val summaryText = when {
        checklist.allCompleted -> stringResource(R.string.task_checklist_dock_done, checklist.completed, checklist.total)
        isStreaming || active != null -> stringResource(
            R.string.task_checklist_dock_doing,
            checklist.completed,
            checklist.total,
            active?.title.orEmpty(),
        )
        else -> stringResource(R.string.task_checklist_progress_title, checklist.completed, checklist.total)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .squircleSurface(color = colors.surfaceContainer, cornerRadius = ChecklistCornerRadius)
            .squircleBorder(
                width = 0.5.dp,
                color = colors.outline.copy(alpha = 0.55f),
                cornerRadius = ChecklistCornerRadius,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (checklist.allCompleted) colors.primary.copy(alpha = 0.55f) else colors.primary),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = summaryText,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = if (checklist.allCompleted) colors.onSurface else colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp).rotate(chevronRotation),
                    tint = colors.primary,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { dismissedSourceId = sourceId },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = colors.onSurfaceVariantActions,
                )
            }
        }

        // 细进度条：当前完成比例平滑过渡。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.primary.copy(alpha = 0.12f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary.copy(alpha = if (checklist.allCompleted) 0.55f else 1f)),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(150)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
                TaskChecklistSteps(items = checklist.items)
            }
        }
    }
}

@Composable
private fun TaskChecklistSteps(items: List<TaskChecklistItem>) {
    val colors = MiuixTheme.colorScheme
    items.forEachIndexed { index, item ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            TaskStepIndicator(status = item.status)
            Spacer(modifier = Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (item.status == TaskItemStatus.IN_PROGRESS) FontWeight.Medium else FontWeight.Normal,
                    color = when (item.status) {
                        TaskItemStatus.IN_PROGRESS -> colors.primary
                        TaskItemStatus.COMPLETED -> colors.onSurfaceVariantSummary
                        TaskItemStatus.PENDING -> colors.onSurface
                    },
                )
                if (item.detail.isNotBlank()) {
                    Text(
                        text = item.detail,
                        style = MiuixTheme.textStyles.footnote2,
                        color = colors.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskStepIndicator(status: TaskItemStatus) {
    val colors = MiuixTheme.colorScheme
    when (status) {
        TaskItemStatus.COMPLETED -> Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = colors.primary,
            )
        }
        TaskItemStatus.IN_PROGRESS -> Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }
        TaskItemStatus.PENDING -> Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(14.dp)
                .border(1.dp, colors.onSurface.copy(alpha = 0.25f), CircleShape),
        )
    }
}
