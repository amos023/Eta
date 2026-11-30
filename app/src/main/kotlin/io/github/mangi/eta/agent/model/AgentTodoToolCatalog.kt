package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/** 待办清单：每个会话各一份，记录里带会话归属。 */
internal object AgentTodoToolCatalog {
    const val ADD = "todo_add"
    const val LIST = "todo_list"
    const val COMPLETE = "todo_complete"

    val names = setOf(ADD, LIST, COMPLETE)

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = ADD,
                description = "把一件要做的事记进当前会话的待办清单。清单按会话分开，会自动关联当前会话。" +
                    "用户说「加入待办」「记一下这个」「别忘了」时调用。title 只放一句简短的事，" +
                    "detail 放补充说明；输入框 @ 引用时只插入 title。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "title",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 200)
                                    .put("description", "待办标题，一句话；@ 插入的就是它。"),
                            )
                            .put(
                                "detail",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 2000)
                                    .put("description", "可选补充说明，只在待办面板里展开查看，不参与 @ 插入。"),
                            ),
                    )
                    .put("required", JSONArray().put("title")),
            ),
        )
        tools.put(
            AgentToolSchema.function(
                name = LIST,
                description = "读取待办清单。默认只返回当前会话的未完成项；scope=all 可看所有会话，" +
                    "include_done=true 时连已完成一起返回。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "scope",
                                JSONObject()
                                    .put("type", "string")
                                    .put("enum", JSONArray().put("all").put("conversation"))
                                    .put("description", "conversation=只看当前会话（默认），all=所有会话。"),
                            )
                            .put(
                                "include_done",
                                JSONObject()
                                    .put("type", "boolean")
                                    .put("description", "是否包含已完成项，默认 false。"),
                            ),
                    ),
            ),
        )
        tools.put(
            AgentToolSchema.function(
                name = COMPLETE,
                description = "变更一条待办：complete 标记完成（移入已完成区并保留记录）、reopen 重新打开、" +
                    "delete 物理删除（只在用户明确要求删除时用）。id 从 todo_list 或 todo_add 的结果里取。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put("id", JSONObject().put("type", "string").put("description", "待办 id。"))
                            .put(
                                "action",
                                JSONObject()
                                    .put("type", "string")
                                    .put("enum", JSONArray().put("complete").put("reopen").put("delete"))
                                    .put("description", "默认 complete。"),
                            ),
                    )
                    .put("required", JSONArray().put("id")),
            ),
        )
    }
}
