package io.github.mangi.eta.ui.screens.console

import android.content.Context

/**
 * 记住每个站点上次停留的地址。
 *
 * 供应商控制台的根地址常常是登录页或介绍页，真正的后台在 `/panel`、`/console` 之类的路径下。
 * 与其猜路径，不如记住用户上次实际停在哪儿——第二次打开就直接落在那儿，不用再点一次。
 */
internal object ProviderConsoleMemory {
    private const val PREFERENCES_NAME = "eta_provider_console"

    fun lastUrl(context: Context, host: String): String? {
        if (host.isBlank()) return null
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString(host, null)
        }.getOrNull()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    fun remember(context: Context, host: String, url: String) {
        if (host.isBlank() || url.isBlank()) return
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(host, url)
                .apply()
        }
    }

    fun forget(context: Context, host: String) {
        if (host.isBlank()) return
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(host)
                .apply()
        }
    }

    fun clearAll(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }
}
