package io.github.mangi.eta.data.db

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        AgentTextChunkEntity::class,
        ConversationEntity::class,
        ConversationGroupEntity::class,
        ConversationContextCheckpointEntity::class,
        ConversationMessageEntity::class,
        ConversationStateEntity::class,
        ProviderEntity::class,
        ProviderModelEntity::class,
        RuntimeResultEntity::class,
        RuntimeArchiveRunEntity::class,
        RuntimeArchiveEventEntity::class,
        RuntimeInFlightRunEntity::class,
        RuntimeInFlightEventEntity::class,
        SkillRegistryEntity::class,
        McpServerEntity::class,
        CharacterEntity::class,
        UserPersonaEntity::class,
        ScheduledTaskEntity::class,
        ScheduledTaskRunEntity::class,
    ],
    version = 40,
    exportSchema = false,
)
internal abstract class EtaDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun providerDao(): ProviderDao
    abstract fun runtimeRunDao(): RuntimeRunDao
    abstract fun skillDao(): SkillDao
    abstract fun mcpServerDao(): McpServerDao
    abstract fun characterDao(): CharacterDao
    abstract fun scheduledTaskDao(): ScheduledTaskDao

    companion object {
        @Volatile
        private var instance: EtaDatabase? = null

        fun get(context: Context): EtaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EtaDatabase::class.java,
                    "eta.db",
                )
                    .addMigrations(
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24,
                        MIGRATION_24_25,
                        MIGRATION_25_26,
                        MIGRATION_26_27,
                        MIGRATION_27_28,
                        MIGRATION_28_29,
                        MIGRATION_29_30,
                        MIGRATION_30_31,
                        MIGRATION_31_32,
                        MIGRATION_32_33,
                        MIGRATION_33_34,
                        MIGRATION_34_35,
                        MIGRATION_35_36,
                        MIGRATION_36_37,
                        MIGRATION_37_38,
                        MIGRATION_38_39,
                        MIGRATION_39_40,
                    )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) { createTextChunkCleanup(db) }
                        override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) { createTextChunkCleanup(db) }
                    })
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }

        @VisibleForTesting
        internal fun closeForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        internal val MIGRATION_19_20 = Migration(19, 20) { database ->
            database.execSQL("ALTER TABLE conversation_context_checkpoints ADD COLUMN journal_json TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE runtime_inflight_runs ADD COLUMN transcript_json TEXT NOT NULL DEFAULT '[]'")
            database.execSQL("CREATE TABLE IF NOT EXISTS agent_text_chunks (" +
                "owner_table TEXT NOT NULL, owner_id TEXT NOT NULL, field TEXT NOT NULL, " +
                "chunk_index INTEGER NOT NULL, content TEXT NOT NULL, " +
                "PRIMARY KEY(owner_table, owner_id, field, chunk_index))")
            database.execSQL("UPDATE conversation_context_checkpoints SET journal_json = history_json")
            HistoryPayloadMigration.migrate(database)
            createTextChunkCleanup(database)
        }

        internal val MIGRATION_20_21 = Migration(20, 21) { database ->
            database.execSQL("ALTER TABLE conversations ADD COLUMN roleplay_json TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE conversations ADD COLUMN revisions_json TEXT NOT NULL DEFAULT ''")
            listOf("runtime_results", "runtime_archive_runs", "runtime_inflight_runs").forEach { table ->
                database.execSQL("ALTER TABLE $table ADD COLUMN rewrite_target_message_id TEXT")
            }
            database.execSQL("CREATE TABLE IF NOT EXISTS roleplay_characters (" +
                "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, card_json TEXT NOT NULL, " +
                "avatar_path TEXT, archived INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            database.execSQL("CREATE TABLE IF NOT EXISTS roleplay_user_persona (" +
                "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT NOT NULL)")
            createTextChunkCleanup(database)
        }

        internal val MIGRATION_21_22 = Migration(21, 22) { database ->
            database.execSQL("ALTER TABLE conversations ADD COLUMN model_id TEXT")
        }

        internal val MIGRATION_22_23 = Migration(22, 23) { database ->
            database.execSQL("ALTER TABLE model_providers ADD COLUMN auth_mode TEXT NOT NULL DEFAULT 'api_key'")
        }

        internal val MIGRATION_23_24 = Migration(23, 24) { database ->
            database.execSQL("ALTER TABLE conversations ADD COLUMN is_pinned INTEGER NOT NULL DEFAULT 0")
        }

        internal val MIGRATION_24_25 = Migration(24, 25) { database ->
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN step_count INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN llm_ms INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN tool_ms INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN ttft_ms INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN ttft_steps INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN decode_ms INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN decode_tokens INTEGER")
        }

        internal val MIGRATION_25_26 = Migration(25, 26) { database ->
            // 会话分组：collections 与父子关系。
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `conversation_groups` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`sort_order` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_conversation_groups_sort_order` " +
                    "ON `conversation_groups` (`sort_order`)"
            )
            database.execSQL("ALTER TABLE conversations ADD COLUMN parent_conversation_id TEXT")
            database.execSQL("ALTER TABLE conversations ADD COLUMN group_id TEXT")
        }

        internal val MIGRATION_26_27 = Migration(26, 27) { database ->
            // 模型级输出上限：远端值 + 用户覆盖值，两条都允许为空。
            database.execSQL("ALTER TABLE provider_models ADD COLUMN max_output_tokens INTEGER")
            database.execSQL("ALTER TABLE provider_models ADD COLUMN max_output_tokens_override INTEGER")
            // 缓存用量与压缩归档标识：区分缓存写入与未命中，便于压缩回本诊断。
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN cache_write_tokens INTEGER")
            database.execSQL("ALTER TABLE conversation_messages ADD COLUMN compaction_archive_id TEXT")
        }

        internal val MIGRATION_27_28 = Migration(27, 28) { database ->
            // 生图模型：能力位（远端值 + 用户覆盖）+ 接口地址覆盖 + 默认尺寸与格式。
            database.execSQL("ALTER TABLE provider_models ADD COLUMN image_generation INTEGER")
            database.execSQL("ALTER TABLE provider_models ADD COLUMN image_generation_override INTEGER")
            database.execSQL("ALTER TABLE provider_models ADD COLUMN image_endpoint TEXT")
            database.execSQL("ALTER TABLE provider_models ADD COLUMN default_image_size TEXT")
            database.execSQL("ALTER TABLE provider_models ADD COLUMN default_image_format TEXT")
        }

        /**
         * 合并上游 3.4.3 时，缓存用量与压缩归档两列被放进了 26_27，
         * 但本分支的 25_26 走的是会话分组，因此从旧库升上来的设备从未拿到这两列。
         *
         * 但另一面，已实体类声明这两列后新建的库（比如清除数据后重开）
         * 按实体 schema 建表，本就带着它们；再次 ALTER 会报
         * duplicate column name 而崩溃。两种来源都要能过，因此逐列先检查。
         */
        internal val MIGRATION_31_32 = Migration(31, 32) { database ->
            // 分组说明与项目指令的入口已移除，这里是闲置列。
            // SQLite 3.35+ 才支持 DROP COLUMN；不支持时保留列也不影响读写，因此两种情况都不中断迁移。
            runCatching { database.execSQL("ALTER TABLE conversation_groups DROP COLUMN description") }
            runCatching { database.execSQL("ALTER TABLE conversation_groups DROP COLUMN instructions") }
        }

        /** 选项按钮改由 present_options 工具写入，消息需要自带字段。 */
        internal val MIGRATION_34_35 = Migration(34, 35) { database ->
            database.addColumnIfMissing("conversation_messages", "options_json", "TEXT NOT NULL DEFAULT ''")
        }

        /** 定时任务：任务表与运行记录表。 */
        internal val MIGRATION_36_37 = Migration(36, 37) { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS scheduled_tasks (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "name TEXT NOT NULL, " +
                    "prompt TEXT NOT NULL, " +
                    "enabled INTEGER NOT NULL, " +
                    "trigger_kind TEXT NOT NULL, " +
                    "schedule_json TEXT NOT NULL, " +
                    "misfire_policy TEXT NOT NULL, " +
                    "misfire_window_minutes INTEGER NOT NULL, " +
                    "quiet_hours_json TEXT NOT NULL, " +
                    "delivery_mode TEXT NOT NULL, " +
                    "session_mode TEXT NOT NULL, " +
                    "dedicated_conversation_key TEXT, " +
                    "model_id TEXT, " +
                    "reasoning_effort TEXT, " +
                    "capabilities_json TEXT NOT NULL, " +
                    "timeout_seconds INTEGER NOT NULL, " +
                    "memo TEXT NOT NULL, " +
                    "memo_updated_at INTEGER NOT NULL, " +
                    "next_run_at INTEGER, " +
                    "last_run_at INTEGER, " +
                    "last_status TEXT, " +
                    "last_summary TEXT NOT NULL, " +
                    "consecutive_failures INTEGER NOT NULL, " +
                    "auto_disabled_reason TEXT, " +
                    "created_at INTEGER NOT NULL, " +
                    "updated_at INTEGER NOT NULL, " +
                    "show_running_notification INTEGER NOT NULL DEFAULT 0)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_scheduled_tasks_enabled_next_run_at " +
                    "ON scheduled_tasks (enabled, next_run_at)"
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS scheduled_task_runs (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "task_id TEXT NOT NULL, " +
                    "trigger_source TEXT NOT NULL, " +
                    "scheduled_for_at INTEGER, " +
                    "started_at INTEGER NOT NULL, " +
                    "finished_at INTEGER, " +
                    "status TEXT NOT NULL, " +
                    "summary TEXT NOT NULL, " +
                    "notified INTEGER NOT NULL, " +
                    "archive_conversation_key TEXT, " +
                    "model_label TEXT NOT NULL, " +
                    "FOREIGN KEY(task_id) REFERENCES scheduled_tasks(id) ON DELETE CASCADE)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_scheduled_task_runs_task_id_started_at " +
                    "ON scheduled_task_runs (task_id, started_at)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_scheduled_task_runs_status " +
                    "ON scheduled_task_runs (status)"
            )
        }

        /** 待办清单整块下线：连表带数据一起清掉。 */
        internal val MIGRATION_37_38 = Migration(37, 38) { database ->
            database.execSQL("DROP TABLE IF EXISTS `conversation_todos`")
        }

        /** 消息写入时间：用于用量统计的时间筛选；旧消息留空，只计入「全部」。 */
        internal val MIGRATION_38_39 = Migration(38, 39) { database ->
            database.addColumnIfMissing("conversation_messages", "created_at", "INTEGER")
        }

        /** 会话归档时间；null 表示未归档。 */
        internal val MIGRATION_39_40 = Migration(39, 40) { database ->
            database.addColumnIfMissing("conversations", "archived_at", "INTEGER")
        }

        /** 模型计费单价：按模型存 JSON，'null' 表示未配置。 */
        internal val MIGRATION_35_36 = Migration(35, 36) { database ->
            database.addColumnIfMissing("provider_models", "pricing_json", "TEXT NOT NULL DEFAULT 'null'")
        }

        /** 项目资料表随「项目详情页」方向一起移除，把升级设备上的空表清掉。 */
        internal val MIGRATION_32_33 = Migration(32, 33) { database ->
            database.execSQL("DROP TABLE IF EXISTS `conversation_group_files`")
        }

        /** 待办清单（按会话归属）。 */
        internal val MIGRATION_33_34 = Migration(33, 34) { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `conversation_todos` (" +
                    "`id` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`detail` TEXT NOT NULL DEFAULT '', " +
                    "`status` TEXT NOT NULL, " +
                    "`conversation_id` TEXT NOT NULL DEFAULT '', " +
                    "`conversation_name` TEXT NOT NULL DEFAULT '', " +
                    "`source_message_id` TEXT NOT NULL DEFAULT '', " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`completed_at` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`))"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_conversation_todos_status_created_at` " +
                    "ON `conversation_todos` (`status`, `created_at`)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_conversation_todos_conversation_id` " +
                    "ON `conversation_todos` (`conversation_id`)"
            )
        }

        internal val MIGRATION_30_31 = Migration(30, 31) { database ->
            // 项目化分组：补说明与项目级指令，并新增项目共享资料表。
            database.addColumnIfMissing("conversation_groups", "description", "TEXT NOT NULL DEFAULT ''")
            database.addColumnIfMissing("conversation_groups", "instructions", "TEXT NOT NULL DEFAULT ''")
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `conversation_group_files` (" +
                    "`id` TEXT NOT NULL, `group_id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`mime` TEXT NOT NULL DEFAULT '', `path` TEXT NOT NULL, " +
                    "`size_bytes` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`group_id`) REFERENCES `conversation_groups`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_conversation_group_files_group_id` " +
                    "ON `conversation_group_files` (`group_id`)"
            )
        }

        internal val MIGRATION_29_30 = Migration(29, 30) { database ->
            database.addColumnIfMissing("conversation_messages", "cache_write_tokens", "INTEGER")
            database.addColumnIfMissing("conversation_messages", "compaction_archive_id", "TEXT")
        }

        /** 列已存在时跳过，让迁移对新建库与旧库都幂等。 */
        private fun androidx.sqlite.db.SupportSQLiteDatabase.addColumnIfMissing(
            table: String,
            column: String,
            type: String,
        ) {
            val exists = query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                var found = false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex).equals(column, ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }
            if (!exists) execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $type")
        }

        internal val MIGRATION_28_29 = Migration(28, 29) { database ->
            // 生图专用供应商标记：拉取模型时只保留生图模型。
            database.execSQL("ALTER TABLE model_providers ADD COLUMN image_only INTEGER NOT NULL DEFAULT 0")
        }

        private fun createTextChunkCleanup(database: androidx.sqlite.db.SupportSQLiteDatabase) {
            mapOf("runtime_results" to "run_id", "runtime_archive_runs" to "archive_run_id",
                "runtime_inflight_runs" to "run_id", "conversation_context_checkpoints" to "conversation_id",
                "conversation_messages" to "id", "conversations" to "id")
                .plus(if (database.version >= 21 || database.query(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'roleplay_characters'"
                ).use { it.moveToFirst() }) mapOf("roleplay_characters" to "id", "roleplay_user_persona" to "id") else emptyMap())
                .forEach { (table, key) ->
                    database.execSQL("CREATE TRIGGER IF NOT EXISTS ${table}_text_cleanup AFTER DELETE ON $table " +
                        "BEGIN DELETE FROM agent_text_chunks WHERE owner_table = '$table' AND owner_id = OLD.$key; END")
                }
        }

        internal val MIGRATION_18_19 = Migration(18, 19) { database ->
            listOf("runtime_results", "runtime_archive_runs", "runtime_inflight_runs").forEach { table ->
                database.execSQL("ALTER TABLE $table ADD COLUMN context_snapshot_json TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE $table ADD COLUMN operation TEXT NOT NULL DEFAULT 'chat'")
            }
        }

        internal val MIGRATION_6_7 = Migration(6, 7) { database ->
            database.execSQL(
                "ALTER TABLE runtime_results ADD COLUMN transcript_json TEXT NOT NULL DEFAULT '[]'"
            )
            database.execSQL(
                "ALTER TABLE runtime_archive_runs ADD COLUMN transcript_json TEXT NOT NULL DEFAULT '[]'"
            )
        }

        internal val MIGRATION_16_17 = Migration(16, 17) { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS mcp_servers (" +
                    "id TEXT NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "url TEXT NOT NULL, " +
                    "enabled INTEGER NOT NULL, " +
                    "protocol_mode TEXT NOT NULL, " +
                    "authorization_type TEXT NOT NULL, " +
                    "tools_json TEXT NOT NULL, " +
                    "enabled_tool_names_json TEXT NOT NULL, " +
                    "created_at INTEGER NOT NULL, " +
                    "sort_order INTEGER NOT NULL, " +
                    "last_refreshed_at INTEGER, " +
                    "last_protocol_version TEXT, " +
                    "PRIMARY KEY(id))"
            )
        }

        internal val MIGRATION_17_18 = Migration(17, 18) { database ->
            database.execSQL("ALTER TABLE mcp_servers ADD COLUMN tools_expire_at INTEGER")
        }

        internal val MIGRATION_7_8 = Migration(7, 8) { database ->
            database.execSQL(
                "ALTER TABLE conversations ADD COLUMN " +
                    "applied_runtime_run_ids_json TEXT NOT NULL DEFAULT '[]'"
            )
        }

        internal val MIGRATION_8_9 = Migration(8, 9) { database ->
            database.execSQL(
                "ALTER TABLE provider_models ADD COLUMN source TEXT NOT NULL DEFAULT 'manual'"
            )
            database.execSQL(
                "UPDATE provider_models SET source = 'catalog' WHERE is_built_in = 1"
            )
            // 旧版“添加自定义模型”会在打开编辑框时提前落下一条空记录。
            database.execSQL("DELETE FROM provider_models WHERE TRIM(model_id) = ''")
            // 只清理由旧版“新建对话”产生、且用户从未真正使用或命名过的占位记录。
            database.execSQL(
                "DELETE FROM conversations " +
                    "WHERE title = '新对话' " +
                    "AND TRIM(history_json) = '[]' " +
                    "AND TRIM(applied_runtime_run_ids_json) = '[]' " +
                    "AND NOT EXISTS (" +
                    "SELECT 1 FROM conversation_messages " +
                    "WHERE conversation_messages.conversation_id = conversations.id)"
            )
            database.execSQL(
                "DELETE FROM conversation_state WHERE selected_conversation_id NOT IN " +
                    "(SELECT id FROM conversations)"
            )
        }

        internal val MIGRATION_9_10 = Migration(9, 10) { database ->
            database.execSQL(
                "ALTER TABLE conversations ADD COLUMN " +
                    "reasoning_effort TEXT NOT NULL DEFAULT 'default'"
            )
            database.execSQL(
                "UPDATE conversations SET reasoning_effort = " +
                    "CASE WHEN thinking_enabled = 1 THEN 'default' ELSE 'off' END"
            )
            database.execSQL(
                "ALTER TABLE provider_models ADD COLUMN " +
                    "reasoning_capabilities_json TEXT NOT NULL DEFAULT 'null'"
            )
        }

        internal val MIGRATION_10_11 = Migration(10, 11) { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS conversation_context_checkpoints (" +
                    "conversation_id TEXT NOT NULL, " +
                    "history_json TEXT NOT NULL, " +
                    "PRIMARY KEY(conversation_id), " +
                    "FOREIGN KEY(conversation_id) REFERENCES conversations(id) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            database.execSQL(
                "INSERT INTO conversation_context_checkpoints (conversation_id, history_json) " +
                    "SELECT id, history_json FROM conversations"
            )
            // SQL 内搬移完整正文；后续分块迁移负责行大小，不能因旧字段过大丢弃历史。
            database.execSQL("UPDATE conversations SET history_json = '[]'")
        }

        internal val MIGRATION_11_12 = Migration(11, 12) { database ->
            database.execSQL(
                "ALTER TABLE conversation_messages ADD COLUMN " +
                    "is_edited INTEGER NOT NULL DEFAULT 0"
            )
        }

        internal val MIGRATION_12_13 = Migration(12, 13) { database ->
            database.execSQL(
                "ALTER TABLE model_providers ADD COLUMN " +
                    "hosted_web_search_enabled INTEGER NOT NULL DEFAULT 0"
            )
        }

        internal val MIGRATION_13_14 = Migration(13, 14) { database ->
            database.execSQL(
                "ALTER TABLE runtime_archive_runs ADD COLUMN " +
                    "user_image_previews_json TEXT NOT NULL DEFAULT '[]'"
            )
        }

        internal val MIGRATION_14_15 = Migration(14, 15) { database ->
            database.execSQL(
                "ALTER TABLE provider_models ADD COLUMN context_window_override INTEGER"
            )
            database.execSQL(
                "ALTER TABLE provider_models ADD COLUMN reasoning_override INTEGER"
            )
            database.execSQL(
                "ALTER TABLE provider_models ADD COLUMN " +
                    "reasoning_capabilities_override_json TEXT NOT NULL DEFAULT 'null'"
            )
        }

        internal val MIGRATION_15_16 = Migration(15, 16) { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS runtime_inflight_runs (" +
                    "run_id TEXT NOT NULL, " +
                    "owner_instance_id TEXT NOT NULL, " +
                    "handoff_id TEXT NOT NULL, " +
                    "handoff_source TEXT NOT NULL, " +
                    "handoff_payload TEXT NOT NULL, " +
                    "dismiss_entry_surface INTEGER NOT NULL, " +
                    "created_at INTEGER NOT NULL, " +
                    "updated_at INTEGER NOT NULL, " +
                    "PRIMARY KEY(run_id))"
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS runtime_inflight_events (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "run_id TEXT NOT NULL, " +
                    "sort_index INTEGER NOT NULL, " +
                    "event_json TEXT NOT NULL, " +
                    "FOREIGN KEY(run_id) REFERENCES runtime_inflight_runs(run_id) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_runtime_inflight_events_run_id " +
                    "ON runtime_inflight_events(run_id)"
            )
            database.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "index_runtime_inflight_events_run_id_sort_index " +
                    "ON runtime_inflight_events(run_id, sort_index)"
            )
        }
    }
}
