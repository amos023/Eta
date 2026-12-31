package io.github.mangi.eta.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ImportContacts
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsBar
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerifiedUser
import io.github.mangi.eta.ui.components.StatusSuccess
import io.github.mangi.eta.ui.components.StatusWarning
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.mangi.eta.BuildConfig
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.accessibility.AccessibilityProtectionClient
import io.github.mangi.eta.agent.accessibility.AgentAccessibilityService
import io.github.mangi.eta.agent.voice.AssistantControlClient
import io.github.mangi.eta.agent.voice.AssistantRoleHelper
import io.github.mangi.eta.config.PowerAssistantTarget
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.mind.MindMarkdownStructuredCodec
import io.github.mangi.eta.data.mind.MindSettings
import io.github.mangi.eta.data.mind.MindVaultRepository
import io.github.mangi.eta.data.mind.MindVolume
import io.github.mangi.eta.data.model.ReasoningEffort
import io.github.mangi.eta.ui.components.localizedLabel
import io.github.mangi.eta.ui.components.reasoningEffortLabelMap
import io.github.mangi.eta.data.model.StartupConversationMode
import io.github.mangi.eta.data.model.enabledModel
import io.github.mangi.eta.data.provider.BuiltinProviders
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.data.update.AppLatestRelease
import io.github.mangi.eta.data.update.AppUpdateChecker
import io.github.mangi.eta.ui.state.EnhancementSettingsHistory
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.LanguagePreference
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import io.github.mangi.eta.ui.model.AgentModelPickerProjector
import io.github.mangi.eta.ui.navigation.AppRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.setValue

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        content()
    }
}

private data class SettingsSystemStatus(
    val accessibilityGranted: Boolean = false,
    val accessibilityProtectionEnabled: Boolean = false,
    val activeFocusCount: Int = 0,
)

@Volatile
private var cachedSettingsSystemStatus: SettingsSystemStatus? = null

/**
 * 模块配置界面。
 *
 * 开关默认值由 [Prefs.Keys.BOOLEAN_DEFAULTS] 统一定义。Eta Runtime 自己消费的开关写入
 * App 本地配置；仅 Hook 消费的开关通过 RemotePreferences 提交到 LSPosed。
 */
@Composable
internal fun SettingsScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
    selectedRoute: AppRoute? = null,
) {
    SettingsPageContent(
        context = context,
        selectedRoute = selectedRoute,
        onNavigate = onNavigate,
        onBack = onBack,
    )
}

