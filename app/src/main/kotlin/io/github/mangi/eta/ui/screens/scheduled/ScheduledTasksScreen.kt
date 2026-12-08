package io.github.mangi.eta.ui.screens.scheduled

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Footer
import com.itos.coui.layout.Group
import com.itos.coui.picker.WheelPicker
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.scheduler.ScheduledTaskRunner
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskDeliveryMode
import io.github.mangi.eta.data.model.ReasoningEffort
import io.github.mangi.eta.data.model.ScheduledTaskMisfirePolicy
import io.github.mangi.eta.data.model.ScheduledTaskRun
import io.github.mangi.eta.data.model.ScheduledTaskRunStatus
import io.github.mangi.eta.data.model.ScheduledTaskSchedule
import io.github.mangi.eta.data.model.ScheduledTaskSessionMode
import io.github.mangi.eta.data.model.ScheduledTaskTriggerKind
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.ScheduledTaskRepository
import io.github.mangi.eta.ui.components.EtaChoiceChip
import io.github.mangi.eta.ui.components.coui.CouiButton
import io.github.mangi.eta.ui.components.coui.CouiButtonRole
import io.github.mangi.eta.ui.components.coui.CouiConfirmDialog
import io.github.mangi.eta.ui.components.coui.CouiDropdownPreference
import io.github.mangi.eta.ui.components.coui.CouiPageBottomSpacer
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffoldPage
import io.github.mangi.eta.ui.components.coui.CouiSectionTitle
import io.github.mangi.eta.ui.components.coui.CouiSwitchPreference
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

    // 三屏共用一个路由，必须自己接管返回：否则一次返回就把整页退回设置页。
    val paneBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = paneBackState,
        isBackEnabled = pane != ScheduledPane.List,
        onBackCompleted = {
            when (pane) {
                ScheduledPane.Editor -> {
                    pane = if (selectedId != null) ScheduledPane.Detail else ScheduledPane.List
                    editing = null
                }
                ScheduledPane.Detail -> {
                    pane = ScheduledPane.List
                    selectedId = null
                }
                ScheduledPane.List -> Unit
            }
        },
    )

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
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!batteryExempt || attention.isNotEmpty()) {
                    CouiSectionTitle("需要处理")
                    Group {
                        if (!batteryExempt) {
                            CouiPreference(
                                title = "允许后台无限制耗电",
                                summary = "系统休眠会中断定时任务，开启后到点才能稳定触发",
                                value = "前往开启",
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
                            )
                            if (attention.isNotEmpty()) Divider()
                        }
                        if (attention.isNotEmpty()) {
                            CouiPreference(
                                title = "有 ${attention.size} 个任务需要处理",
                                summary = "连续失败或被自动停用，点进详情看最近一次结果",
                                showChevron = false,
                            )
                        }
                    }
                }

                CouiSectionTitle("快速开始")
                Group {
                    TEMPLATES.forEachIndexed { index, template ->
                        if (index > 0) Divider()
                        CouiPreference(
                            title = template.name,
                            summary = template.summary,
                            onClick = {
                                editing = template.toTask()
                                pane = ScheduledPane.Editor
                            },
                        )
                    }
                }

                CouiSectionTitle("我的任务")
                if (tasks.isEmpty()) {
                    val emptyColors = CouiPageDefaults.themeColors(CouiTheme.isDark)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CouiText(
                            text = "还没有定时任务",
                            kind = CouiTextKind.ItemTitle,
                            color = emptyColors.title,
                        )
                        CouiText(
                            text = "点右上角 + 新建，或直接在对话里说「每天早八点汇总通知」",
                            kind = CouiTextKind.ItemSummary,
                            color = emptyColors.summary,
                        )
                    }
                } else {
                    Group {
                        tasks.forEachIndexed { index, task ->
                            if (index > 0) Divider()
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
                }

                CouiSectionTitle("说明")
                Footer(
                    text = "定时任务在后台静默运行，只在有需要你关注的结果时通知；" +
                        "也可以在聊天里直接对 Eta 说「每天晚上十点汇总通知」。",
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
            var confirmDelete by remember(selected.id) { mutableStateOf(false) }
            CouiScaffoldPage(
                title = selected.name.ifBlank { "定时任务" },
                onBack = {
                    pane = ScheduledPane.List
                    selectedId = null
                },
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CouiSectionTitle("运行")
                    Group {
                        CouiPreference(title = "触发", value = scheduleLabel(selected.schedule), showChevron = false)
                        Divider()
                        CouiPreference(title = "状态", value = statusLabel(selected), showChevron = false)
                        Divider()
                        CouiPreference(
                            title = "下次运行",
                            value = selected.nextRunAt?.let(::formatTime) ?: "—",
                            showChevron = false,
                        )
                        Divider()
                        CouiPreference(
                            title = "上次运行",
                            value = selected.lastRunAt?.let(::formatTime) ?: "—",
                            showChevron = false,
                        )
                    }

                    CouiSectionTitle("投递")
                    Group {
                        CouiPreference(
                            title = "投递方式",
                            value = when (selected.deliveryMode) {
                                ScheduledTaskDeliveryMode.ALWAYS -> "每次通知"
                                ScheduledTaskDeliveryMode.ON_CHANGE -> "仅变动提醒"
                                else -> "静默归档"
                            },
                            showChevron = false,
                        )
                        Divider()
                        CouiPreference(
                            title = "会话归档",
                            value = if (selected.sessionMode == ScheduledTaskSessionMode.DEDICATED) {
                                "固定专属频道"
                            } else {
                                "每次独立归档"
                            },
                            showChevron = false,
                        )
                    }

                    CouiSectionTitle("指令")
                    Group {
                        CouiPreference(title = "任务指令", summary = selected.prompt, showChevron = false)
                        if (!selected.autoDisabledReason.isNullOrBlank()) {
                            Divider()
                            CouiPreference(
                                title = "已自动停用",
                                summary = selected.autoDisabledReason,
                                showChevron = false,
                            )
                        }
                    }

                    CouiSectionTitle("操作")
                    Group {
                        CouiPreference(
                            title = if (selected.enabled) "停用任务" else "启用任务",
                            onClick = {
                                scope.launch {
                                    ScheduledTaskRepository.setEnabled(
                                        selected.id,
                                        !selected.enabled,
                                        context = context,
                                    )
                                }
                            },
                        )
                        Divider()
                        CouiPreference(
                            title = "立即运行一次",
                            onClick = {
                                scope.launch {
                                    runCatching { ScheduledTaskRunner.triggerManualRun(context, selected.id) }
                                }
                            },
                        )
                        Divider()
                        CouiPreference(
                            title = "编辑",
                            onClick = {
                                editing = selected
                                pane = ScheduledPane.Editor
                            },
                        )
                        Divider()
                        CouiPreference(
                            title = "删除任务",
                            onClick = { confirmDelete = true },
                        )
                    }

                    CouiSectionTitle("运行记录")
                    Group {
                        if (runs.isEmpty()) {
                            CouiPreference(title = "还没有运行过", showChevron = false)
                        } else {
                            runs.forEachIndexed { index, run ->
                                if (index > 0) Divider()
                                RunRow(run)
                            }
                        }
                    }
                }
                CouiPageBottomSpacer()
            }
            if (confirmDelete) {
                CouiConfirmDialog(
                    visible = true,
                    title = "删除任务",
                    message = "删除「" + selected.name.ifBlank { selected.prompt.take(16) } + "」后不再运行，运行记录一并清除。",
                    confirmText = "删除",
                    destructive = true,
                    onConfirm = {
                        confirmDelete = false
                        scope.launch {
                            runCatching { ScheduledTaskRepository.deleteTask(selected.id, context = context) }
                            pane = ScheduledPane.List
                            selectedId = null
                        }
                    },
                    onDismissRequest = { confirmDelete = false },
                )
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
        showChevron = false,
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
    var showTimePicker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // 更多设置里的可编辑项
    var selectedModelId by remember { mutableStateOf(base.modelId) }
    var timeoutSeconds by remember { mutableStateOf(base.timeoutSeconds) }
    var sessionMode by remember { mutableStateOf(base.sessionMode) }
    var misfirePolicy by remember { mutableStateOf(base.misfirePolicy) }
    var quietHours by remember { mutableStateOf(base.quietHours) }
    var capabilities by remember { mutableStateOf(base.capabilities) }
    var weekDays by remember { mutableStateOf(base.schedule.daysOfWeek) }
    var onceDelayMinutes by remember { mutableStateOf(ONCE_DELAY_CHOICES[2]) }
    var cronText by remember { mutableStateOf(base.schedule.cronExpression) }
    var reasoningEffort by remember { mutableStateOf(base.reasoningEffort) }
    val providers by ProviderRepository.providersFlow().collectAsState(initial = emptyList())
    // 任务存的是模型条目 id，这里列成「供应商 · 模型」方便直接选。
    val modelChoices = remember(providers) {
        providers.flatMap { provider ->
            provider.models.filter { it.isEnabled }.map { model ->
                model.id to (provider.name + " · " + model.displayName)
            }
        }
    }

    fun save() {
        if (saving || prompt.isBlank()) return
        val kind = TRIGGER_KINDS[kindIndex]
        if (kind == ScheduledTaskTriggerKind.CRON && cronText.isBlank()) {
            Toast.makeText(context, "先填一个 Cron 表达式，例如 0 8 * * *", Toast.LENGTH_SHORT).show()
            return
        }
        saving = true
        val schedule = base.schedule.copy(
            kind = kind,
            hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 9,
            minute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0,
            intervalMinutes = (intervalText.toIntOrNull() ?: 60).coerceAtLeast(5),
            // 每周至少要有一天，否则永远不触发。
            daysOfWeek = if (kind == ScheduledTaskTriggerKind.WEEKLY) {
                weekDays.ifEmpty { setOf(7) }
            } else {
                base.schedule.daysOfWeek
            },
            // 一次性任务按「多久之后」换算成绝对时间点。
            triggerAtEpochMs = if (kind == ScheduledTaskTriggerKind.ONCE) {
                System.currentTimeMillis() + onceDelayMinutes * 60_000L
            } else {
                base.schedule.triggerAtEpochMs
            },
            cronExpression = if (kind == ScheduledTaskTriggerKind.CRON) cronText.trim() else base.schedule.cronExpression,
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
                        modelId = selectedModelId,
                        timeoutSeconds = timeoutSeconds,
                        sessionMode = sessionMode,
                        misfirePolicy = misfirePolicy,
                        reasoningEffort = reasoningEffort,
                        quietHours = quietHours,
                        capabilities = capabilities,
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

    val kind = TRIGGER_KINDS[kindIndex]
    val hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val minute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0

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
        Column(modifier = Modifier.fillMaxWidth()) {
            CouiSectionTitle("任务内容")
            val editColors = CouiPageDefaults.themeColors(CouiTheme.isDark)
            Group {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CouiText(
                        text = "任务名称",
                        kind = CouiTextKind.ItemSummary,
                        color = editColors.summary,
                    )
                    CouiTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "如：每日晚间简报",
                        singleLine = true,
                        flat = true,
                    )
                }
                Divider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CouiText(
                        text = "要 Eta 做什么",
                        kind = CouiTextKind.ItemSummary,
                        color = editColors.summary,
                    )
                    CouiTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = "说清楚什么时候做、做完汇报什么",
                        singleLine = false,
                        minLines = 2,
                        flat = true,
                    )
                }
            }

            CouiSectionTitle("运行时间")
            Group {
                CouiDropdownPreference(
                    title = "重复方式",
                    items = TRIGGER_LABELS,
                    selectedIndex = kindIndex,
                    onSelectedIndexChange = { kindIndex = it },
                    summary = nextRunHint(kindIndex, hourText, minuteText),
                )
                if (kind == ScheduledTaskTriggerKind.ONCE) {
                    Divider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CouiText(
                            text = "多久之后运行",
                            kind = CouiTextKind.ItemSummary,
                            color = editColors.summary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ONCE_DELAY_CHOICES.forEach { minutes ->
                                EtaChoiceChip(
                                    text = formatDelayLabel(minutes),
                                    selected = onceDelayMinutes == minutes,
                                    onClick = { onceDelayMinutes = minutes },
                                )
                            }
                        }
                    }
                } else if (kind == ScheduledTaskTriggerKind.CRON) {
                    Divider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CouiText(
                            text = "Cron 表达式（分 时 日 月 周）",
                            kind = CouiTextKind.ItemSummary,
                            color = editColors.summary,
                        )
                        CouiTextField(
                            value = cronText,
                            onValueChange = { cronText = it.take(80) },
                            placeholder = "0 8 * * *",
                            singleLine = true,
                            flat = true,
                        )
                    }
                } else if (kind != ScheduledTaskTriggerKind.INTERVAL) {
                    Divider()
                    CouiPreference(
                        title = "触发时间",
                        value = "%02d:%02d".format(hour, minute),
                        onClick = { showTimePicker = true },
                    )
                } else {
                    Divider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CouiText(
                            text = "间隔分钟数（最少 5）",
                            kind = CouiTextKind.ItemSummary,
                            color = editColors.summary,
                        )
                        CouiTextField(
                            value = intervalText,
                            onValueChange = { intervalText = it.filter(Char::isDigit) },
                            placeholder = "120",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            flat = true,
                        )
                    }
                }
            }

                if (kind == ScheduledTaskTriggerKind.WEEKLY) {
                    Divider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CouiText(
                            text = "星期",
                            kind = CouiTextKind.ItemSummary,
                            color = editColors.summary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WEEKDAY_LABELS.forEachIndexed { index, label ->
                                val day = index + 1
                                EtaChoiceChip(
                                    text = label,
                                    selected = day in weekDays,
                                    onClick = {
                                        weekDays = if (day in weekDays) weekDays - day else weekDays + day
                                    },
                                )
                            }
                        }
                    }
                }

            CouiSectionTitle("通知方式")
            Group {
                CouiDropdownPreference(
                    title = "结果通知",
                    items = DELIVERY_LABELS,
                    selectedIndex = DELIVERY_MODES.indexOf(deliveryMode).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        deliveryMode = DELIVERY_MODES[index.coerceIn(0, DELIVERY_MODES.lastIndex)]
                    },
                )
                Divider()
                CouiSwitchPreference(
                    title = "运行时显示进度通知",
                    summary = "关闭后后台静默执行，不弹状态栏运行胶囊，仅在完成时按上方设置推送结果",
                    checked = showRunningNotification,
                    onCheckedChange = { showRunningNotification = it },
                )
                Divider()
                CouiSwitchPreference(
                    title = "启用",
                    summary = if (enabled) "到点自动运行" else "保存但先不运行",
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                )
            }

            CouiSectionTitle("模型与策略")
            Group {
                CouiDropdownPreference(
                    title = "模型",
                    items = listOf("跟随全局默认") + modelChoices.map { it.second },
                    selectedIndex = (modelChoices.indexOfFirst { it.first == selectedModelId } + 1)
                        .coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        selectedModelId = if (index <= 0) null else modelChoices[index - 1].first
                    },
                )
                Divider()
                CouiDropdownPreference(
                    title = "思考档位",
                    items = listOf("跟随全局默认") + EFFORT_LABELS,
                    selectedIndex = (EFFORT_VALUES.indexOf(reasoningEffort) + 1).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        reasoningEffort = if (index <= 0) null else EFFORT_VALUES[index - 1]
                    },
                )
                Divider()
                CouiDropdownPreference(
                    title = "会话归档",
                    items = listOf("每次独立归档", "固定专属频道"),
                    selectedIndex = if (sessionMode == ScheduledTaskSessionMode.DEDICATED) 1 else 0,
                    onSelectedIndexChange = { index ->
                        sessionMode = if (index == 1) {
                            ScheduledTaskSessionMode.DEDICATED
                        } else {
                            ScheduledTaskSessionMode.ISOLATED
                        }
                    },
                )
                Divider()
                CouiDropdownPreference(
                    title = "超时",
                    items = TIMEOUT_LABELS,
                    selectedIndex = TIMEOUT_CHOICES.indexOf(timeoutSeconds).coerceAtLeast(1),
                    onSelectedIndexChange = { index ->
                        timeoutSeconds = TIMEOUT_CHOICES[index.coerceIn(0, TIMEOUT_CHOICES.lastIndex)]
                    },
                )
                Divider()
                CouiDropdownPreference(
                    title = "错过触发",
                    items = listOf("窗口内补跑一次", "直接跳过"),
                    selectedIndex = if (misfirePolicy == ScheduledTaskMisfirePolicy.SKIP) 1 else 0,
                    onSelectedIndexChange = { index ->
                        misfirePolicy = if (index == 1) {
                            ScheduledTaskMisfirePolicy.SKIP
                        } else {
                            ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW
                        }
                    },
                )
                Divider()
                CouiSwitchPreference(
                    title = "免打扰",
                    summary = "开启后 " + "%02d:%02d–%02d:%02d".format(
                        quietHours.startHour,
                        quietHours.startMinute,
                        quietHours.endHour,
                        quietHours.endMinute,
                    ) + " 之间只记录不打扰",
                    checked = quietHours.enabled,
                    onCheckedChange = { quietHours = quietHours.copy(enabled = it) },
                )
            }

            CouiSectionTitle("能力")
            Group {
                CouiSwitchPreference(
                    title = "浏览器",
                    summary = "允许任务里打开网页、抓取页面内容",
                    checked = capabilities.browserTools,
                    onCheckedChange = { capabilities = capabilities.copy(browserTools = it) },
                )
                Divider()
                CouiSwitchPreference(
                    title = "读取设备状态",
                    summary = "通知、日程、电量等只读信息",
                    checked = capabilities.deviceReadTools,
                    onCheckedChange = { capabilities = capabilities.copy(deviceReadTools = it) },
                )
                Divider()
                CouiSwitchPreference(
                    title = "操作设备",
                    summary = "发通知、设闹钟、改设置等写操作",
                    checked = capabilities.deviceActionTools,
                    onCheckedChange = { capabilities = capabilities.copy(deviceActionTools = it) },
                )
                Divider()
                CouiSwitchPreference(
                    title = "终端",
                    summary = "允许执行 shell 命令",
                    checked = capabilities.terminalTools,
                    onCheckedChange = { capabilities = capabilities.copy(terminalTools = it) },
                )
                Divider()
                CouiSwitchPreference(
                    title = "MCP 工具",
                    summary = "已接入的 MCP 服务",
                    checked = capabilities.mcpTools,
                    onCheckedChange = { capabilities = capabilities.copy(mcpTools = it) },
                )
                Divider()
                CouiSwitchPreference(
                    title = "界面操作",
                    summary = "锁屏后台不建议开启，会拉起界面",
                    checked = capabilities.guiTools,
                    onCheckedChange = { capabilities = capabilities.copy(guiTools = it) },
                )
            }

            // 保存走右上角的勾，底部只留破坏性操作，避免同一动作出现两个入口。
            if (task != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CouiPageDefaults.horizontalMargin)
                        .padding(top = 20.dp),
                ) {
                    CouiButton(
                        text = "删除任务",
                        onClick = { remove() },
                        role = CouiButtonRole.Destructive,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        CouiPageBottomSpacer()
    }

    if (showTimePicker) {
        TimeWheelDialog(
            hour = hour,
            minute = minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { pickedHour, pickedMinute ->
                hourText = pickedHour.toString()
                minuteText = pickedMinute.toString()
                showTimePicker = false
            },
        )
    }
}

