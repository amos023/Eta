package io.github.mangi.eta.agent.mcp

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 连接器市场里的一个条目；只描述远程 MCP 端点，本地 npx 模板另行处理。 */
@Serializable
internal data class McpConnectorTemplate(
    val id: String,
    val name: String,
    val vendor: String = "",
    val category: String = "其他",
    val url: String,
    /** http 走 Streamable HTTP，sse 走旧式事件流。 */
    val transport: String = "http",
    /** none 表示公开端点，bearer 表示需要令牌。 */
    val auth: String = "none",
    val summary: String = "",
) {
    val needsToken: Boolean get() = auth.equals("bearer", ignoreCase = true)
}

@Serializable
private data class McpConnectorMarketFile(
    val version: Int = 1,
    val updatedAt: String = "",
    val connectors: List<McpConnectorTemplate> = emptyList(),
)

/**
 * 读取 assets 里的连接器清单。清单只有数据，不执行任何代码；
 * 加号按钮把它变成一条普通的 MCP 服务器配置，后续走现有的发现与工具注册。
 */
internal object McpConnectorCatalog {
    private const val ASSET_NAME = "mcp_connector_market.json"

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cached: List<McpConnectorTemplate>? = null

    fun templates(context: Context): List<McpConnectorTemplate> {
        cached?.let { return it }
        val loaded = runCatching {
            context.assets.open(ASSET_NAME).bufferedReader().use { reader -> reader.readText() }
        }.mapCatching { text ->
            json.decodeFromString(McpConnectorMarketFile.serializer(), text).connectors
        }.getOrDefault(emptyList()).filter { it.url.isNotBlank() && it.name.isNotBlank() }
        cached = loaded
        return loaded
    }

    fun filter(
        templates: List<McpConnectorTemplate>,
        query: String,
    ): List<McpConnectorTemplate> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return templates
        return templates.filter { item ->
            item.name.contains(keyword, ignoreCase = true) ||
                item.vendor.contains(keyword, ignoreCase = true) ||
                item.summary.contains(keyword, ignoreCase = true) ||
                item.category.contains(keyword, ignoreCase = true) ||
                item.url.contains(keyword, ignoreCase = true)
        }
    }

    fun groupByCategory(templates: List<McpConnectorTemplate>): List<Pair<String, List<McpConnectorTemplate>>> =
        templates.groupBy { it.category }
            .toList()
            // 常用分类排前面，同类按条目名排序，避免每次打开列表顺序都在跳。
            .sortedWith(
                compareBy(
                    { (category, _) -> CATEGORY_ORDER.indexOf(category).let { if (it < 0) CATEGORY_ORDER.size else it } },
                    { (_, items) -> items.first().name },
                ),
            )

    private val CATEGORY_ORDER = listOf("开发", "办公协作", "文件", "数据", "搜索", "生活", "设计", "日程", "运维", "生成")
}
