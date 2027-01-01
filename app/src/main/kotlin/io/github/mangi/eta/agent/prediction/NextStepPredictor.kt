package io.github.mangi.eta.agent.prediction

import io.github.mangi.eta.agent.model.AgentMessage
import io.github.mangi.eta.agent.model.provider.AgentModelClient
import io.github.mangi.eta.agent.model.provider.AgentProviderClient
import io.github.mangi.eta.agent.model.provider.ProviderClientFactory
import io.github.mangi.eta.agent.model.provider.ProviderEvent
import io.github.mangi.eta.agent.model.provider.ProviderRequest
import io.github.mangi.eta.agent.model.provider.ProviderRequestPurpose
import io.github.mangi.eta.agent.runtime.AgentRunController
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.ui.model.AgentChatMessageUi
import io.github.mangi.eta.ui.model.AgentMessageUi
import io.github.mangi.eta.ui.model.UserMessageUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray

/**
 * 输入框上方的「下一步预测」胶囊。
 *
 * - 直连 [AgentProviderClient.complete]，用途固定为 [ProviderRequestPurpose.TITLE_GENERATION]（无工具 Schema 税）；
 * - 只送最近几轮对话的纯文本摘要，不送工具记录、不送思考内容，控制 token 与延迟；
 * - 输出严格 JSON 数组，固定 3 条短指令；任何异常都退回空列表，不打断主流程。
 */
internal object NextStepPredictor {

    private const val PREDICT_TIMEOUT_MS = 20_000L
    private const val MAX_TURNS = 4
    /** 预测固定输出三条；一行放不下时界面再按实测宽度裁剪。 */
    private const val MIN_ITEMS = 3
    private const val MAX_ITEMS = 3
    private const val MAX_CHARS_PER_ITEM = 12
    /** 一行胶囊（含「换一批」）大致能容纳的预测文字总量；略放宽，让模型更容易凑够 3 条，界面端会按实际宽度裁剪。 */
    private const val TOTAL_CHARS_BUDGET = 30

    private val SYSTEM_PROMPT = """
你是输入框的「下一步预测」引擎。根据给定的对话，预测用户接下来最可能想输入的极短指令。

硬性要求：
1. 每条**不超过 $MAX_CHARS_PER_ITEM 个汉字**，像随手打字那样的短指令，例如「继续」「换方案」「补上测试」「看日志」。
2. 所有候选的**字数总和尽量控制在 $TOTAL_CHARS_BUDGET 个汉字**以内（含标点）。宁可每条更短，也要保证三条都给出。
3. **必须恰好输出 3 条**：放不下就把每条改短，而不是减少条数。理想是「继续」「补上测试」「换个方案」这种 2~4 字的水平。
4. 必须是用户会对助手说的祈使句或短语，不要寒暄、不要解释、不要完整句子、不要标点结尾。
5. 紧扣上文正在做或刚做完的事；若上一步失败或有遗漏，给出补齐它的短说法。
6. 多条之间要有差异：分别偏向「继续推进」「查缺补漏」「换个方向」。不要输出「换一批」（界面已有该按钮）。
7. 只输出 JSON 数组，例如 ["继续","补上测试","换个方案"]，不要代码块、不要任何额外文字。
""".trimIndent()

