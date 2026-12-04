package io.github.mangi.eta.ui.screens.mcp

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.mcp.McpConnectorCatalog
import io.github.mangi.eta.agent.mcp.McpConnectorTemplate
import io.github.mangi.eta.agent.mcp.McpServerManager
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.data.model.McpAuthorizationType
import io.github.mangi.eta.data.model.McpProtocolMode
import io.github.mangi.eta.data.model.McpServerSetting
import io.github.mangi.eta.data.repository.McpServerRepository
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.ListEmptyState
import io.github.mangi.eta.ui.components.MiuixScaffoldPage
import io.github.mangi.eta.ui.components.coui.CouiPageBottomSpacer
import io.github.mangi.eta.ui.components.coui.CouiPreference
import io.github.mangi.eta.ui.components.coui.CouiScaffoldPage
import io.github.mangi.eta.ui.components.coui.CouiSearchBarBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 连接器市场：只是一个带数据的目录，选中后写进普通 MCP 服务器列表，
 * 后续的工具发现、启用与调用全部走现有链路。
 */
@Composable
internal fun McpConnectorMarketScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val templates = remember { McpConnectorCatalog.templates(context) }
    val servers by McpServerRepository.serversFlow().collectAsState(initial = emptyList())
    val existingUrls = remember(servers) { servers.map { normalizeUrl(it.url) }.toSet() }
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<McpConnectorTemplate?>(null) }
    var token by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val filtered = remember(templates, query) { McpConnectorCatalog.filter(templates, query) }
    val groups = remember(filtered) { McpConnectorCatalog.groupByCategory(filtered) }

    val onAdd: (McpConnectorTemplate, String) -> Unit = { template, bearer ->
        scope.launch {
            working = true
            error = null
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val draft = McpServerSetting(
                        id = "",
                        name = template.name,
                        url = template.url,
                        protocolMode = McpProtocolMode.AUTO,
                        authorizationType = if (bearer.isBlank()) {
                            McpAuthorizationType.NONE
                        } else {
                            McpAuthorizationType.BEARER
                        },
                    )
                    val discovered = McpServerManager.discover(draft, bearer)
                    McpServerRepository.add(discovered, bearer)
                }
            }
            working = false
            outcome.onSuccess { added ->
                pending = null
                token = ""
                Toast.makeText(
                    context,
                    resources.getString(R.string.mcp_server_added, added.tools.size),
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { failure ->
                error = failure.message ?: resources.getString(R.string.mcp_connection_failed)
            }
        }
    }

    val onPick: (McpConnectorTemplate) -> Unit = { template ->
        if (template.needsToken) {
            token = ""
            error = null
            pending = template
        } else {
            onAdd(template, "")
        }
    }

    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            CouiScaffoldPage(title = "连接器市场", onBack = onBack) {
                CouiSearchBarBox(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "搜索服务、厂商或分类",
                    modifier = Modifier.padding(
                        horizontal = CouiPageDefaults.horizontalMargin,
                        vertical = 8.dp,
                    ),
                )
                if (groups.isEmpty()) {
                    ListEmptyState(
                        title = "没有匹配的连接器",
                        summary = "换个关键词，或清空搜索看看全部条目",
                        icon = Icons.Rounded.Hub,
                    )
                } else {
                    groups.forEach { (category, items) ->
                        Group(title = category) {
                            items.forEachIndexed { index, item ->
                                val added = normalizeUrl(item.url) in existingUrls
                                CouiPreference(
                                    title = if (added) "${item.name} · 已添加" else item.name,
                                    summary = if (item.needsToken) {
                                        "需要令牌 · ${item.summary}"
                                    } else {
                                        item.summary
                                    },
                                    enabled = !added && !working,
                                    onClick = { onPick(item) },
                                )
                                if (index != items.lastIndex) Divider()
                            }
                        }
                    }
                }
                CouiPageBottomSpacer()
            }
        }
        AppearanceUiStyle.MIUIX -> {
            MiuixScaffoldPage(title = "连接器市场", onBack = onBack) {
                item(key = "search") {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        label = "搜索服务、厂商或分类",
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(top = 8.dp, bottom = 12.dp),
                    )
                }
                if (groups.isEmpty()) {
                    item(key = "empty") {
                        ListEmptyState(
                            title = "没有匹配的连接器",
                            summary = "换个关键词，或清空搜索看看全部条目",
                            icon = Icons.Rounded.Hub,
                        )
                    }
                } else {
                    groups.forEach { (category, items) ->
                        item(key = "title-$category") {
                            SmallTitle(category)
                        }
                        item(key = "group-$category") {
                            Card(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                items.forEach { item ->
                                    val added = normalizeUrl(item.url) in existingUrls
                                    ArrowPreference(
                                        title = if (added) "${item.name} · 已添加" else item.name,
                                        summary = if (item.needsToken) {
                                            "需要令牌 · ${item.summary}"
                                        } else {
                                            item.summary
                                        },
                                        onClick = { onPick(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    WindowDialog(
        show = pending != null,
        title = pending?.let { "${it.name} · 访问令牌" } ?: "",
        onDismissRequest = {
            if (!working) {
                pending = null
                error = null
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = pending?.summary.orEmpty(),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            TextField(
                value = token,
                onValueChange = { token = it },
                label = "访问令牌",
                singleLine = true,
                enabled = !working,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { message ->
                Text(
                    text = message,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    text = "取消",
                    enabled = !working,
                    onClick = {
                        pending = null
                        error = null
                    },
                )
                TextButton(
                    text = if (working) "添加中…" else "添加",
                    enabled = !working,
                    onClick = { pending?.let { onAdd(it, token.trim()) } },
                )
            }
        }
    }
}

/** 只用来判断“是否已经配置过同一端点”，不参与实际请求。 */
private fun normalizeUrl(url: String): String = url.trim().trimEnd('/').lowercase()
