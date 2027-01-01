package io.github.mangi.eta.data.model

import kotlinx.serialization.Serializable

/**
 * 备份包含哪些内容。导出时决定写入哪些字段；导入时只替换备份里包含的类别，
 * 未包含的类别保留本机现有数据。
 */
@Serializable
internal data class BackupContentOptions(
    /** 会话正文、消息、检查点与当前选中会话状态。 */
    val conversations: Boolean = true,
    /** 项目分组（conversation.project_id 关联）。 */
    val projects: Boolean = true,
    /** 模型提供商与模型列表，以及默认模型选择。 */
    val providers: Boolean = true,
    /** MEMORY.md 全局记忆。 */
    val memory: Boolean = true,
    /** 角色卡、用户人设、角色头像与角色记忆。 */
    val characters: Boolean = true,
) {
    val anySelected: Boolean
        get() = conversations || projects || providers || memory || characters

    companion object {
        val ALL = BackupContentOptions()

        const val KEY_CONVERSATIONS = "conversations"
        const val KEY_PROJECTS = "projects"
        const val KEY_PROVIDERS = "providers"
        const val KEY_MEMORY = "memory"
        const val KEY_CHARACTERS = "characters"

        fun fromWire(keys: Set<String>): BackupContentOptions = BackupContentOptions(
            conversations = KEY_CONVERSATIONS in keys,
            projects = KEY_PROJECTS in keys,
            providers = KEY_PROVIDERS in keys,
            memory = KEY_MEMORY in keys,
            characters = KEY_CHARACTERS in keys,
        )

        fun toWire(options: BackupContentOptions): Set<String> = buildSet {
            if (options.conversations) add(KEY_CONVERSATIONS)
            if (options.projects) add(KEY_PROJECTS)
            if (options.providers) add(KEY_PROVIDERS)
            if (options.memory) add(KEY_MEMORY)
            if (options.characters) add(KEY_CHARACTERS)
        }
    }
}
