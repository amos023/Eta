package io.github.mangi.eta.ui.screens.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.text.KeyboardOptions
import io.github.mangi.eta.R
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskSchedule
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
import kotlinx.coroutines.launch

/** 定时任务管理页：列表 + 同页编辑（不拆二级路由，少一段导航）。 */
@Composable
internal fun ScheduledTasksScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by ScheduledTaskRepository.observeTasks(context).collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<ScheduledTask?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    if (showEditor) {
        ScheduledTaskEditor(
            task = editing,
            onDismiss = {
                showEditor = false
                editing = null
            },
        )
        return
    }

    CouiScaffoldPage(
        title = stringResource(R.string.route_scheduled_tasks),
        onBack = onBack,
        actions = {
            CouiTopAppBarIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "新建任务",
                onClick = {
                    editing = null
                    showEditor = true
                },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                            append(" · ")
                            append(if (task.enabled) "已启用" else "已停用")
                            if (!task.lastSummary.isNullOrBlank()) {
                                append("\n")
                                append(task.lastSummary)
                            }
                        },
                        onClick = {
                            editing = task
                            showEditor = true
                        },
                    )
                }
            }
        }
        CouiPageBottomSpacer()
    }
}

@Composable
private fun ScheduledTaskEditor(task: ScheduledTask?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = task ?: ScheduledTask(id = "", name = "", prompt = "")
    var name by remember { mutableStateOf(base.name) }
    var prompt by remember { mutableStateOf(base.prompt) }
    var kindIndex by remember {
        mutableStateOf(TRIGGER_KINDS.indexOf(base.schedule.kind).coerceAtLeast(0))
    }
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
                    base.copy(
                        name = name.trim(),
                        prompt = prompt.trim(),
                        enabled = enabled,
                        schedule = schedule,
                    ),
                    context = context,
                )
            }
            saving = false
            onDismiss()
        }
    }

    fun remove() {
        val id = base.id
        if (id.isBlank()) {
            onDismiss()
            return
        }
        scope.launch {
            runCatching { ScheduledTaskRepository.deleteTask(id, context = context) }
            onDismiss()
        }
    }

    CouiScaffoldPage(
        title = if (task == null) "新建定时任务" else "编辑定时任务",
        onBack = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CouiTextField(
                value = name,
                onValueChange = { name = it },
                label = "任务名称",
                singleLine = true,
            )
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
            if (kind == ScheduledTaskTriggerKind.INTERVAL) {
                CouiTextField(
                    value = intervalText,
                    onValueChange = { intervalText = it.filter(Char::isDigit) },
                    label = "间隔（分钟，最少 5）",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            } else if (kind != ScheduledTaskTriggerKind.ONCE) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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
            if (kind == ScheduledTaskTriggerKind.ONCE) {
                CouiPreference(
                    title = "一次性任务",
                    summary = "保存后会按你填写的时分在下一次到达时运行一次，具体日期由调度器计算",
                )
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

private fun scheduleLabel(schedule: ScheduledTaskSchedule): String = when (schedule.kind) {
    ScheduledTaskTriggerKind.ONCE -> "一次性"
    ScheduledTaskTriggerKind.DAILY -> "每天 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.WEEKDAYS -> "工作日 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.WEEKLY -> "每周 %02d:%02d".format(schedule.hour, schedule.minute)
    ScheduledTaskTriggerKind.INTERVAL -> "每 ${schedule.intervalMinutes} 分钟"
    ScheduledTaskTriggerKind.CRON -> "Cron：${schedule.cronExpression}"
}
