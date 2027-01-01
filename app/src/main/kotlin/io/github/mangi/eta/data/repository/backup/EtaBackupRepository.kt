package io.github.mangi.eta.data.repository.backup

import android.content.Context
import androidx.room.withTransaction
import io.github.mangi.eta.data.db.ConversationContextCheckpointEntity
import io.github.mangi.eta.data.db.ConversationEntity
import io.github.mangi.eta.data.db.ConversationMessageEntity
import io.github.mangi.eta.data.db.ConversationStateEntity
import io.github.mangi.eta.data.db.EtaDatabase
import io.github.mangi.eta.data.db.ProjectEntity
import io.github.mangi.eta.data.db.ProviderEntity
import io.github.mangi.eta.data.db.ProviderModelEntity
import io.github.mangi.eta.data.db.ProviderWithModelsSeed
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.model.BackupContentOptions
import io.github.mangi.eta.data.model.ProviderAuthModes
import io.github.mangi.eta.R
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.core.AppStrings
import io.github.mangi.eta.core.safeLogType
import io.github.mangi.eta.core.safeStackTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import java.io.InputStream
import java.io.OutputStream
import io.github.mangi.eta.data.repository.AgentMemoryRepository
import io.github.mangi.eta.data.repository.CharacterMemoryRepository
import io.github.mangi.eta.data.repository.CharacterRepository
import io.github.mangi.eta.data.repository.ProviderCredentialRepository
import io.github.mangi.eta.data.repository.ProviderRepository

/** Eta 用户数据备份；旧备份没有角色字段时保留设备上的角色库。 */
@Serializable
internal data class EtaBackupDocument(
    val format: String = FORMAT,
    val schemaVersion: Int = SCHEMA_VERSION,
    val exportedAt: Long,
    val providers: List<EtaBackupProvider> = emptyList(),
    val catalogRevision: Int = 0,
    val selectedProviderId: String? = null,
    val selectedModelId: String? = null,
    val conversations: List<ConversationEntity> = emptyList(),
    val messages: List<ConversationMessageEntity> = emptyList(),
    val contextCheckpoints: List<ConversationContextCheckpointEntity> = emptyList(),
    val conversationState: ConversationStateEntity? = null,
    val memoryMd: String = "",
    val roleplay: CharacterBackupData? = null,
    val projects: List<ProjectEntity> = emptyList(),
    /**
     * 本备份实际包含的内容类别（BackupContentOptions.KEY_*）。
     * 旧备份没有此字段时为 null，表示全量备份（保持原有全量替换语义）。
     */
    val sections: List<String>? = null,
) {
    companion object {
        const val FORMAT = "eta-backup"
        // 旧版会把未知原生 Provider 当作 OpenAI-compatible，必须通过备份版本阻止错误恢复。
        const val SCHEMA_VERSION = 4
    }
}

@Serializable
internal data class EtaBackupProvider(
    val provider: ProviderEntity,
    val models: List<ProviderModelEntity> = emptyList(),
)

internal data class EtaBackupSummary(
    val providerCount: Int,
    val modelCount: Int,
    val conversationCount: Int,
    val messageCount: Int,
    val memoryBytes: Int,
    val characterCount: Int = 0,
    val projectCount: Int = 0,
    /** 本次导出/导入实际涉及的内容类别（用于确认弹窗提示）。 */
    val includedSections: List<String> = BackupContentOptions.toWire(BackupContentOptions.ALL).toList(),
)

internal class EtaBackupException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

internal object EtaBackupRepository {
    private const val EXPORT_PAGE_SIZE = 64

