package io.github.mangi.eta.agent.branch

import android.content.Context
import io.github.mangi.eta.agent.model.provider.AgentModelClient
import io.github.mangi.eta.agent.runtime.ipc.AgentRuntimeClient
import io.github.mangi.eta.agent.runtime.ipc.AgentRuntimeWire
import io.github.mangi.eta.agent.runtime.ipc.AgentUiHandoffPayload
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.repository.BranchLaneRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 支线执行器：把主线的任务放到隐藏会话里跑，主线不被占住。
 *
 * - 支线会话标记为 branch，不进侧边栏；
 * - 使用支线自己的模型（未指定时跟随会话模型）；
 * - 结果压缩成一句话摘要回传，完整过程留在支线会话里。
 */
internal object BranchLaneRunner {

    data class Outcome(
        val branchConversationId: String,
        val succeeded: Boolean,
        val summary: String,
    )

    /** 派活执行；调用方负责把 Outcome 转成主线上的支线卡片。 */
    suspend fun dispatch(
        context: Context,
        parentConversationId: String,
        title: String,
        prompt: String,
        conversationModelId: String?,
        projectId: String? = null,
    ): Outcome = withContext(Dispatchers.IO) {
        val config: AgentModelClient.ModelConfig? = runCatching {
            RuntimeConfigRepository.branchRuntimeConfigFor(conversationModelId)
        }.getOrNull()
        if (config == null) {
            return@withContext Outcome("", false, "支线未启动：没有可用的模型配置")
        }

        val branchId = runCatching {
            BranchLaneRepository.createBranchConversation(
                context = context,
                parentConversationId = parentConversationId,
                title = title,
                modelId = config.model,
                projectId = projectId,
            )
        }.getOrElse { error ->
            AndroidAgentLogger.warn("[BranchLane] create conversation failed: ${error.message}")
            return@withContext Outcome("", false, "支线未启动：无法创建会话")
        }

        val runId = "branch-run-${UUID.randomUUID()}"
        val outcome = runCatching {
            AgentRuntimeClient(context.applicationContext, AndroidAgentLogger).run(
                request = AgentRuntimeWire.RunRequest(
                    runId = runId,
                    prompt = prompt,
                    config = config,
                    images = emptyList(),
                    handoff = AgentRuntimeWire.EntryHandoff(
                        id = runId,
                        source = AgentRuntimeWire.AGENT_UI_HANDOFF_SOURCE,
                        payload = AgentUiHandoffPayload(conversationId = branchId).toJson(),
                    ),
                    modelSessionId = branchId,
                ),
                onEvent = {},
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            AndroidAgentLogger.warn("[BranchLane] run failed: ${error.message}")
            null
        }

        val result = (outcome as? AgentRuntimeClient.RunOutcome.Completed)?.result
        Outcome(
            branchConversationId = branchId,
            succeeded = result?.ok == true,
            summary = summarize(result?.content.orEmpty(), result?.ok == true),
        )
    }

    /** 把支线结果压成一句话摘要，用于主线卡片。 */
    private fun summarize(content: String, ok: Boolean): String {
        val clean = content.replace("\n", " ").trim()
        return when {
            clean.length > 120 -> clean.take(120) + "…"
            clean.isNotEmpty() -> clean
            ok -> "支线已完成"
            else -> "支线结束，但没有返回内容"
        }
    }
}
