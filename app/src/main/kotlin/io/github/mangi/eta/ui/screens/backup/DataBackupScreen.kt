package io.github.mangi.eta.ui.screens.backup

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.core.safeLogType
import io.github.mangi.eta.core.safeStackTrace
import io.github.mangi.eta.data.model.BackupContentOptions
import io.github.mangi.eta.data.repository.backup.EtaBackupSummary
import io.github.mangi.eta.data.repository.backup.WebDavClient
import io.github.mangi.eta.data.repository.backup.WebDavRemoteFile
import io.github.mangi.eta.data.repository.backup.WebDavSettingsRepository
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.SettingsTextField
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DataBackupScreen(
    context: Context,
    onBack: () -> Unit,
    onExport: suspend (OutputStream, BackupContentOptions) -> EtaBackupSummary,
    onImport: suspend (InputStream, BackupContentOptions) -> EtaBackupSummary,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    // 导出与导入共用的内容勾选：默认全选。
    var options by remember { mutableStateOf(BackupContentOptions.ALL) }

    // WebDAV 配置与远端文件浏览状态。
    var webDavConfig by remember { mutableStateOf(WebDavSettingsRepository.load(context)) }
    var webDavPassword by remember { mutableStateOf("") }
    var webDavDirty by remember { mutableStateOf(false) }
    var remoteFiles by remember { mutableStateOf<List<WebDavRemoteFile>?>(null) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var selectedRemoteName by remember { mutableStateOf<String?>(null) }
    var showRemoteImportConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        webDavPassword = WebDavSettingsRepository.password(context)
    }

    fun toast(message: String, long: Boolean = true) {
        Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    fun showFailure(throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        AndroidAgentLogger.error("Agent backup UI failed: type=${throwable.safeLogType()}\n${throwable.safeStackTrace()}")
        toast(throwable.message ?: context.getString(R.string.data_backup_failed))
    }

    fun summaryText(summary: EtaBackupSummary, imported: Boolean): String = context.getString(
        if (imported) R.string.data_backup_imported else R.string.data_backup_exported,
        summary.conversationCount,
        summary.providerCount,
    )

    fun persistWebDavIfNeeded(): Boolean {
        if (!webDavDirty) return true
        return runCatching {
            WebDavSettingsRepository.save(context, webDavConfig, webDavPassword)
            webDavDirty = false
            true
        }.getOrElse { error ->
            showFailure(error)
            false
        }
    }

    fun runWebDavUpload() {
        if (!options.anySelected) {
            toast(context.getString(R.string.backup_err_no_section_selected))
            return
        }
        if (!persistWebDavIfNeeded()) return
        scope.launch {
            busy = true
            try {
                val password = WebDavSettingsRepository.password(context)
                // 先在临时目录导出，再上传，避免直接把不可重放的 HTTP 流截断。
                val temp = File(context.cacheDir, "webdav_export_${System.currentTimeMillis()}.json")
                try {
                    val summary = temp.outputStream().use { onExport(it, options) }
                    val bytes = withContext(Dispatchers.IO) { temp.readBytes() }
                    WebDavClient.upload(webDavConfig, password, webDavFileName(), bytes)
                    toast(context.getString(R.string.webdav_uploaded, summary.conversationCount, summary.providerCount), false)
                } finally {
                    temp.delete()
                }
            } catch (throwable: Throwable) {
                showFailure(throwable)
            } finally {
                busy = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!options.anySelected) {
            toast(context.getString(R.string.backup_err_no_section_selected))
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            busy = true
            try {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error(context.getString(R.string.data_backup_file_open_failed))
                val summary = output.use { onExport(it, options) }
                toast(summaryText(summary, imported = false), false)
            } catch (throwable: Throwable) {
                showFailure(throwable)
            } finally {
                busy = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportDialog = true
        }
    }

    fun runImport(openInput: () -> InputStream, cleanup: () -> Unit) {
        scope.launch {
            busy = true
            try {
                val input = openInput()
                val summary = input.use { onImport(it, options) }
                toast(summaryText(summary, imported = true), false)
            } catch (throwable: Throwable) {
                showFailure(throwable)
            } finally {
                cleanup()
                pendingImportUri = null
                busy = false
            }
        }
    }

    val confirmImportText = if (busy) {
        stringResource(R.string.data_backup_working)
    } else {
        stringResource(R.string.action_import)
    }
    val onDismissImport: () -> Unit = {
        if (!busy) {
            showImportDialog = false
            pendingImportUri = null
        }
    }
    val onConfirmImport: () -> Unit = {
        val uri = pendingImportUri
        if (uri != null && !busy) {
            showImportDialog = false
            runImport(
                openInput = { context.contentResolver.openInputStream(uri) ?: error(context.getString(R.string.data_backup_file_open_failed)) },
                cleanup = {},
            )
        }
    }

    val importSummaryText = stringResource(
        R.string.data_backup_import_selected_summary,
        sectionLabels(options, context),
    )

    ScaffoldPage(
        title = stringResource(R.string.data_backup_title),
        onBack = onBack,
        overlay = {
            GlassDialog(
                show = showImportDialog,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.data_backup_import_confirm_title),
                summary = importSummaryText,
                onDismissRequest = onDismissImport,
            ) {
                DialogActions(
                    confirmText = confirmImportText,
                    destructive = true,
                    cancelEnabled = !busy,
                    confirmEnabled = !busy,
                    onCancel = onDismissImport,
                    onConfirm = onConfirmImport,
                )
            }
            GlassDialog(
                show = showRemoteImportConfirm,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.webdav_restore_confirm_title),
                summary = stringResource(
                    R.string.webdav_restore_confirm_summary,
                    selectedRemoteName.orEmpty(),
                    sectionLabels(options, context),
                ),
                onDismissRequest = { if (!busy) showRemoteImportConfirm = false },
            ) {
                DialogActions(
                    confirmText = confirmImportText,
                    destructive = true,
                    cancelEnabled = !busy,
                    confirmEnabled = !busy,
                    onCancel = { if (!busy) showRemoteImportConfirm = false },
                    onConfirm = {
                        val remote = selectedRemoteName ?: return@DialogActions
                        if (busy) return@DialogActions
                        showRemoteImportConfirm = false
                        scope.launch {
                            busy = true
                            val temp = File(context.cacheDir, "webdav_restore_${System.currentTimeMillis()}.json")
                            try {
                                if (persistWebDavIfNeeded()) {
                                    WebDavClient.downloadToFile(
                                        webDavConfig,
                                        WebDavSettingsRepository.password(context),
                                        remote,
                                        temp,
                                    )
                                    val input = temp.inputStream()
                                    val summary = input.use { onImport(it, options) }
                                    toast(summaryText(summary, imported = true), false)
                                }
                            } catch (throwable: Throwable) {
                                showFailure(throwable)
                            } finally {
                                temp.delete()
                                busy = false
                            }
                        }
                    },
                )
            }
            GlassDialog(
                show = showRemoteDialog,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.webdav_remote_files),
                onDismissRequest = { showRemoteDialog = false },
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    val list = remoteFiles.orEmpty()
                    if (list.isEmpty()) {
                        Text(
                            text = stringResource(R.string.webdav_remote_empty),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                            items(list, key = { it.name }) { file ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = file.name, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurface)
                                        Text(
                                            text = formatSize(file.size),
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        text = stringResource(R.string.action_import),
                                        enabled = !busy,
                                        onClick = {
                                            selectedRemoteName = file.name
                                            showRemoteDialog = false
                                            showRemoteImportConfirm = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                    TextButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = { showRemoteDialog = false },
                        modifier = Modifier.align(Alignment.End).padding(top = 8.dp),
                    )
                }
            }
        },
    ) {
        item(key = "warning") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
            ) {
                BasicComponent(
                    title = stringResource(R.string.data_backup_warning_title),
                    summary = stringResource(R.string.data_backup_warning_summary),
                )
            }
        }

        item(key = "sections") {
            SmallTitle(stringResource(R.string.backup_sections_title))
            Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                SectionToggleRow(stringResource(R.string.backup_section_conversations), stringResource(R.string.backup_section_conversations_summary), options.conversations) { checked ->
                    options = options.copy(conversations = checked)
                }
                SectionToggleRow(stringResource(R.string.backup_section_projects), stringResource(R.string.backup_section_projects_summary), options.projects) { checked ->
                    options = options.copy(projects = checked)
                }
                SectionToggleRow(stringResource(R.string.backup_section_providers), stringResource(R.string.backup_section_providers_summary), options.providers) { checked ->
                    options = options.copy(providers = checked)
                }
                SectionToggleRow(stringResource(R.string.backup_section_memory), stringResource(R.string.backup_section_memory_summary), options.memory) { checked ->
                    options = options.copy(memory = checked)
                }
                SectionToggleRow(stringResource(R.string.backup_section_characters), stringResource(R.string.backup_section_characters_summary), options.characters) { checked ->
                    options = options.copy(characters = checked)
                }
                Text(
                    text = stringResource(R.string.backup_sections_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        item(key = "actions") {
            SmallTitle(stringResource(R.string.data_backup_actions))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                ArrowPreference(
                    title = stringResource(R.string.data_backup_export),
                    summary = if (busy) stringResource(R.string.data_backup_working) else null,
                    enabled = !busy,
                    endActions = {
                        if (busy) {
                            InfiniteProgressIndicator(size = 20.dp)
                        }
                    },
                    onClick = {
                        exportLauncher.launch(defaultBackupFileName())
                    },
                )
                ArrowPreference(
                    title = stringResource(R.string.data_backup_import),
                    enabled = !busy,
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                )
            }
        }

        item(key = "webdav") {
            SmallTitle(stringResource(R.string.webdav_title))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp)) {
                    SettingsTextField(
                        label = stringResource(R.string.webdav_label_url),
                        value = webDavConfig.baseUrl,
                        enabled = !busy,
                    ) { value ->
                        webDavConfig = webDavConfig.copy(baseUrl = value)
                        webDavDirty = true
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsTextField(
                        label = stringResource(R.string.webdav_label_username),
                        value = webDavConfig.username,
                        enabled = !busy,
                    ) { value ->
                        webDavConfig = webDavConfig.copy(username = value)
                        webDavDirty = true
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsTextField(
                        label = stringResource(R.string.webdav_label_password),
                        value = webDavPassword,
                        secret = true,
                        enabled = !busy,
                    ) { value ->
                        webDavPassword = value
                        webDavDirty = true
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsTextField(
                        label = stringResource(R.string.webdav_label_directory),
                        value = webDavConfig.remoteDirectory,
                        enabled = !busy,
                    ) { value ->
                        webDavConfig = webDavConfig.copy(remoteDirectory = value)
                        webDavDirty = true
                    }
                }
                ArrowPreference(
                    title = stringResource(R.string.webdav_save_test),
                    summary = stringResource(R.string.webdav_save_test_summary),
                    enabled = !busy,
                    onClick = {
                        if (!persistWebDavIfNeeded()) return@ArrowPreference
                        scope.launch {
                            busy = true
                            try {
                                WebDavClient.testConnection(webDavConfig, WebDavSettingsRepository.password(context))
                                toast(context.getString(R.string.webdav_test_ok), false)
                            } catch (throwable: Throwable) {
                                showFailure(throwable)
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
                ArrowPreference(
                    title = stringResource(R.string.webdav_backup_now),
                    summary = stringResource(R.string.webdav_backup_now_summary),
                    enabled = !busy,
                    onClick = { runWebDavUpload() },
                )
                ArrowPreference(
                    title = stringResource(R.string.webdav_restore),
                    summary = stringResource(R.string.webdav_restore_summary),
                    enabled = !busy,
                    onClick = {
                        if (!persistWebDavIfNeeded()) return@ArrowPreference
                        scope.launch {
                            busy = true
                            try {
                                val list = WebDavClient.list(webDavConfig, WebDavSettingsRepository.password(context))
                                remoteFiles = list
                                showRemoteDialog = true
                            } catch (throwable: Throwable) {
                                showFailure(throwable)
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionToggleRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        },
        onClick = { onCheckedChange(!checked) },
    )
}

private fun sectionLabels(options: BackupContentOptions, context: Context): String {
    val names = mutableListOf<String>()
    if (options.conversations) names += context.getString(R.string.backup_section_conversations)
    if (options.projects) names += context.getString(R.string.backup_section_projects)
    if (options.providers) names += context.getString(R.string.backup_section_providers)
    if (options.memory) names += context.getString(R.string.backup_section_memory)
    if (options.characters) names += context.getString(R.string.backup_section_characters)
    return names.joinToString("、")
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun defaultBackupFileName(): String =
    "Eta-backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.eta-backup.json"

private fun webDavFileName(): String =
    "Eta-backup-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.json"
