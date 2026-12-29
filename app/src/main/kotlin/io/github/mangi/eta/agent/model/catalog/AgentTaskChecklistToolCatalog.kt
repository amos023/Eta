package io.github.mangi.eta.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

internal enum class TaskItemStatus(val wire: String) {
    PENDING("pending"),
    IN_PROGRESS("in_progress"),
    COMPLETED("completed"),
}

internal data class TaskChecklistItem(
    val title: String,
    val detail: String = "",
    val status: TaskItemStatus = TaskItemStatus.PENDING,
)

internal data class TaskChecklistState(
    val title: String = "",
    val items: List<TaskChecklistItem>,
) {
    val total: Int get() = items.size
    val completed: Int get() = items.count { it.status == TaskItemStatus.COMPLETED }
    val allCompleted: Boolean get() = items.isNotEmpty() && completed == total
    val activeItem: TaskChecklistItem?
        get() = items.firstOrNull { it.status == TaskItemStatus.IN_PROGRESS }
            ?: items.firstOrNull { it.status == TaskItemStatus.PENDING }
    val progress: Float get() = if (total == 0) 0f else completed.toFloat() / total
}

/**
 * 多步骤任务清单工具：模型每次提交完整最新列表，客户端把规范化 JSON 存进工具活动的
 * command 字段（随消息落库与 IPC 传输），工作过程卡片与输入框上方进度条共用同一份状态。
 */
internal object AgentTaskChecklistToolCatalog {
    const val NAME = "task_checklist"
    private const val SCHEMA_V1 = "eta_task_checklist_v1"
    private const val MAX_ITEMS = 16

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = NAME,
                description = "多步执行任务的进度清单：仅当任务含 2 个及以上有先后依赖的执行阶段且预计多轮工具操作（大致 4 次及以上）时，开始前先创建清单。" +
                    "客户端会在工作过程和输入框上方实时展示勾选列表与进度条。" +
                    "每次调用传入完整最新 items；开始某步设为 in_progress，完成后改为 completed，全部完成时所有项均为 completed。" +
                    "单次查询、连续几次只读检索、纯问答或两三步即可收尾的简单任务不要调用，拿不准时不要调用。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "title",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 60)
                                    .put("description", "一句话说明这组步骤的目标，例如「三步排查并修复构建报错」。"),
                            )
                            .put(
                                "items",
                                JSONObject()
                                    .put("type", "array")
                                    .put("minItems", 1)
                                    .put("maxItems", MAX_ITEMS)
                                    .put(
                                        "items",
                                        JSONObject()
                                            .put("type", "object")
                                            .put(
                                                "properties",
                                                JSONObject()
                                                    .put(
                                                        "title",
                                                        JSONObject()
                                                            .put("type", "string")
                                                            .put("maxLength", 60)
                                                            .put("description", "步骤短标题。"),
                                                    )
                                                    .put(
                                                        "detail",
                                                        JSONObject()
                                                            .put("type", "string")
                                                            .put("maxLength", 80)
                                                            .put("description", "该步骤的具体动作或目标，可选。"),
                                                    )
                                                    .put(
                                                        "status",
                                                        JSONObject()
                                                            .put("type", "string")
                                                            .put(
                                                                "enum",
                                                                JSONArray()
                                                                    .put("pending")
                                                                    .put("in_progress")
                                                                    .put("completed"),
                                                            ),
                                                    ),
                                            )
                                            .put("required", JSONArray().put("title")),
                                    )
                                    .put("description", "完整最新步骤列表，不是增量。"),
                            ),
                    )
                    .put("required", JSONArray().put("items")),
            ),
        )
    }

    fun parseArguments(argumentsJson: String?): TaskChecklistState? = runCatching {
        parseObject(JSONObject(argumentsJson?.ifBlank { "{}" } ?: "{}"))
    }.getOrNull()

    fun encode(state: TaskChecklistState): String {
        val arr = JSONArray()
        state.items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("title", item.title)
                    .put("detail", item.detail)
                    .put("status", item.status.wire),
            )
        }
        return JSONObject()
            .put("schema", SCHEMA_V1)
            .put("title", state.title)
            .put("items", arr)
            .toString()
    }

    fun decode(commandJson: String?): TaskChecklistState? {
        if (commandJson.isNullOrBlank() || !commandJson.contains(SCHEMA_V1)) return null
        return runCatching {
            val obj = JSONObject(commandJson)
            if (obj.optString("schema") != SCHEMA_V1) return@runCatching null
            parseObject(obj)
        }.getOrNull()
    }

    /** 工具执行返回给模型的确认结果：带回进度与下一步提示，驱动模型继续推进。 */
    fun resultJson(state: TaskChecklistState?): String {
        if (state == null || state.items.isEmpty()) {
            return JSONObject().put("ok", false).put("error", "items 不能为空，每项需有非空 title").toString()
        }
        val next = state.activeItem?.title.orEmpty()
        val hint = if (state.allCompleted) {
            "清单全部步骤已完成，向用户汇报最终结果。"
        } else {
            "按当前步骤继续执行，推进后再次调用 task_checklist 传入完整最新 items。"
        }
        return JSONObject()
            .put("ok", true)
            .put("completed", state.completed)
            .put("total", state.total)
            .put("all_completed", state.allCompleted)
            .put("next_step", next)
            .put("hint", hint)
            .toString()
    }

    private fun parseObject(obj: JSONObject): TaskChecklistState? {
        val raw = obj.optJSONArray("items") ?: return null
        val parsed = mutableListOf<TaskChecklistItem>()
        for (i in 0 until minOf(raw.length(), MAX_ITEMS)) {
            val itemObj = raw.optJSONObject(i)
            val rawTitle: String
            val detail: String
            val statusRaw: String
            if (itemObj != null) {
                rawTitle = sequenceOf("title", "content", "name")
                    .map { itemObj.optString(it).trim() }
                    .firstOrNull { it.isNotEmpty() }.orEmpty()
                detail = itemObj.optString("detail").ifBlank { itemObj.optString("description") }.trim().take(80)
                statusRaw = itemObj.optString("status").trim().lowercase()
            } else {
                rawTitle = raw.optString(i).trim()
                detail = ""
                statusRaw = "pending"
            }
            if (rawTitle.isEmpty()) continue
            val status = when (statusRaw) {
                "in_progress", "in-progress", "running", "doing" -> TaskItemStatus.IN_PROGRESS
                "completed", "done" -> TaskItemStatus.COMPLETED
                else -> TaskItemStatus.PENDING
            }
            parsed += TaskChecklistItem(title = rawTitle.take(60), detail = detail, status = status)
        }
        if (parsed.isEmpty()) return null
        // 同一时间最多一项 in_progress：模型多标时仅保留第一个。
        var seenActive = false
        val normalized = parsed.map { item ->
            if (item.status == TaskItemStatus.IN_PROGRESS) {
                if (seenActive) item.copy(status = TaskItemStatus.PENDING)
                else {
                    seenActive = true
                    item
                }
            } else item
        }
        return TaskChecklistState(title = obj.optString("title").trim().take(60), items = normalized)
    }
}
