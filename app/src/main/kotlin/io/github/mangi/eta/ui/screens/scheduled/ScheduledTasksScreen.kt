package io.github.mangi.eta.ui.screens.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.scheduler.ScheduledTaskRunner
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskDeliveryMode
import io.github.mangi.eta.data.model.ScheduledTaskRun
import io.github.mangi.eta.data.model.ScheduledTaskRunStatus
import io.github.mangi.eta.data.model.ScheduledTaskSchedule
import io.github.mangi.eta.data.model.ScheduledTaskSessionMode
import io.github.mangi.eta.data.model.ScheduledTaskTriggerKind
import io.github.mangi.eta.data.repository.ScheduledTaskRepository
import io.github.mangi.eta.ui.components.coui.CouiButton
import io.github.mangi.eta.ui.components.coui.CouiButtonRole
import io.github.mangi.eta.ui.components.coui.CouiDropdownPreference
import io.github.mangi.eta.ui.components.coui.CouiPageBottomSpacer
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffoldPage
import io.github.mangi.eta.ui.components.coui.CouiTextField
import io.github.mangi.eta.ui.components.coui.CouiTopAppBarIconButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class ScheduledPane { List, Detail, Editor }

/** 定时任务：列表 → 详情 → 编辑器，三屏在同一路由内切换。 */
@Composable
internal fun ScheduledTasksScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by ScheduledTaskRepository.observeTasks(context).collectAsState(initial = emptyList())
    var pane by remember { mutableStateOf(ScheduledPane.List) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ScheduledTask?>(null) }
    val selected = tasks.firstOrNull { it.id == selectedId }

    when (pane) {
        ScheduledPane.List -> CouiScaffoldPage(
            title = stringResource(R.string.route_scheduled_tasks),
            onBack = onBack,
            actions = {
                CouiTopAppBarIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "新建任务",
                    onClick = {
                        editing = null
                        pane = ScheduledPane.Editor
                    },
                )
            },
        ) {
            val attention = tasks.filter {
                !it.autoDisabledReason.isNullOrBlank() || it.consecutiveFailures > 0
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (attention.isNotEmpty()) {
                    CouiPreference(
                        title = "有 ${attention.size} 个任务需要处理",
                        summary = "连续失败或被自动停用，点进详情看最近一次结果",
                    )
                }
                if (tasks.isEmpty()) {
                    CouiPreference(
                        title = "还没有定时任务",
                        summary = "点右上角 + 新建；也可以直接在对话里说「每天早八点汇总通知」",
                    )
                } else {
                    tasks.forEach { task ->
                        CouiPreference(
                            title = task.name.ifBlank { task.prompt.take(24) },
                            summary = buildString {
                                append(scheduleLabel(task.schedule))
                                task.nextRunAt?.let { append(" · 下次 ").append(formatTime(it)) }
                                append(" · ").append(statusLabel(task))
                                if (task.lastSummary.isNotBlank()) append("\n").append(task.lastSummary)
                            },
                            onClick = {
                                selectedId = task.id
                                pane = ScheduledPane.Detail
                            },
                        )
                    }
                }
            }
            CouiPageBottomSpacer()
        }

        ScheduledPane.Detail -> {
            if (selected == null) {
                pane = ScheduledPane.List
                return
            }
            val runs by ScheduledTaskRepository.observeRuns(selected.id, 20, context)
                .collectAsState(initial = emptyList())
            CouiScaffoldPage(
                title = selected.name.ifBlank { "定时任务" },
                onBack = {
                    pane = ScheduledPane.List
                    selectedId = null
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CouiPreference(title = "触发", value = scheduleLabel(selected.schedule))
                    CouiPreference(title = "状态", value = statusLabel(selected))
                    CouiPreference(title = "下次运行", value = selected.nextRunAt?.let(::formatTime) ?: "—")
                    CouiPreference(title = "上次运行", value = selected.lastRunAt?.let(::formatTime) ?: "—")
                    CouiPreference(
                        title = "投递方式",
                        value = when (selected.deliveryMode) {
                            ScheduledTaskDeliveryMode.ALWAYS -> "每次通知"
                            ScheduledTaskDeliveryMode.ON_CHANGE -> "仅变动提醒"
                            else -> "静默归档"
                        },
                    )
                    CouiPreference(
                        title = "会话归档",
                        value = if (selected.sessionMode == ScheduledTaskSessionMode.DEDICATED) "固定专属频道" else "每次独立归档",
                    )
                    CouiPreference(title = "指令", summary = selected.prompt)
                    if (!selected.autoDisabledReason.isNullOrBlank()) {
                        CouiPreference(title = "已自动停用", summary = selected.autoDisabledReason)
                    }
                    CouiButton(
                        text = if (selected.enabled) "停用任务" else "启用任务",
                        onClick = {
                            scope.launch {
                                ScheduledTaskRepository.setEnabled(selected.id, !selected.enabled, context = context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CouiButton(
                        text = "立即运行一次",
                        onClick = {
                            scope.launch { runCatching { ScheduledTaskRunner.triggerManualRun(context, selected.id) } }
                        },
                        role = CouiButtonRole.Primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CouiButton(
                        text = "编辑",
                        onClick = {
                            editing = selected
                            pane = ScheduledPane.Editor
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CouiPreference(title = "运行记录", summary = if (runs.isEmpty()) "还没有运行过" else null)
                    runs.forEach { run -> RunRow(run) }
                }
                CouiPageBottomSpacer()
            }
        }

        ScheduledPane.Editor -> ScheduledTaskEditor(
            task = editing,
            onDismiss = {
                pane = if (selectedId != null) ScheduledPane.Detail else ScheduledPane.List
                editing = null
            },
        )
    }
}

@Composable
private fun RunRow(run: ScheduledTaskRun) {
    CouiPreference(
        title = formatTime(run.startedAt),
        summary = buildString {
            append(
                when (run.status) {
                    ScheduledTaskRunStatus.RUNNING -> "运行中"
                    ScheduledTaskRunStatus.DELIVERED -> "成功"
                    ScheduledTaskRunStatus.NO_CHANGE -> "无变化"
                    ScheduledTaskRunStatus.SKIPPED -> "跳过"
                    ScheduledTaskRunStatus.FAILED -> "失败"
                    ScheduledTaskRunStatus.TIMEOUT -> "超时"
                    ScheduledTaskRunStatus.CANCELLED -> "已取消"
                },
            )
            run.durationMs?.let { append(" · ").append(it / 1000).append(" 秒") }
            if (run.summary.isNotBlank()) append("\n").append(run.summary.take(120))
        },
    )
}

@Composable
private fun ScheduledTaskEditor(task: ScheduledTask?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = task ?: ScheduledTask(id = "", name = "", prompt = "")
    var name by remember { mutableStateOf(base.name) }
    var prompt by remember { mutableStateOf(base.prompt) }
    var kindIndex by remember { mutableStateOf(TRIGGER_KINDS.indexOf(base.schedule.kind).coerceAtLeast(0)) }
    var hourText by remember { mutableStateOf(base.schedule.hour.toString()) }
    var minuteText by remember { mutableStateOf(base.schedule.minute.toString()) }
    var intervalText by remember { mutableStateOf(base.schedule.intervalMinutes.toString()) }
    var enabled by remember { mutableStateOf(base.enabled) }
    var saving by remember { mutableStateOf(false) }

    fun save() {
        if (saving || prompt.isBlank()) return
        saving = true
        val kind = TRIGGER_KINDS[kindIndex]
        val schedule = base.schedule.copy(
            kind = kind,
            hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 9,
            minute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0,
            intervalMinutes = (intervalText.toIntOrNull() ?: 60).coerceAtLeast(5),
        )
        scope.launch {
            runCatching {
                ScheduledTaskRepository.saveTask(
                    base.copy(name = name.trim(), prompt = prompt.trim(), enabled = enabled, schedule = schedule),
                    context = context,
                )
            }
            saving = false
            onDismiss()
        }
    }

    fun remove() {
        if (base.id.isBlank()) {
            onDismiss()
            return
        }
        scope.launch {
            runCatching { ScheduledTaskRepository.deleteTask(base.id, context = context) }
            onDismiss()
        }
    }

    CouiScaffoldPage(
        title = if (task == null) "新建定时任务" else "编辑定时任务",
        onBack = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CouiTextField(value = name, onValueChange = { name = it }, label = "任务名称", singleLine = true)
            CouiTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = "执行指令（发给 Agent 的原话）",
                singleLine = false,
                minLines = 3,
            )
            CouiDropdownPreference(
                title = "触发方式",
                items = TRIGGER_LABELS,
                selectedIndex = kindIndex,
                onSelectedIndexChange = { kindIndex = it },
            )
            val kind = TRIGGER_KINDS[kindIndex]
            when (kind) {
                ScheduledTaskTriggerKind.INTERVAL -> CouiTextField(
                    value = intervalText,
                    onValueChange = { intervalText = it.filter(Char::isDigit) },
                    label = "间隔（分钟，最少 5）",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                ScheduledTaskTriggerKind.ONCE -> CouiPreference(
                    title = "一次性任务",
                    summary = "保存后按填写的时分在下一次到达时运行一次",
                )
                else -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CouiTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                        label = "时（0-23）",
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    CouiTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                        label = "分（0-59）",
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
            CouiPreference(
                title = "是否启用",
                summary = if (enabled) "到点自动运行" else "保存但先不运行",
                onClick = { enabled = !enabled },
            )
            if (task != null) {
                CouiButton(
                    text = "删除任务",
                    onClick = { remove() },
                    role = CouiButtonRole.Destructive,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            CouiButton(
                text = if (saving) "保存中…" else "保存",
                onClick = { save() },
                enabled = !saving && prompt.isNotBlank(),
                role = CouiButtonRole.Primary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        CouiPageBottomSpacer()
    }
}

private val TRIGGER_KINDS = listOf(
    ScheduledTaskTriggerKind.ONCE,
    ScheduledTaskTriggerKind.DAILY,
    ScheduledTaskTriggerKind.WEEKDAYS,
    ScheduledTaskTriggerKind.WEEKLY,
    ScheduledTaskTriggerKind.INTERVAL,
)

private val TRIGGER_LABELS = listOf("一次性", "每天", "工作日", "每周", "固定间隔")

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun statusLabel(task: ScheduledTask): String = when {
    !task.autoDisabledReason.isNullOrBlank() -> "已自动停用"
    !task.enabled -> "已停用"
    task.lastStatus == ScheduledTaskRunStatus.FAILED -> "上次失败"
    else -> "已启用"
}

private fun scheduleLabel(schedule: ScheduledTaskSchedule): String = when (schedule.kind) {
    ScheduledTaskTriggerKind.ONCE -> "一次性"
    ScheduledTaskTriggerKind.DAILY -> "每天 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.WEEKDAYS -> "工作日 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.WEEKLY -> "每周 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.INTERVAL -> "每 ${schedule.intervalMinutes} 分钟"
    ScheduledTaskTriggerKind.CRON -> "Cron：${schedule.cronExpression}"
}