    suspend fun export(
        context: Context,
        output: OutputStream,
        options: BackupContentOptions = BackupContentOptions.ALL,
    ): EtaBackupSummary = withContext(Dispatchers.IO) {
        if (!options.anySelected) {
            throw EtaBackupException(
                AppStrings.get(R.string.backup_err_no_section_selected, "请至少选择一项备份内容"),
            )
        }
        var phase = "prepare_export"
        try {
            val appContext = context.applicationContext
            CharacterRepository.initialize(appContext)
            val database = EtaDatabase.get(appContext)
            val settings = SettingsDataStore.settings()
            val catalogRevision = SettingsDataStore.officialModelCatalogRevision()
            val sections = BackupContentOptions.toWire(options).sorted()
            EtaBackupJsonStreams.export(appContext, output, onPhase = { phase = it }) { writer ->
                database.withTransaction {
                    val dao = database.conversationDao()
                    val providers = if (options.providers) {
                        database.providerDao().providers().map {
                            EtaBackupProvider(it.provider.withoutOAuthSecrets(), it.models)
                        }
                    } else {
                        emptyList()
                    }
                    val memory = if (options.memory) AgentMemoryRepository.snapshot().content else ""
                    val projects = if (options.projects) database.projectDao().projects() else emptyList()
                    writer.value("format", String.serializer(), EtaBackupDocument.FORMAT)
                    writer.value("schemaVersion", Int.serializer(), EtaBackupDocument.SCHEMA_VERSION)
                    writer.value("exportedAt", Long.serializer(), System.currentTimeMillis())
                    writer.value("sections", ListSerializer(String.serializer()), sections)
                    writer.value("providers", ListSerializer(EtaBackupProvider.serializer()), providers)
                    writer.value("catalogRevision", Int.serializer(), catalogRevision)
                    writer.value("selectedProviderId", String.serializer().nullable, if (options.providers) settings.selectedProviderId else null)
                    writer.value("selectedModelId", String.serializer().nullable, if (options.providers) settings.selectedModelId else null)
                    writer.value("conversationState", ConversationStateEntity.serializer().nullable, if (options.conversations) dao.state() else null)
                    writer.value("memoryMd", String.serializer(), memory)
                    writer.value("projects", ListSerializer(ProjectEntity.serializer()), projects)
                    val boundAvatars = linkedMapOf<String, String?>()
                    var conversationCount = 0
                    var messageCount = 0
                    phase = "export_conversations"
                    writer.beginArray(EtaBackupJsonStreams.CONVERSATIONS)
                    if (options.conversations) {
                        exportRows({ dao.conversationEntityRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                            val row = dao.restoreConversation(raw)
                            writer.record(ConversationEntity.serializer(), row)
                            CharacterBackupTransfer.avatarReference(row)?.let { (id, avatar) ->
                                if (id !in boundAvatars) boundAvatars[id] = avatar
                            }
                            conversationCount++
                        }
                    }
                    writer.endArray()
                    phase = "export_messages"
                    writer.beginArray(EtaBackupJsonStreams.MESSAGES)
                    if (options.conversations) {
                        exportRows({ dao.allMessageRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                            writer.record(ConversationMessageEntity.serializer(), dao.restoreMessage(raw))
                            messageCount++
                        }
                    }
                    writer.endArray()
                    phase = "export_checkpoints"
                    writer.beginArray(EtaBackupJsonStreams.CHECKPOINTS)
                    if (options.conversations) {
                        exportRows({ dao.contextCheckpointRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                            writer.record(ConversationContextCheckpointEntity.serializer(), dao.restoreCheckpoint(raw))
                        }
                    }
                    writer.endArray()
                    phase = "export_roleplay"
                    val roleplay = if (options.characters) {
                        CharacterBackupTransfer.snapshot(appContext, boundAvatars)
                    } else {
                        null
                    }
                    writer.value("roleplay", CharacterBackupData.serializer().nullable, roleplay)
                    EtaBackupSummary(providers.size, providers.sumOf { it.models.size }, conversationCount,
                        messageCount, memory.toByteArray(Charsets.UTF_8).size, roleplay?.characters?.size ?: 0, projects.size, sections)
                }
            }
        } catch (failure: Throwable) {
            logFailure("export", phase, failure)
            throw failure
        }
    }

    suspend fun import(
        context: Context,
        input: InputStream,
        onCommitted: () -> Unit = {},
        forgetCredentials: (String) -> Unit = ProviderCredentialRepository::forget,
        selected: BackupContentOptions = BackupContentOptions.ALL,
    ): EtaBackupSummary = withContext(Dispatchers.IO) {
        var phase = "stage_import"
        try {
            val appContext = context.applicationContext
            EtaBackupJsonStreams.stage(appContext, input) { phase = it }.use { staged ->
                phase = "validate_import"
                val summary = EtaBackupValidation.validate(staged)
                val document = staged.header
                val target = resolveTargetSections(document.sections, selected)
                if (target == null) {
                    throw EtaBackupException(
                        AppStrings.get(R.string.backup_err_no_section_overlap, "备份内容与勾选的恢复项目没有交集"),
                    )
                }
                val restoreConversations = target.conversations
                val restoreProjects = target.projects
                val restoreProviders = target.providers
                val restoreMemory = target.memory
                val restoreCharacters = target.characters
                val database = EtaDatabase.get(appContext)
                val previousMemory = if (restoreMemory) AgentMemoryRepository.snapshot().content else ""
                val previousRoleMemories = if (restoreCharacters) {
                    document.roleplay?.assets.orEmpty().associate {
                        it.characterId to CharacterMemoryRepository.snapshot(appContext, it.characterId).content
                    }
                } else {
                    emptyMap()
                }
                phase = "restore_assets"
                val avatarPaths = if (restoreCharacters) {
                    document.roleplay?.let { CharacterBackupTransfer.restoreAssets(appContext, it) }.orEmpty()
                } else {
                    emptyMap()
                }
                val cancellation = currentCoroutineContext()
                val oauthProviders = if (restoreProviders) {
                    document.providers.map { it.provider }.filter { ProviderAuthModes.isOAuth(it.authMode) }
                } else {
                    emptyList()
                }
                val credentialIds = if (restoreProviders) {
                    document.providers.mapTo(linkedSetOf()) { it.provider.id }
                } else {
                    linkedSetOf()
                }
                // 显式检查原任务取消，使 Room 提交到凭据清理之间不留下被取消打断的空隙。
                withContext(NonCancellable) {
                    var memoryWriteStarted = false
                    try {
                        database.withTransaction {
                            cancellation.ensureActive()
                            if (restoreProviders) {
                                phase = "restore_providers"
                                credentialIds += database.providerDao().providers().map { it.provider.id }
                                database.providerDao().replaceAll(document.providers.map {
                                    ProviderWithModelsSeed(it.provider.awaitingCredentialCleanup(), it.models)
                                })
                            }
                            val dao = database.conversationDao()
                            val projectDao = database.projectDao()
                            // 项目恢复放在会话恢复之前：新恢复的会话要用项目 ID 关联。
                            // 若只恢复项目而不恢复会话，会话仍指向旧 project_id；先把仍存在的项目保留或清空受影响引用。
                            if (restoreProjects) {
                                phase = "restore_projects"
                                if (restoreConversations) {
                                    projectDao.deleteAll()
                                } else {
                                    projectDao.projects().forEach { existing ->
                                        if (document.projects.none { it.id == existing.id }) {
                                            projectDao.deleteAndDetach(existing.id)
                                        }
                                    }
                                }
                                document.projects.forEach { project -> projectDao.upsert(project) }
                            }
                            if (restoreConversations) {
                                phase = "clear_conversations"
                                dao.deleteMessages()
                                dao.deleteContextCheckpoints()
                                dao.deleteConversations()
                                dao.deleteState()
                            }
                            val validProjectIds = if (restoreProjects) {
                                document.projects.mapTo(mutableSetOf()) { it.id }
                            } else {
                                projectDao.projects().mapTo(mutableSetOf()) { it.id }
                            }
                            val effectiveAvatarPaths = if (restoreCharacters) {
                                avatarPaths
                            } else {
                                avatarPaths + existingAvatarPaths(appContext)
                            }
                            if (restoreConversations) {
                                phase = "restore_conversations"
                                staged.conversations { row ->
                                    cancellation.ensureActive()
                                    val normalized = if (row.projectId != null && row.projectId !in validProjectIds) {
                                        row.copy(projectId = null)
                                    } else {
                                        row
                                    }
                                    dao.insertConversations(listOf(CharacterBackupTransfer.remapConversation(normalized, effectiveAvatarPaths)))
                                }
                                phase = "restore_messages"
                                staged.messages {
                                    cancellation.ensureActive()
                                    dao.insertMessages(listOf(it))
                                }
                                phase = "restore_checkpoints"
                                staged.checkpoints {
                                    cancellation.ensureActive()
                                    dao.insertContextCheckpoints(listOf(it))
                                }
                                document.conversationState?.let { dao.insertState(it) }
                                phase = "fast_forward_mind_watermarks"
                                database.mindDao().fastForwardRestoredConversations(System.currentTimeMillis())
                            }
                            if (restoreCharacters) {
                                phase = "restore_roleplay"
                                document.roleplay?.let { roleplay ->
                                    database.characterDao().replaceAll(
                                        roleplay.characters.map { it.copy(avatarPath = avatarPaths[it.id]) }, roleplay.persona,
                                    )
                                }
                            }
                            if (restoreMemory) {
                                phase = "restore_memory"
                                cancellation.ensureActive()
                                memoryWriteStarted = true
                                AgentMemoryRepository.replaceAll(document.memoryMd)
                            }
                            if (restoreCharacters) {
                                document.roleplay?.let { CharacterBackupTransfer.restoreMemories(appContext, it) }
                            }
                            cancellation.ensureActive()
                        }
                    } catch (failure: Throwable) {
                        if (memoryWriteStarted) {
                            try { AgentMemoryRepository.replaceAll(previousMemory) } catch (restoreFailure: Throwable) {
                                failure.addSuppressed(restoreFailure)
                            }
                            previousRoleMemories.forEach { (id, content) ->
                                try { CharacterMemoryRepository.replaceAll(appContext, id, content) } catch (restoreFailure: Throwable) {
                                    failure.addSuppressed(restoreFailure)
                                }
                            }
                        }
                        CharacterBackupTransfer.discardAssets(avatarPaths, failure)
                        throw failure
                    }
                    onCommitted()
                    if (restoreProviders) {
                        try {
                            phase = "clear_provider_credentials"
                            credentialIds.forEach(forgetCredentials)
                            phase = "activate_provider_connections"
                            database.withTransaction {
                                oauthProviders.forEach { provider ->
                                    check(database.providerDao().activateRestoredOAuthProvider(
                                        provider.id, provider.authMode, provider.isEnabled,
                                    ) == 1)
                                }
                            }
                        } catch (failure: Exception) {
                            throw IllegalStateException(
                                AppStrings.get(
                                    R.string.backup_err_import_oauth_cleanup_incomplete,
                                    "数据已导入，但订阅登录清理未完成。订阅连接保持停用，请重新选择登录方式并登录。",
                                ),
                                failure,
                            )
                        }
                        try {
                            phase = "restore_settings"
                            SettingsDataStore.setSelection(document.selectedProviderId, document.selectedModelId)
                            SettingsDataStore.setOfficialModelCatalogRevision(document.catalogRevision)
                            ProviderRepository.ensureBuiltInsMerged()
                            ProviderRepository.repairSelection()
                        } catch (failure: Exception) {
                            throw IllegalStateException(
                                AppStrings.get(
                                    R.string.backup_err_import_default_model_incomplete,
                                    "数据已导入，但默认模型设置未完全恢复，请重新选择服务商和模型。",
                                ),
                                failure,
                            )
                        }
                    }
                }
                summary.copy(includedSections = BackupContentOptions.toWire(target).sorted())
            }
        } catch (failure: Throwable) {
            logFailure("import", phase, failure)
            throw failure
        }
    }

    suspend fun inspect(context: Context, input: InputStream): EtaBackupSummary = withContext(Dispatchers.IO) {
        EtaBackupJsonStreams.stage(context.applicationContext, input).use { staged ->
            val summary = EtaBackupValidation.validate(staged)
            val sections = staged.header.sections
                ?: BackupContentOptions.toWire(BackupContentOptions.ALL).toList()
            summary.copy(includedSections = sections)
        }
    }

    /**
     * 决定本次恢复哪几类：
     * - 文件里的 sections 为该备份包含的类别（旧备份 sections == null 视为全含）；
     * - 与用户勾选的 selected 取交集；文件里根本没有的类别不会因为用户勾选就清空本机数据。
     */
    private fun resolveTargetSections(fileSections: List<String>?, selected: BackupContentOptions): BackupContentOptions? {
        val fileOptions = if (fileSections == null) {
            BackupContentOptions.ALL
        } else {
            val known = fileSections.toSet()
            // 老版本自定义文件若没有写 sections，回退按非空字段判断（conversations 数组已在 stage 中解析，这里只做保守判断）。
            BackupContentOptions.fromWire(known)
        }
        return BackupContentOptions(
            conversations = fileOptions.conversations && selected.conversations,
            projects = fileOptions.projects && selected.projects,
            providers = fileOptions.providers && selected.providers,
            memory = fileOptions.memory && selected.memory,
            characters = fileOptions.characters && selected.characters,
        ).takeIf { it.anySelected }
    }

    private suspend fun existingAvatarPaths(context: Context): Map<String, String> {
        val dao = EtaDatabase.get(context).characterDao()
        return dao.characters().mapNotNull { row -> row.avatarPath?.let { row.id to it } }.toMap()
    }

    private suspend fun <T> exportRows(load: suspend (Int) -> List<T>, write: suspend (T) -> Unit) {
        var offset = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = load(offset)
            for (row in page) {
                currentCoroutineContext().ensureActive()
                write(row)
            }
            if (page.size < EXPORT_PAGE_SIZE) return
            offset += page.size
        }
    }

    private fun ProviderEntity.withoutOAuthSecrets(): ProviderEntity =
        if (authMode == ProviderAuthModes.API_KEY) this else copy(apiKey = "")

    private fun ProviderEntity.awaitingCredentialCleanup(): ProviderEntity =
        if (ProviderAuthModes.isOAuth(authMode)) {
            // 即使提交后进程中断，导入的相同 ID 也不能接上设备中尚未清除的旧授权。
            copy(authMode = ProviderAuthModes.API_KEY, apiKey = "", isEnabled = false)
        } else withoutOAuthSecrets()

    private fun logFailure(operation: String, phase: String, failure: Throwable) {
        if (failure is CancellationException) return
        AndroidAgentLogger.error("Agent backup failed: operation=$operation phase=$phase " +
            "type=${failure.safeLogType()}\n${failure.safeStackTrace()}")
    }
}
