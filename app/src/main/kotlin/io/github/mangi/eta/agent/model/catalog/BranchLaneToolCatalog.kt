package io.github.mangi.eta.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * 主/支线模式下的派活工具：主线判断这是一件「要动手做」的事时调用它，
 * 客户端把任务交给隐藏的支线会话执行，主线立刻回到对话。
 */
internal object BranchLaneToolCatalog {

    const val DISPATCH = "dispatch_to_branch"

    /** 解析派活参数：任务描述 + 一句话标题。 */
    fun parsePayload(argumentsJson: String): Dispatch? =
        runCatching {
            val args = JSONObject(argumentsJson.ifBlank { "{}" })
            val task = args.optString("task").trim()
            if (task.isEmpty()) return@runCatching null
            Dispatch(
                title = args.optString("title").trim().take(40).ifEmpty { task.take(40) },
                task = task.take(4000),
            )
        }.getOrNull()

    data class Dispatch(val title: String, val task: String)

    val names = setOf(DISPATCH)

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = DISPATCH,
                description = "把一件需要动手完成的事交给支线执行（改代码、跑命令、提交、构建、装包、查资料并整理等）。" +
                    "调用后你会立刻回到对话，可以继续和用户讨论；支线完成后结果会以卡片形式回到会话里。" +
                    "只是聊天、回答问题、给建议时不要调用它。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "title",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 40)
                                    .put("description", "一句话概括这件事，作为支线卡片标题。"),
                            )
                            .put(
                                "task",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 4000)
                                    .put("description", "完整、可独立执行的交代：要做什么、涉及哪里、验收标准。支线看不到当前对话，缺少上下文就会做错。"),
                            ),
                    )
                    .put("required", JSONArray().put("task")),
            ),
        )
    }
}