/** 时分双滚轮，替代原来的两个数字输入框。 */
@Composable
private fun TimeWheelDialog(
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(CouiTheme.isDark)
    var selectedHour by remember { mutableIntStateOf(hour.coerceIn(0, 23)) }
    var selectedMinute by remember { mutableIntStateOf(minute.coerceIn(0, 59)) }
    CouiConfirmDialog(
        visible = true,
        title = "触发时间",
        message = null,
        confirmText = "确定",
        onConfirm = { onConfirm(selectedHour, selectedMinute) },
        onDismissRequest = onDismiss,
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelPicker(
                    value = selectedHour,
                    onValueChange = { selectedHour = it },
                    valueRange = 0..23,
                    label = "时",
                    dark = CouiTheme.isDark,
                    wrap = true,
                    formatter = { "%02d".format(it) },
                    modifier = Modifier.width(104.dp),
                )
                BasicText(
                    text = ":",
                    style = TextStyle(
                        color = colors.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                WheelPicker(
                    value = selectedMinute,
                    onValueChange = { selectedMinute = it },
                    valueRange = 0..59,
                    label = "分",
                    dark = CouiTheme.isDark,
                    wrap = true,
                    formatter = { "%02d".format(it) },
                    modifier = Modifier.width(104.dp),
                )
            }
        },
    )
}

