package io.github.mangi.eta.agent.roleplay

import android.content.Context

/** 角色扮演默认模型与思考偏好：只影响之后新开的角色会话，已有会话仍记住自己的选择。 */
internal object RoleplaySettingsStore {
    private const val PREFS = "roleplay_model_prefs"
    private const val KEY_MODEL_ID = "model_id"
    private const val KEY_DISABLE_THINKING = "disable_thinking"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun modelId(context: Context): String? =
        prefs(context).getString(KEY_MODEL_ID, null)?.takeIf { it.isNotBlank() }

    fun setModelId(context: Context, modelId: String?) {
        val p = prefs(context).edit()
        if (modelId.isNullOrBlank()) p.remove(KEY_MODEL_ID) else p.putString(KEY_MODEL_ID, modelId)
        p.apply()
    }

    /** 默认关闭思考：未设置过时为 true。 */
    fun disableThinking(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DISABLE_THINKING, true)

    fun setDisableThinking(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_DISABLE_THINKING, value).apply()
    }
}