@Composable
private fun SettingsPageContent(
    context: Context,
    selectedRoute: AppRoute?,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val enhancementHistory = remember(context.applicationContext) { EnhancementSettingsHistory(context) }
    var hasConnectedFramework by remember { mutableStateOf(enhancementHistory.hasConnected) }

    // 无障碍状态走异步查询，避免首帧进入设置页时在主线程触发同步 Binder IPC。
    var systemStatus by remember {
        mutableStateOf(cachedSettingsSystemStatus ?: SettingsSystemStatus())
    }
    val accessibilityGranted = systemStatus.accessibilityGranted
    val accessibilityProtectionEnabled = systemStatus.accessibilityProtectionEnabled
    var accessibilityProtectionPending by remember { mutableStateOf(false) }

    // 关于组：版本信息与更新检查。结果对话框在列表外渲染，状态需要页面级 owner。
    val appVersionName = BuildConfig.VERSION_NAME
    val appVersionSummary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openUrl: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    var retainedUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    if (availableUpdate != null) retainedUpdate = availableUpdate
    val checkForUpdate: () -> Unit = {
        if (!checkingUpdate) {
            checkingUpdate = true
            coroutineScope.launch {
                val release = runCatching {
                    withContext(Dispatchers.IO) { AppUpdateChecker.fetchLatest() }
                }.getOrNull()
                checkingUpdate = false
                when {
                    release == null -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_check_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                    AppUpdateChecker.isNewer(release.version, appVersionName) -> availableUpdate = release
                    else -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_already_latest),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    // Provider / Model 选中状态展示
    val initialProviders = remember { ProviderRepository.cachedProviders() }
    val initialProviderId = remember { RuntimeConfigRepository.cachedSelectedProviderId() }
    val initialModelId = remember { RuntimeConfigRepository.cachedSelectedModelId() }
    val initialStartupMode = remember {
        RuntimeConfigRepository.cachedStartupConversationMode()
            ?: StartupConversationMode.NEW_CONVERSATION
    }
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = initialProviders)
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialProviderId)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialModelId)
    val startupConversationMode by RuntimeConfigRepository.startupConversationModeFlow()
        .collectAsStateWithLifecycle(initialValue = initialStartupMode)
    remember(context.applicationContext) {
        SettingsDataStore.init(context.applicationContext)
        true
    }
    val mindSettings by SettingsDataStore.mindSettingsFlow()
        .collectAsStateWithLifecycle(initialValue = MindSettings())
    val memoryEnabled by SettingsDataStore.memoryEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val mindEntryBadge: String? = when {
        !mindSettings.enabled && !memoryEnabled ->
            stringResource(R.string.mind_settings_summary_disabled)
        mindSettings.enabled && systemStatus.activeFocusCount > 0 ->
            stringResource(R.string.mind_settings_badge_tracking, systemStatus.activeFocusCount)
        else -> null
    }
    val startupConversationModes = StartupConversationMode.entries
    val startupConversationItems = listOf(
        stringResource(R.string.settings_startup_conversation_new),
        stringResource(R.string.settings_startup_conversation_resume),
    )
    val onStartupConversationModeSelect: (Int) -> Unit = { index ->
        startupConversationModes.getOrNull(index)?.let { mode ->
            coroutineScope.launch {
                RuntimeConfigRepository.setStartupConversationMode(mode)
            }
        }
    }
    val selectedProvider = remember(providers, selectedProviderId) {
        providers.find { it.id == selectedProviderId }
    }
    val selectedModel = remember(selectedProvider, selectedModelId) {
        selectedProvider?.models?.find { it.id == selectedModelId }
    }
    val providerSummary = selectedProvider?.let { provider ->
        val providerDisplayName = BuiltinProviders.defaultNameRes(provider.id, provider.name)?.let { stringResource(it) } ?: provider.name
        "$providerDisplayName / ${selectedModel?.displayName ?: stringResource(R.string.settings_model_not_selected)}"
    } ?: stringResource(R.string.settings_not_configured)

    // prefs 绑定到 XposedService：service 到达时切换到 RemotePreferences（跨进程提交到
    // LSPosed 数据库）；未就绪时保持 null，UI 禁止修改。
    var prefs by remember {
        mutableStateOf(Prefs.cachedRemotePreferencesForUi(EtaApp.serviceInstance))
    }
    val agentPrefs = remember { Prefs.localAgentPreferences() }
    val pickerState = remember(providers, selectedProviderId, selectedModelId) {
        AgentModelPickerProjector.project(providers, selectedProviderId, selectedModelId)
    }
    val effectivePrimary = remember(providers, pickerState.selectedModel?.id) {
        providers.enabledModel(pickerState.selectedModel?.id)
    }
    val effectiveCapabilities = remember(effectivePrimary) {
        effectivePrimary?.let { (provider, model) ->
            RuntimeConfigRepository.reasoningCapabilities(provider, model)
        }
    }
    val effortOptions = remember(effectiveCapabilities) {
        effectiveCapabilities?.selectableEfforts.orEmpty()
    }
    val providerDefaultLabel = stringResource(R.string.conversation_title_settings_reasoning_provider_default)
    val levelLabels = reasoningEffortLabelMap()
    val effortLabels = remember(effortOptions, providerDefaultLabel, levelLabels) {
        effortOptions.map { effort ->
            when (effort) {
                ReasoningEffort.DEFAULT -> providerDefaultLabel
                else -> levelLabels[effort] ?: effort.displayName
            }
        }
    }
    var savedDefaultEffort by remember(agentPrefs) {
        mutableStateOf(Prefs.defaultReasoningEffort(agentPrefs))
    }
    DisposableEffect(agentPrefs) {
        val targetPrefs = agentPrefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, key ->
            if (key == Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT) {
                savedDefaultEffort = Prefs.defaultReasoningEffort(changedPrefs)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val effectiveSelectedEffort = remember(effectiveCapabilities, savedDefaultEffort) {
        effectiveCapabilities?.normalize(savedDefaultEffort) ?: ReasoningEffort.DEFAULT
    }
    val selectedEffortIndex = remember(effortOptions, effectiveSelectedEffort) {
        effortOptions.indexOf(effectiveSelectedEffort).takeIf { it >= 0 } ?: 0
    }
    val onDefaultEffortSelect: (Int) -> Unit = { index ->
        val chosen = effortOptions.getOrNull(index)
        val targetPrefs = agentPrefs
        if (chosen != null && targetPrefs != null) {
            if (putStringSync(targetPrefs, Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT, chosen.wireValue)) {
                savedDefaultEffort = chosen
                Prefs.reconcileAgentPreferences(EtaApp.serviceInstance)
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val defaultEffortTitle = stringResource(R.string.settings_default_reasoning_effort)
    val defaultEffortUnsupported = stringResource(R.string.conversation_title_settings_reasoning_unsupported)
    val defaultEffortEnabled = agentPrefs != null && effortOptions.size > 1
    var powerAssistantTarget by remember(prefs) {
        mutableStateOf(prefs?.let(Prefs::powerAssistantTarget) ?: enhancementHistory.powerTarget())
    }
    val openAssistantSettings: () -> Unit = {
        if (!AssistantRoleHelper.openSystemSettings(context)) {
            Toast.makeText(context, context.getString(R.string.settings_open_assistant_failed), Toast.LENGTH_SHORT).show()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val refreshSystemStatuses: () -> Unit = {
        coroutineScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                val activeFocusCount = runCatching {
                    val focusSnap = MindVaultRepository.snapshot(context, MindVolume.FOCUS)
                    MindMarkdownStructuredCodec.parse(focusSnap.content)
                        .findSection(MindMarkdownStructuredCodec.FOCUS_SECTION_ACTIVE)
                        ?.items
                        ?.size
                        ?: 0
                }.getOrDefault(0)
                SettingsSystemStatus(
                    accessibilityGranted = isAgentAccessibilityEnabled(context),
                    accessibilityProtectionEnabled = AccessibilityProtectionClient.isEnabled(context),
                    activeFocusCount = activeFocusCount,
                )
            }
            cachedSettingsSystemStatus = snapshot
            systemStatus = snapshot
        }
    }
    LaunchedEffect(Unit) {
        refreshSystemStatuses()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSystemStatuses()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(prefs) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, key ->
            if (key == Prefs.Keys.POWER_KEY_ASSISTANT_TARGET || key == Prefs.Keys.POWER_KEY_TAKEOVER) {
                powerAssistantTarget = Prefs.powerAssistantTarget(changedPrefs)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    DisposableEffect(Unit) {
        var lastService = EtaApp.serviceInstance
        val initialCached = Prefs.cachedRemotePreferencesForUi(lastService)
        if (initialCached != null) {
            prefs = initialCached
            hasConnectedFramework = true
        }
        val listener = object : EtaApp.ServiceStateListener {
            override fun onServiceStateChanged(service: io.github.libxposed.service.XposedService?) {
                if (service === lastService && prefs != null) return
                lastService = service
                coroutineScope.launch {
                    val resolvedPrefs = withContext(Dispatchers.IO) {
                        Prefs.remotePreferencesForUi(service).also { connected ->
                            if (connected != null) {
                                enhancementHistory.captureConnected(connected)
                            }
                            Prefs.reconcileAgentPreferences(service)
                            RuntimeConfigRepository.ensureDefaults(service)
                        }
                    }
                    prefs = resolvedPrefs
                    if (resolvedPrefs != null) {
                        hasConnectedFramework = true
                    }
                }
            }
        }
        EtaApp.addServiceStateListener(listener, notifyImmediately = initialCached == null)
        onDispose { EtaApp.removeServiceStateListener(listener) }
    }
    val powerAssistantTargets = PowerAssistantTarget.entries
    val powerAssistantItems = powerAssistantTargets.map { target -> target.displayName() }
    val onPowerTargetSelect: (Int) -> Unit = { index ->
        val target = powerAssistantTargets.getOrNull(index)
        val targetPrefs = prefs
        if (target != null && targetPrefs != null) {
            if (putStringSync(
                    prefs = targetPrefs,
                    key = Prefs.Keys.POWER_KEY_ASSISTANT_TARGET,
                    value = target.persistedValue,
                )
            ) {
                powerAssistantTarget = target
                enhancementHistory.recordCommittedTarget(target)
                val autoConfigDefault = Prefs.Keys.BOOLEAN_DEFAULTS
                    .getValue(Prefs.Keys.ASSISTANT_AUTO_CONFIG)
                AssistantControlClient.syncSelection(
                    context = context,
                    target = target,
                    autoConfig = targetPrefs.getBoolean(Prefs.Keys.ASSISTANT_AUTO_CONFIG, autoConfigDefault),
                )
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val onAccessibilityProtectionToggle: (Boolean) -> Unit = { enabled ->
        if (!accessibilityProtectionPending) {
            accessibilityProtectionPending = true
            AccessibilityProtectionClient.setEnabled(
                context = context,
                enabled = enabled,
            ) { result ->
                accessibilityProtectionPending = false
                val updated = systemStatus.copy(
                    accessibilityProtectionEnabled = result.enabled,
                    accessibilityGranted = isAgentAccessibilityEnabled(context),
                )
                cachedSettingsSystemStatus = updated
                systemStatus = updated
                val failureMessage = when (result.status) {
                    AccessibilityProtectionClient.ControlStatus.APPLIED -> null
                    AccessibilityProtectionClient.ControlStatus.UNAVAILABLE ->
                        context.getString(R.string.accessibility_protection_unavailable)
                    AccessibilityProtectionClient.ControlStatus.REJECTED ->
                        context.getString(R.string.accessibility_protection_rejected)
                }
                if (failureMessage != null) {
                    Toast.makeText(
                        context.applicationContext,
                        failureMessage,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.ui_set_up_7debf9),
        onBack = onBack,
        overlay = {
            val activeUpdate = availableUpdate ?: retainedUpdate
            GlassDialog(
                show = availableUpdate != null,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.ui_update_available_title),
                summary = activeUpdate?.let { update ->
                    stringResource(R.string.ui_update_available_message, update.version, appVersionName)
                },
                onDismissRequest = { availableUpdate = null },
                onDismissFinished = { if (availableUpdate == null) retainedUpdate = null },
            ) {
                DialogActions(
                    confirmText = stringResource(R.string.ui_update_go_download),
                    confirmEnabled = activeUpdate != null,
                    onCancel = { availableUpdate = null },
                    onConfirm = {
                        val target = activeUpdate
                        availableUpdate = null
                        if (target != null) openUrl(target.url)
                    },
                )
            }
        },
    ) {
        item(key = "section_agent_title") {
            SmallTitle(stringResource(R.string.settings_llm_providers))
        }
        item(key = "section_agent") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Cloud, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_model_provider_e8c7f5),
                    summary = providerSummary,
                    onClick = { onNavigate(AppRoute.ModelProviders) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ModelProviders),
                )
                if (effortOptions.size > 1) {
                    GlassDropdownPreference(
                        startAction = { SettingsEntryIcon(Icons.Rounded.Psychology, SettingsIconColors.Blue) },
                        title = defaultEffortTitle,
                        items = effortLabels,
                        selectedIndex = selectedEffortIndex,
                        backdrop = currentGlassOverlayBackdrop(),
                        enabled = defaultEffortEnabled,
                        onSelectedIndexChange = onDefaultEffortSelect,
                    )
                } else {
                    BasicComponent(
                        startAction = { SettingsEntryIcon(Icons.Rounded.Psychology, SettingsIconColors.Blue) },
                        title = defaultEffortTitle,
                        summary = defaultEffortUnsupported,
                        enabled = false,
                    )
                }
            }
        }

        item(key = "section_conversation_memory_title") {
            SmallTitle(stringResource(R.string.settings_conversation_memory))
        }
        item(key = "section_conversation_memory") {
            SettingsGroupCard {
                GlassDropdownPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.ChatBubble, SettingsIconColors.Blue) },
                    title = stringResource(R.string.settings_startup_conversation),
                    items = startupConversationItems,
                    selectedIndex = startupConversationModes.indexOf(startupConversationMode).coerceAtLeast(0),
                    backdrop = currentGlassOverlayBackdrop(),
                    onSelectedIndexChange = onStartupConversationModeSelect,
                )
                SwitchPref(
                    icon = Icons.Rounded.Layers,
                    iconTint = SettingsIconColors.Blue,
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_auto_compaction),
                    summary = stringResource(R.string.settings_auto_compaction_summary),
                    key = Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED,
                    history = enhancementHistory,
                )
                SwitchPref(
                    icon = Icons.Rounded.Description,
                    iconTint = SettingsIconColors.Blue,
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_thinking_chinese_title),
                    summary = stringResource(R.string.settings_thinking_chinese_summary),
                    key = Prefs.Keys.AGENT_THINKING_CHINESE_ENABLED,
                    history = enhancementHistory,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.AccountTree, SettingsIconColors.Blue) },
                    title = stringResource(R.string.dual_lane_title),
                    onClick = { onNavigate(AppRoute.DualLaneSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.DualLaneSettings),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.AutoAwesome, SettingsIconColors.Blue) },
                    title = stringResource(R.string.conversation_title_settings_title),
                    onClick = { onNavigate(AppRoute.ConversationTitleSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ConversationTitleSettings),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.AutoMirrored.Rounded.MenuBook, SettingsIconColors.Orange) },
                    title = stringResource(R.string.mind_studio_title),
                    summary = stringResource(R.string.mind_settings_entry_summary),
                    endActions = {
                        if (mindEntryBadge != null) {
                            Text(
                                text = mindEntryBadge,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                        }
                    },
                    onClick = { onNavigate(AppRoute.Memory) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Memory),
                )
            }
        }

        item(key = "section_extensions_title") {
            SmallTitle(stringResource(R.string.settings_extensions))
        }
        item(key = "section_extensions") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.ImportContacts, SettingsIconColors.Green) },
                    title = stringResource(R.string.route_skills),
                    summary = stringResource(R.string.settings_skills_summary),
                    onClick = { onNavigate(AppRoute.Skills) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Skills),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.AccountTree, SettingsIconColors.Blue) },
                    title = stringResource(R.string.route_mcp_servers),
                    summary = stringResource(R.string.settings_mcp_servers_summary),
                    onClick = { onNavigate(AppRoute.McpServers) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.McpServers),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Hub, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_misc_route_subagents),
                    summary = stringResource(R.string.settings_subagents_summary),
                    onClick = { onNavigate(AppRoute.Subagents) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Subagents),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.SportsBar, SettingsIconColors.Orange) },
                    title = stringResource(R.string.conversation_dock_characters),
                    summary = stringResource(R.string.settings_characters_summary),
                    onClick = { onNavigate(AppRoute.Characters) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Characters),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Schedule, SettingsIconColors.Blue) },
                    title = stringResource(R.string.route_scheduled_tasks),
                    onClick = { onNavigate(AppRoute.ScheduledTasks) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ScheduledTasks),
                )
            }
        }

        item(key = "section_tools_title") {
            SmallTitle(stringResource(R.string.ui_tool_a72ef1))
        }
        item(key = "section_tools") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Dashboard, SettingsIconColors.Green) },
                    title = stringResource(R.string.settings_tools_list),
                    onClick = { onNavigate(AppRoute.Tools) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Tools),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.TravelExplore, SettingsIconColors.Blue) },
                    title = stringResource(R.string.web_tools_settings_title),
                    onClick = { onNavigate(AppRoute.WebToolsSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.WebToolsSettings),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Palette, SettingsIconColors.Purple) },
                    title = stringResource(R.string.image_gen_settings_title),
                    onClick = { onNavigate(AppRoute.ImageGenSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.ImageGenSettings),
                )
                SwitchPref(
                    icon = Icons.Rounded.Layers,
                    iconTint = SettingsIconColors.Blue,
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_virtual_display_title),
                    summary = stringResource(R.string.settings_virtual_display_summary),
                    key = Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED,
                    history = enhancementHistory,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Inventory2, SettingsIconColors.Orange) },
                    title = stringResource(R.string.ui_linux_tool_environment_314d22),
                    onClick = { onNavigate(AppRoute.LinuxEnvironment) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.LinuxEnvironment),
                )
            }
        }

        item(key = "section_general_title") {
            SmallTitle(stringResource(R.string.settings_general))
        }
        item(key = "section_general") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Palette, SettingsIconColors.Orange) },
                    title = stringResource(R.string.appearance_title),
                    summary = stringResource(R.string.appearance_summary),
                    onClick = { onNavigate(AppRoute.AppearanceSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.AppearanceSettings),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Mic, SettingsIconColors.Blue) },
                    title = stringResource(R.string.speech_settings_title),
                    onClick = { onNavigate(AppRoute.SpeechSettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.SpeechSettings),
                )
                LanguagePreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Language, SettingsIconColors.Blue) },
                )
                SwitchPref(
                    icon = Icons.Rounded.Smartphone,
                    iconTint = SettingsIconColors.Blue,
                    context = context,
                    prefs = agentPrefs,
                    title = stringResource(R.string.settings_keep_screen_on),
                    key = Prefs.Keys.AGENT_KEEP_SCREEN_ON_ENABLED,
                    history = enhancementHistory,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Description, SettingsIconColors.Blue) },
                    title = stringResource(R.string.data_backup_title),
                    onClick = { onNavigate(AppRoute.DataBackup) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.DataBackup),
                )
            }
        }

        item(key = "section_assistant_takeover_title") {
            SmallTitle(stringResource(R.string.ui_system_assistant_takes_over_f46043))
        }
        item(key = "section_assistant_takeover") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.SupportAgent, SettingsIconColors.Green) },
                    title = stringResource(R.string.ui_eta_system_assistant_003e9b),
                    onClick = openAssistantSettings,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.ChatBubble, SettingsIconColors.Blue) },
                    title = stringResource(R.string.assistant_overlay_settings_title),
                    onClick = { onNavigate(AppRoute.AssistantOverlaySettings) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.AssistantOverlaySettings),
                )
                if (prefs != null || hasConnectedFramework) {
                    GlassDropdownPreference(
                        startAction = { SettingsEntryIcon(Icons.Rounded.PowerSettingsNew, SettingsIconColors.Yellow) },
                        title = stringResource(R.string.ui_long_press_the_power_button_1958d0),
                        items = powerAssistantItems,
                        selectedIndex = powerAssistantTargets.indexOf(powerAssistantTarget),
                        backdrop = currentGlassOverlayBackdrop(),
                        onSelectedIndexChange = onPowerTargetSelect,
                        enabled = prefs != null,
                    )
                    SwitchPref(
                        icon = Icons.Rounded.Settings,
                        iconTint = SettingsIconColors.Green,
                        context = context,
                        prefs = prefs,
                        title = stringResource(R.string.ui_automatically_set_default_assistant_f86963),
                        summary = stringResource(R.string.settings_auto_default_assistant_summary),
                        key = Prefs.Keys.ASSISTANT_AUTO_CONFIG,
                        onCommitted = { autoConfig ->
                            val currentTarget = prefs?.let(Prefs::powerAssistantTarget) ?: powerAssistantTarget
                            AssistantControlClient.syncSelection(
                                context = context,
                                target = currentTarget,
                                autoConfig = autoConfig,
                            )
                        },
                    )
                }
            }
        }

        if (prefs != null || hasConnectedFramework) {
            item(key = "section_circle_to_search_title") {
                SmallTitle(stringResource(R.string.ui_search_in_one_turn_179584))
            }
            item(key = "section_circle_to_search") {
                SettingsGroupCard {
                    SwitchPref(
                        icon = Icons.Rounded.SwipeUp,
                        iconTint = SettingsIconColors.Blue,
                        context = context,
                        prefs = prefs,
                        title = stringResource(R.string.ui_long_press_on_the_gesture_bar_triggers_a_circle_to_s_b80117),
                        key = Prefs.Keys.GESTURE_BAR_CIRCLE_TO_SEARCH,
                    )
                    SwitchPref(
                        icon = Icons.Rounded.TouchApp,
                        iconTint = SettingsIconColors.Blue,
                        context = context,
                        prefs = prefs,
                        title = stringResource(R.string.ui_long_press_with_two_fingers_to_trigger_a_circle_sear_ab597a),
                        key = Prefs.Keys.DOUBLE_FINGER_CIRCLE_TO_SEARCH,
                    )
                }
            }
        }

        item(key = "section_permissions_title") {
            SmallTitle(stringResource(R.string.settings_permissions_enhancements))
        }
        item(key = "section_permissions") {
            SettingsGroupCard {
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Security, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_permission_health_3048bb),
                    onClick = { onNavigate(AppRoute.Permissions) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.Permissions),
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.AccessibilityNew, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_accessibility_enhancement_tools_8fd257),
                    endActions = {
                        val enabled = accessibilityGranted || AgentAccessibilityService.isAvailable()
                        Text(
                            text = stringResource(
                                if (enabled) R.string.status_enabled else R.string.status_disabled,
                            ),
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            color = if (enabled) {
                                MiuixTheme.colorScheme.onSurfaceVariantActions
                            } else {
                                MiuixTheme.colorScheme.primary
                            },
                        )
                    },
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            )
                        }
                    },
                )
                if (prefs != null || hasConnectedFramework) {
                    SwitchPreference(
                        startAction = { SettingsEntryIcon(Icons.Rounded.VerifiedUser, SettingsIconColors.Blue) },
                        title = stringResource(R.string.ui_enforce_accessibility_55e838),
                        summary = stringResource(R.string.settings_enforce_accessibility_summary),
                        checked = accessibilityProtectionEnabled,
                        onCheckedChange = onAccessibilityProtectionToggle,
                        enabled = prefs != null && !accessibilityProtectionPending,
                    )
                }
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Security, SettingsIconColors.Blue) },
                    title = stringResource(R.string.capability_enhancements),
                    onClick = { onNavigate(AppRoute.SystemEnhance) },
                    holdDownState = selectedRoute.matchesSettingsEntry(AppRoute.SystemEnhance),
                )
            }
        }

        item(key = "section_about_title") {
            SmallTitle(stringResource(R.string.ui_about_bed172))
        }
        item(key = "section_about") {
            SettingsGroupCard {
                BasicComponent(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Info, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_about_version_title),
                    summary = appVersionSummary,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.SystemUpdate, SettingsIconColors.Green) },
                    title = stringResource(R.string.ui_about_update_title),
                    summary = if (checkingUpdate) {
                        stringResource(R.string.ui_about_update_checking)
                    } else {
                        null
                    },
                    enabled = !checkingUpdate,
                    onClick = checkForUpdate,
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.BugReport, SettingsIconColors.Orange) },
                    title = stringResource(R.string.ui_about_feedback_title),
                    onClick = { openUrl("https://github.com/Mangi-11/Eta/issues") },
                )
                ArrowPreference(
                    startAction = { SettingsEntryIcon(Icons.Rounded.Code, SettingsIconColors.Blue) },
                    title = stringResource(R.string.ui_about_github_star_title),
                    summary = stringResource(R.string.ui_about_github_star_hint),
                    onClick = { openUrl("https://github.com/Mangi-11/Eta") },
                )
            }
        }
    }
}

