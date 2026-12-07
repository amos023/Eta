package io.github.mangi.eta.ui.screens.console

import io.github.mangi.eta.data.model.ProviderSetting
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 供应商控制台地址。
 *
 * 只用来「打开网页」，不碰 API：用户在里面自己登录看余额、充值。
 * 官方供应商按域名给到具体页面；中转站回到站点根目录，用户自己找用户中心。
 */
internal object ProviderConsoleUrls {

    private data class KnownConsole(val hosts: List<String>, val url: String)

    private val known = listOf(
        KnownConsole(listOf("deepseek.com"), "https://platform.deepseek.com/usage"),
        KnownConsole(listOf("openrouter.ai"), "https://openrouter.ai/credits"),
        KnownConsole(listOf("moonshot.cn"), "https://platform.moonshot.cn/console/info"),
        KnownConsole(listOf("siliconflow.cn"), "https://cloud.siliconflow.cn/account/ak"),
        KnownConsole(listOf("openai.com"), "https://platform.openai.com/usage"),
        KnownConsole(listOf("anthropic.com"), "https://console.anthropic.com/settings/billing"),
        KnownConsole(
            listOf("googleapis.com", "aistudio.google.com"),
            "https://aistudio.google.com/apikey",
        ),
        KnownConsole(listOf("bigmodel.cn"), "https://bigmodel.cn/usercenter/proj-mgmt/apikeys"),
        KnownConsole(listOf("dashscope.aliyuncs.com"), "https://bailian.console.aliyun.com"),
        KnownConsole(listOf("volces.com"), "https://console.volcengine.com/ark"),
        KnownConsole(listOf("x.ai"), "https://console.x.ai"),
        KnownConsole(listOf("groq.com"), "https://console.groq.com/keys"),
        KnownConsole(listOf("mistral.ai"), "https://console.mistral.ai"),
        KnownConsole(listOf("together.ai", "together.xyz"), "https://api.together.xyz/settings/billing"),
        KnownConsole(listOf("fireworks.ai"), "https://fireworks.ai/account/billing"),
    )

    /** 解析不出主机名时返回 null，调用方据此不显示入口。 */
    fun resolve(provider: ProviderSetting): String? {
        val url = provider.baseUrl.trim().toHttpUrlOrNull() ?: return null
        val host = url.host.lowercase()
        known.firstOrNull { entry -> entry.hosts.any { host == it || host.endsWith(".$it") } }
            ?.let { return it.url }
        // 中转站：去掉常见的 api. / www. 前缀回到站点本身。
        val site = host.removePrefix("api.").removePrefix("www.")
        return site.takeIf { it.isNotBlank() }?.let { "https://$it" }
    }
}