private fun nextRunHint(kindIndex: Int, hourText: String, minuteText: String): String {
    val kind = TRIGGER_KINDS[kindIndex]
    return when (kind) {
        ScheduledTaskTriggerKind.INTERVAL -> "按间隔运行"
        ScheduledTaskTriggerKind.ONCE -> "保存后按所选延迟运行一次"
        ScheduledTaskTriggerKind.CRON -> "按 Cron 表达式运行"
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
    ScheduledTaskTriggerKind.CRON,
)

/** 一次性任务的可选延迟（分钟）。 */
private val ONCE_DELAY_CHOICES = listOf(5, 15, 30, 60, 120, 360)

private val TRIGGER_LABELS = listOf("一次性", "每天", "工作日", "每周", "固定间隔", "Cron")

private val TIMEOUT_CHOICES = listOf(120, 300, 600, 900)

private val TIMEOUT_LABELS = listOf("2 分钟", "5 分钟（推荐）", "10 分钟", "15 分钟")

private val WEEKDAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

private val EFFORT_VALUES: List<String> = ReasoningEffort.entries.map { it.wireValue }

private val EFFORT_LABELS: List<String> = ReasoningEffort.entries.map { it.displayName }

private fun formatDelayLabel(minutes: Int): String = if (minutes % 60 == 0) {
    "${minutes / 60} 小时"
} else {
    "$minutes 分钟"
}

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun statusLabel(task: ScheduledTask): String = when {
    !task.autoDisabledReason.isNullOrBlank() -> "已自动停用"
    !task.enabled -> "已停用"
    task.lastStatus == ScheduledTaskRunStatus.FAILED -> "上次失败"
    else -> "已启用"
}

private fun scheduleLabel(schedule: ScheduledTaskSchedule): String = when (schedule.kind) {
    ScheduledTaskTriggerKind.ONCE -> schedule.triggerAtEpochMs
        ?.let { "一次性 · " + formatTime(it) }
        ?: "一次性"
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
