package io.github.mangi.eta.ui.components.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.model.catalog.AgentTaskChecklistToolCatalog
import io.github.mangi.eta.agent.model.catalog.TaskChecklistItem
import io.github.mangi.eta.agent.model.catalog.TaskChecklistState
import io.github.mangi.eta.agent.model.catalog.TaskItemStatus
import io.github.mangi.eta.ui.components.StatusSuccess
import io.github.mangi.eta.ui.model.AgentChatMessageUi
import io.github.mangi.eta.ui.model.ToolActivityMessageUi
import io.github.mangi.eta.ui.model.ToolActivityStatusUi
import io.github.mangi.eta.ui.model.UserMessageUi
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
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
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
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
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                contentDescription = null,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
                tint = colors.onSurfaceVariantActions,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(220)) + shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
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

/** 输入框上方的悬浮任务进度胶囊：左侧清单图标、单行文字、内联小进度条与折叠箭头；长按关闭。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgentTaskChecklistDockCard(
    checklist: TaskChecklistState,
    isStreaming: Boolean,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MiuixTheme.colorScheme
    val progress by animateFloatAsState(
        targetValue = checklist.progress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "task_checklist_progress",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "task_checklist_dock_chevron",
    )
    val progressFill by animateColorAsState(
        targetValue = if (checklist.allCompleted) StatusSuccess else colors.primary,
        animationSpec = tween(260),
        label = "task_checklist_progress_color",
    )
    val glyphColor by animateColorAsState(
        targetValue = if (checklist.allCompleted) StatusSuccess else colors.primary,
        animationSpec = tween(260),
        label = "task_checklist_glyph_color",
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
                .height(40.dp)
                .clip(RoundedCornerShape(ChecklistCornerRadius))
                .combinedClickable(
                    onClick = { expanded = !expanded },
                    onLongClick = onDismiss,
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaskChecklistGlyphIcon(color = glyphColor)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = summaryText,
                style = MiuixTheme.textStyles.footnote1.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                ),
                fontWeight = FontWeight.Normal,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(colors.onSurface.copy(alpha = 0.12f)),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(progressFill),
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                contentDescription = null,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
                tint = colors.onSurfaceVariantSummary,
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(220)) + shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 190.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            ) {
                TaskChecklistSteps(items = checklist.items)
            }
        }
    }
}

/** 左侧蓝色双勾清单图标（与设计图一致，自绘保证与主题色同步）。 */
@Composable
private fun TaskChecklistGlyphIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val stroke = 1.7.dp.toPx()
        val w = size.width
        val h = size.height
        fun drawRow(cy: Float) {
            val checkStart = Offset(w * 0.06f, cy)
            val checkMid = Offset(w * 0.20f, cy + h * 0.13f)
            val checkEnd = Offset(w * 0.42f, cy - h * 0.16f)
            drawLine(color, checkStart, checkMid, strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, checkMid, checkEnd, strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(
                color,
                Offset(w * 0.56f, cy),
                Offset(w * 0.94f, cy),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        drawRow(h * 0.30f)
        drawRow(h * 0.72f)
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
            val titleColor by animateColorAsState(
                targetValue = when (item.status) {
                    TaskItemStatus.IN_PROGRESS -> colors.primary
                    TaskItemStatus.COMPLETED -> colors.onSurfaceVariantSummary
                    TaskItemStatus.PENDING -> colors.onSurface
                },
                animationSpec = tween(200),
                label = "task_step_title_color",
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (item.status == TaskItemStatus.IN_PROGRESS) FontWeight.Medium else FontWeight.Normal,
                    color = titleColor,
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
    val completed = status == TaskItemStatus.COMPLETED
    val inProgress = status == TaskItemStatus.IN_PROGRESS
    val background by animateColorAsState(
        targetValue = when {
            completed -> StatusSuccess.copy(alpha = 0.16f)
            inProgress -> colors.primary.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        animationSpec = tween(200),
        label = "task_step_indicator_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (status == TaskItemStatus.PENDING) {
            colors.onSurface.copy(alpha = 0.25f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "task_step_indicator_border",
    )
    val okAlpha by animateFloatAsState(
        targetValue = if (completed) 1f else 0f,
        animationSpec = tween(180),
        label = "task_step_indicator_ok",
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (inProgress) 1f else 0f,
        animationSpec = tween(180),
        label = "task_step_indicator_dot",
    )
    Box(
        modifier = Modifier
            .padding(top = 1.dp)
            .size(15.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (okAlpha > 0f) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                contentDescription = null,
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer { alpha = okAlpha },
                tint = StatusSuccess,
            )
        }
        if (dotAlpha > 0f) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }
    }
}
