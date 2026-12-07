package io.github.mangi.eta.ui.screens.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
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
import io.github.mangi.eta.ui.components.EtaChoiceChip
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
            val batteryExempt = remember(tasks) {
                runCatching {
                    val power = context.getSystemService(android.content.Context.POWER_SERVICE)
                        as android.os.PowerManager
                    power.isIgnoringBatteryOptimizations(context.packageName)
                }.getOrDefault(true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                if (!batteryExempt) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CouiPreference(
                            title = "建议允许后台无限制耗电",
                            summary = "允许后台无限制运行，避免系统休眠中断定时任务。",
                        )
                        CouiButton(
                            text = "前往开启",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            android.net.Uri.parse("package:" + context.packageName),
                                        ),
                                    )
                                }
                            },
                            role = CouiButtonRole.Primary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (attention.isNotEmpty()) {
                    CouiPreference(
                        title = "有 ${attention.size} 个任务需要处理",
                        summary = "连续失败或被自动停用，点进详情看最近一次结果",
                    )
                }
                CouiPreference(title = "快速开始")
                TEMPLATES.forEach { template ->
                    CouiPreference(
                        title = template.name,
                        summary = template.summary,
                        onClick = {
                            editing = template.toTask()
                            pane = ScheduledPane.Editor
                        },
                    )
                }
                CouiPreference(title = "我的任务")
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
                                append(" · ").append(statusLabel(task))
                                if (task.lastSummary.isNotBlank()) {
                                    append("\n").append(task.lastSummary.take(160))
                                }
                            },
                            onClick = {
                                selectedId = task.id
                                pane = ScheduledPane.Detail
                            },
                        )
                    }
                }
                CouiPreference(
                    title = "定时任务会在后台静默运行，只在有需要你关注的结果时通知；也可以在聊天中直接对 Eta 说「每天晚上十点汇总通知」。",
                )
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
    var deliveryMode by remember { mutableStateOf(base.deliveryMode) }
    var showRunningNotification by remember { mutableStateOf(base.showRunningNotification) }
    var enabled by remember { mutableStateOf(base.enabled) }
    var showTimeEditor by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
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
                        deliveryMode = deliveryMode,
                        showRunningNotification = showRunningNotification,
                    ),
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
        actions = {
            CouiTopAppBarIconButton(
                icon = Icons.Rounded.Check,
                contentDescription = "保存",
                onClick = { save() },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            CouiPreference(title = "任务内容")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CouiTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "任务名称（如：每日晚间简报）",
                    singleLine = true,
                )
                CouiTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = "要 Eta 做什么",
                    singleLine = false,
                    minLines = 4,
                )
            }

            CouiPreference(title = "运行时间", value = nextRunHint(kindIndex, hourText, minuteText))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TRIGGER_LABELS.forEachIndexed { index, label ->
                    EtaChoiceChip(
                        text = label,
                        selected = kindIndex == index,
                        onClick = { kindIndex = index },
                    )
                }
            }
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
                else -> {
                    CouiPreference(
                        title = "触发时间",
                        value = "%02d:%02d".format(
                            hourText.toIntOrNull() ?: 9,
                            minuteText.toIntOrNull() ?: 0,
                        ),
                        onClick = { showTimeEditor = !showTimeEditor },
                    )
                    if (showTimeEditor) {
                        Row(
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
                }
            }

            CouiPreference(title = "通知方式")
            CouiPreference(
                title = "结果通知",
                value = DELIVERY_LABELS[DELIVERY_MODES.indexOf(deliveryMode).coerceAtLeast(0)],
                onClick = {
                    val next = (DELIVERY_MODES.indexOf(deliveryMode) + 1).mod(DELIVERY_MODES.size)
                    deliveryMode = DELIVERY_MODES[next]
                },
            )
            CouiPreference(
                title = "运行时显示进度通知",
                summary = "关闭后后台静默执行，不弹状态栏运行胶囊，仅在完成时按上方设置推送结果",
                onClick = { showRunningNotification = !showRunningNotification },
            )

            CouiPreference(
                title = "是否启用",
                summary = if (enabled) "到点自动运行" else "保存但先不运行",
                onClick = { enabled = !enabled },
            )

            CouiPreference(
                title = "更多设置（模型、权限、会话与防打扰）",
                summary = if (showAdvanced) "当前默认已针对锁屏后台静默执行优化" else "点开查看当前生效的默认策略",
                onClick = { showAdvanced = !showAdvanced },
            )
            if (showAdvanced) {
                CouiPreference(
                    title = "模型",
                    value = base.modelId?.takeIf { it.isNotBlank() } ?: "跟随全局默认",
                )
                CouiPreference(
                    title = "超时",
                    value = "${base.timeoutSeconds} 秒",
                )
                CouiPreference(
                    title = "会话归档",
                    value = if (base.sessionMode == ScheduledTaskSessionMode.DEDICATED) "固定专属频道" else "每次独立归档",
                )
                CouiPreference(
                    title = "免打扰",
                    summary = "默认不打扰；需要精细时段请到任务详情页调整",
                )
            }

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

private fun nextRunHint(kindIndex: Int, hourText: String, minuteText: String): String {
    val kind = TRIGGER_KINDS[kindIndex]
    return when (kind) {
        ScheduledTaskTriggerKind.INTERVAL -> "按间隔运行"
        ScheduledTaskTriggerKind.ONCE -> "一次性"
        else -> "下次运行：%02d:%02d".format(
            hourText.toIntOrNull() ?: 9,
            minuteText.toIntOrNull() ?: 0,
        )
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

private data class ScheduledTemplate(
    val name: String,
    val summary: String,
    val prompt: String,
    val schedule: ScheduledTaskSchedule,
) {
    fun toTask(): ScheduledTask = ScheduledTask(
        id = "",
        name = name,
        prompt = prompt,
        schedule = schedule,
    )
}

private val TEMPLATES = listOf(
    ScheduledTemplate(
        name = "每日晚间简报",
        summary = "每天 22:00 · 汇总今天错过的重要通知、应用使用与明日日程",
        prompt = "汇总今天错过的重要通知、应用使用情况，并列出明日日程要点，简洁汇报。",
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0),
    ),
    ScheduledTemplate(
        name = "工作日晨间简报",
        summary = "工作日 08:00 · 结合今日日程、当地天气与关注动态生成晨间要点",
        prompt = "结合今日日程、当地天气和我关注的动态，生成一份晨间要点。",
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKDAYS, hour = 8, minute = 0),
    ),
    ScheduledTemplate(
        name = "网页动态雷达",
        summary = "每 2 小时 · 定时巡检指定网页，有变化立刻通知，无变化静默",
        prompt = "巡检我指定的网页，有变化就告诉我变在哪里，没变化不要发通知。",
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 120),
    ),
    ScheduledTemplate(
        name = "每周手机与习惯复盘",
        summary = "每周日 21:00 · 周日晚总结本周应用时长、存储空间与记忆整理",
        prompt = "总结本周的应用使用时长、存储空间变化，并整理这段时间的记忆要点。",
        schedule = ScheduledTaskSchedule(
            kind = ScheduledTaskTriggerKind.WEEKLY,
            hour = 21,
            minute = 0,
            daysOfWeek = setOf(7),
        ),
    ),
)

private val DELIVERY_MODES = listOf(
    ScheduledTaskDeliveryMode.ALWAYS,
    ScheduledTaskDeliveryMode.ON_CHANGE,
    ScheduledTaskDeliveryMode.SILENT,
)

private val DELIVERY_LABELS = listOf("每次完成后通知", "仅变动提醒", "静默归档")