private object SettingsIconColors {
    val Blue = Color(0xFF4285F4)
    val Green = StatusSuccess
    val Orange = Color(0xFFFA7B17)
    val Yellow = StatusWarning
    val Purple = Color(0xFF9B51E0)
}

@Composable
private fun SettingsEntryIcon(
    icon: ImageVector,
    tint: Color,
) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = tint,
        )
    }
}

@Composable
private fun SwitchPref(
    context: Context,
    prefs: SharedPreferences?,
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    key: String,
    history: EnhancementSettingsHistory = remember(context.applicationContext) {
        EnhancementSettingsHistory(context)
    },
    onCommitted: ((Boolean) -> Unit)? = null,
) {
    val enabled = prefs != null
    val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: true
    var checked by remember(prefs, key) {
        mutableStateOf(prefs?.getBoolean(key, default) ?: history.checked(key, default))
    }
    DisposableEffect(prefs, key) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, changedKey ->
            if (changedKey == key) {
                checked = changedPrefs.getBoolean(key, default)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val onToggle: (Boolean) -> Unit = { value ->
        val targetPrefs = prefs
        if (targetPrefs != null) {
            if (putBooleanSync(targetPrefs, key, value)) {
                checked = value
                history.recordCommittedBoolean(key, value)
                if (key in Prefs.Keys.LOCAL_AGENT_KEYS) {
                    Prefs.reconcileAgentPreferences(EtaApp.serviceInstance)
                }
                onCommitted?.invoke(value)
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    SwitchPreference(
        title = title,
        summary = summary,
        startAction = if (icon != null) {
            @Composable { SettingsEntryIcon(icon, iconTint) }
        } else {
            null
        },
        checked = checked,
        onCheckedChange = onToggle,
        enabled = enabled,
    )
}

private fun putBooleanSync(
    prefs: SharedPreferences,
    key: String,
    value: Boolean,
): Boolean =
    runCatching { prefs.edit().putBoolean(key, value).commit() }.getOrDefault(false)

private fun putStringSync(
    prefs: SharedPreferences,
    key: String,
    value: String,
): Boolean =
    runCatching { prefs.edit().putString(key, value).commit() }.getOrDefault(false)

@Composable
private fun PowerAssistantTarget.displayName(): String =
    when (this) {
        PowerAssistantTarget.OEM -> stringResource(R.string.power_assistant_system_default)
        PowerAssistantTarget.GEMINI -> "Gemini"
        PowerAssistantTarget.ETA -> "Eta"
    }

private fun isAgentAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(
        context,
        AgentAccessibilityService::class.java,
    ).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}

internal fun AppRoute?.matchesSettingsEntry(entry: AppRoute): Boolean =
    this?.settingsMasterEntry() == entry

private fun AppRoute.settingsMasterEntry(): AppRoute? = when (this) {
    AppRoute.ModelProviders,
    is AppRoute.ModelProviderDetail,
    is AppRoute.ModelProviderNew,
    is AppRoute.ModelEditor,
    AppRoute.CommunityCatalog,
    is AppRoute.CommunityCatalogProvider,
    -> AppRoute.ModelProviders

    AppRoute.ConversationTitleSettings -> AppRoute.ConversationTitleSettings
    AppRoute.DualLaneSettings -> AppRoute.DualLaneSettings
    AppRoute.Memory -> AppRoute.Memory
    AppRoute.Skills -> AppRoute.Skills

    AppRoute.McpServers,
    is AppRoute.McpServerDetail,
    AppRoute.McpServerHost,
    AppRoute.McpServerCalls,
    -> AppRoute.McpServers

    AppRoute.Subagents -> AppRoute.Subagents

    AppRoute.Characters,
    is AppRoute.CharacterDetail,
    is AppRoute.CharacterEditor,
    AppRoute.CharacterPersona,
    is AppRoute.CharacterMemory,
    AppRoute.WorldBooks,
    is AppRoute.WorldBookDetail,
    -> AppRoute.Characters

    AppRoute.ScheduledTasks,
    is AppRoute.ScheduledTaskDetail,
    is AppRoute.ScheduledTaskEditor,
    -> AppRoute.ScheduledTasks

    AppRoute.Tools -> AppRoute.Tools
    AppRoute.WebToolsSettings -> AppRoute.WebToolsSettings

    AppRoute.ImageGenSettings,
    AppRoute.ImageGenGallery,
    -> AppRoute.ImageGenSettings

    AppRoute.LinuxEnvironment,
    AppRoute.LocalMagpie,
    AppRoute.SharedFolders,
    is AppRoute.LinuxFiles,
    -> AppRoute.LinuxEnvironment

    AppRoute.AppearanceSettings -> AppRoute.AppearanceSettings

    AppRoute.SpeechSettings,
    AppRoute.SpeechRecognition,
    AppRoute.SpeechSynthesis,
    AppRoute.SpeechOss,
    -> AppRoute.SpeechSettings

    AppRoute.DataBackup -> AppRoute.DataBackup
    AppRoute.AssistantOverlaySettings -> AppRoute.AssistantOverlaySettings
    AppRoute.Permissions -> AppRoute.Permissions
    AppRoute.SystemEnhance -> AppRoute.SystemEnhance

    AppRoute.Home,
    is AppRoute.Browser,
    AppRoute.Terminal,
    AppRoute.Workspace,
    AppRoute.Settings,
    -> null
}
