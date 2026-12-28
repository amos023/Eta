package io.github.mangi.eta.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * 需要用户拍板时，模型把选项作为工具参数交回，客户端直接按字段渲染按钮。
 *
 * 选项是强类型参数，客户端不再解析自由文本，也就不会出现「格式不对就漏」的情况。
 */
internal object AgentOptionsToolCatalog {

    const val PRESENT = "present_options"

    /** 从工具 arguments 解析标准 optionsJson；参数不足两个选项时返回空串。 */
    fun parsePayload(argumentsJson: String): String =
        runCatching {
            val args = JSONObject(argumentsJson.ifBlank { "{}" })
            val question = args.optString("question").trim().take(200)
            val raw = args.optJSONArray("options") ?: return@runCatching ""
            val options = (0 until raw.length())
                .mapNotNull { index -> raw.optString(index).trim().takeIf { it.isNotEmpty() }?.take(60) }
                .take(6)
            if (options.size < 2) return@runCatching ""
            val json = JSONObject().put("question", question).put("options", JSONArray(options))
            if (args.has("multi")) json.put("multi", args.optBoolean("multi", true))
            json.toString()
        }.getOrDefault("")

    val names = setOf(PRESENT)

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = PRESENT,
                description = "需要用户在几个方案中选择、或需要确认下一步时调用。" +
                    "正文里照常把判断说完，不要在正文里罗列选项，也不要写「A 还是 B」这类问句；" +
                    "选项要短，能直接当作回答；两项就是单选。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "question",
                                JSONObject()
                                    .put("type", "string")
                                    .put("maxLength", 200)
                                    .put("description", "一句话说明要选什么。"),
                            )
                            .put(
                                "options",
                                JSONObject()
                                    .put("type", "array")
                                    .put("minItems", 2)
                                    .put("maxItems", 6)
                                    .put(
                                        "items",
                                        JSONObject()
                                            .put("type", "string")
                                            .put("maxLength", 60),
                                    )
                                    .put("description", "2 到 6 个可执行选项，每个都能直接当回答。"),
                            )
                            .put(
                                "multi",
                                JSONObject()
                                    .put("type", "boolean")
                                    .put("description", "缺省按可多选呈现；只允许选一个时必须显式设 false。"),
                            ),
                    )
                    .put("required", JSONArray().put("question").put("options")),
            ),
        )
    }
}