    /**
     * 生成预测短语。返回空列表表示这次没有可用预测（模型未配置、超时、解析失败等）。
     */
    suspend fun predict(
        messages: List<AgentChatMessageUi>,
        conversationModelId: String?,
        configLoader: suspend (String?) -> AgentModelClient.ModelConfig? =
            RuntimeConfigRepository::nextStepPredictorConfig,
        providerResolver: (AgentModelClient.ModelConfig) -> AgentProviderClient = ProviderClientFactory::getClient,
    ): List<String> {
        // 用当前会话实际使用的模型配置，避免回落到内置 OpenAI 默认项。
        val config = runCatching { configLoader(conversationModelId) }.getOrNull()
        if (config == null) return emptyList()
        val transcript = buildTranscript(messages)
        if (transcript == null) return emptyList()
        return withContext(Dispatchers.IO) {
            val provider = runCatching { providerResolver(config) }.getOrNull()
                ?: return@withContext emptyList()
            val raw = try {
                withTimeout(PREDICT_TIMEOUT_MS) {
                    requestPredictions(config, transcript, provider)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                return@withContext emptyList()
            }
            parsePredictions(raw)
        }
    }

    /** 把最近的对话压成纯文本：只取用户发言与助手最终正文，跳过工具与思考。 */
    private fun buildTranscript(messages: List<AgentChatMessageUi>): String? {
        val turns = messages
            .mapNotNull { message ->
                when (message) {
                    is UserMessageUi -> message.content.takeIf(String::isNotBlank)?.let { "用户：${it.trim()}" }
                    is AgentMessageUi -> message.content
                        .takeIf { !message.isStreaming && it.isNotBlank() }
                        ?.let { "助手：${it.trim().take(1200)}" }
                    else -> null
                }
            }
            .takeLast(MAX_TURNS * 2)
        if (turns.isEmpty()) return null
        return turns.joinToString("\n\n")
    }

    private suspend fun requestPredictions(
        config: AgentModelClient.ModelConfig,
        transcript: String,
        provider: AgentProviderClient,
    ): String = coroutineScope {
        val controller = AgentRunController()
        val payload = listOf(
            AgentMessage.system(SYSTEM_PROMPT),
            AgentMessage.userText("对话如下：\n\n$transcript"),
        )
        val work = async(Dispatchers.IO) {
            val response = provider.complete(
                ProviderRequest(
                    config = config,
                    messages = payload,
                    purpose = ProviderRequestPurpose.TITLE_GENERATION,
                ),
                controller,
            ) { event ->
                if (event is ProviderEvent.HostedToolStarted) {
                    throw IllegalStateException("next_step_prediction_tool_rejected")
                }
            }
            response.assistantMessage.textContent
        }
        try {
            work.await()
        } catch (cancelled: CancellationException) {
            controller.cancel()
            throw cancelled
        }
    }

    /** 兼容模型可能包 ```json、加前缀说明或返回对象的情况，尽量捞出字符串数组。 */
    internal fun parsePredictions(raw: String, limit: Int = MAX_ITEMS): List<String> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        val body = if (start >= 0 && end > start) text.substring(start, end + 1) else return emptyList()
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return parseFallback(body)
        val items = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val item = array.optString(index).trim()
            if (item.isNotEmpty()) items += item
        }
        return normalize(items, limit)
    }

    /** 模型返回的不是严格 JSON 时，按引号或换行兜底抽取。 */
    private fun parseFallback(body: String): List<String> {
        val quoted = Regex("\"([^\"]{2," + MAX_CHARS_PER_ITEM + "})\"")
            .findAll(body)
            .map { it.groupValues[1].trim() }
            .toList()
        if (quoted.isNotEmpty()) return normalize(quoted)
        return normalize(
            body.replace("[", "").replace("]", "")
                .split('\n')
                .map { it.trim().trim(',', '"', '\'') }
                .filter { it.isNotEmpty() },
        )
    }

    private fun normalize(items: List<String>, limit: Int = MAX_ITEMS): List<String> = items
        .asSequence()
        .map { it.replace("\n", " ").trim().trim('`', '"', '\'', '，', '。', ',', '.') }
        .filter { it.isNotEmpty() && it.length <= MAX_CHARS_PER_ITEM }
        .distinct()
        // 按字数从少到多排列：先收短的，更容易在预算内凑出更多条。
        .sortedBy { it.length }
        // 按总字数预算累加，保证整行放得下；但至少保留够 MIN_ITEMS 条，不足时放宽预算，避免条数缩水。
        .let { sorted ->
            val picked = mutableListOf<String>()
            var used = 0
            for (item in sorted) {
                if (picked.size >= limit.coerceIn(MIN_ITEMS, MAX_ITEMS)) break
                // 预算只用于「够 MIN_ITEMS 条之后」的取舍；不足 MIN_ITEMS 条时放宽，避免条数不够。
                if (used + item.length > TOTAL_CHARS_BUDGET && picked.size >= MIN_ITEMS) continue
                picked += item
                used += item.length
            }
            picked
        }

    /** 供外层判断是否需要重新预测：只看「有没有新的助手完整回复」。 */
    internal fun latestAssistantId(messages: List<AgentChatMessageUi>): String? =
        messages.lastOrNull { it is AgentMessageUi && !it.isStreaming && it.content.isNotBlank() }?.id

    /** 预测结果的稳定缓存键，避免同样的对话反复请求。 */
    internal fun cacheKey(messages: List<AgentChatMessageUi>): String? = latestAssistantId(messages)
}
