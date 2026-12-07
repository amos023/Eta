package io.github.mangi.eta.data.model

/** 一份官方参考价，单位每百万 token。 */
internal data class OfficialModelPrice(
    val inputPerMillion: Double,
    val cachedInputPerMillion: Double,
    val outputPerMillion: Double,
    val currency: String,
)

/**
 * 常见模型的官方价参考表。
 *
 * 用途只有一个：走中转站时按「官方价 × 倍率」算费用，用户不用逐个模型填三档价格。
 *
 * 注意这是**参考价**：各家调价频繁，而且不同档位（长上下文、批处理）价格不同。
 * 界面上一律标「参考价」，并且倍率模式里的基准价允许手动改，发现不准直接覆盖。
 */
internal object OfficialModelPrices {

    private val prices: Map<String, OfficialModelPrice> = buildMap {
        // ---- 人民币计价 ----
        put("deepseek-chat", cny(input = 2.0, cached = 0.5, output = 8.0))
        put("deepseek-reasoner", cny(input = 4.0, cached = 1.0, output = 16.0))
        put("deepseek-v3", cny(input = 2.0, cached = 0.5, output = 8.0))
        put("deepseek-v2.5", cny(input = 0.5, cached = 0.5, output = 2.0))
        put("qwen-plus", cny(input = 0.8, cached = 0.8, output = 2.0))
        put("qwen-max", cny(input = 2.4, cached = 2.4, output = 9.6))
        put("qwen-turbo", cny(input = 0.3, cached = 0.3, output = 0.6))
        put("qwen-long", cny(input = 0.5, cached = 0.5, output = 2.0))
        put("glm-4-plus", cny(input = 50.0, cached = 50.0, output = 50.0))
        put("glm-4-air", cny(input = 0.5, cached = 0.5, output = 0.5))
        put("moonshot-v1-8k", cny(input = 12.0, cached = 12.0, output = 12.0))
        put("moonshot-v1-32k", cny(input = 24.0, cached = 24.0, output = 24.0))
        put("moonshot-v1-128k", cny(input = 60.0, cached = 60.0, output = 60.0))
        put("doubao-pro-32k", cny(input = 0.8, cached = 0.8, output = 2.0))

        // ---- 美元计价 ----
        put("gpt-4o", usd(input = 2.5, cached = 1.25, output = 10.0))
        put("gpt-4o-mini", usd(input = 0.15, cached = 0.075, output = 0.6))
        put("gpt-4.1", usd(input = 2.0, cached = 0.5, output = 8.0))
        put("gpt-4.1-mini", usd(input = 0.4, cached = 0.1, output = 1.6))
        put("o1", usd(input = 15.0, cached = 7.5, output = 60.0))
        put("o3", usd(input = 2.0, cached = 0.5, output = 8.0))
        put("o3-mini", usd(input = 1.1, cached = 0.55, output = 4.4))
        put("o4-mini", usd(input = 1.1, cached = 0.275, output = 4.4))
        put("claude-3-5-sonnet", usd(input = 3.0, cached = 0.3, output = 15.0))
        put("claude-3-5-haiku", usd(input = 0.8, cached = 0.08, output = 4.0))
        put("claude-3-opus", usd(input = 15.0, cached = 1.5, output = 75.0))
        put("claude-sonnet-4", usd(input = 3.0, cached = 0.3, output = 15.0))
        put("claude-opus-4", usd(input = 15.0, cached = 1.5, output = 75.0))
        put("gemini-2.0-flash", usd(input = 0.1, cached = 0.025, output = 0.4))
        put("gemini-1.5-pro", usd(input = 1.25, cached = 0.3125, output = 5.0))
        put("gemini-1.5-flash", usd(input = 0.075, cached = 0.01875, output = 0.3))
        put("grok-2", usd(input = 2.0, cached = 2.0, output = 10.0))
        put("mistral-large", usd(input = 2.0, cached = 2.0, output = 6.0))
        put("llama-3.3-70b", usd(input = 0.88, cached = 0.88, output = 0.88))
    }

    /**
     * 家族兜底：型号认不出来时按厂商给一档参考价。
     *
     * 中转站常把模型改名（`deepseek-v4.1-flash`、`qwen3-max-preview`），
     * 内置表不可能穷举。宁可给一个可改的起点，也不要留空让人自己从头填。
     */
    private val familyFallback: Map<String, OfficialModelPrice> = mapOf(
        "deepseek" to cny(input = 2.0, cached = 0.5, output = 8.0),
        "qwen" to cny(input = 0.8, cached = 0.8, output = 2.0),
        "glm" to cny(input = 0.5, cached = 0.5, output = 0.5),
        "moonshot" to cny(input = 12.0, cached = 12.0, output = 12.0),
        "kimi" to cny(input = 12.0, cached = 12.0, output = 12.0),
        "doubao" to cny(input = 0.8, cached = 0.8, output = 2.0),
        "gpt" to usd(input = 2.5, cached = 1.25, output = 10.0),
        "claude" to usd(input = 3.0, cached = 0.3, output = 15.0),
        "gemini" to usd(input = 0.1, cached = 0.025, output = 0.4),
        "grok" to usd(input = 2.0, cached = 2.0, output = 10.0),
    )

    private fun cny(input: Double, cached: Double, output: Double) =
        OfficialModelPrice(input, cached, output, "CNY")

    private fun usd(input: Double, cached: Double, output: Double) =
        OfficialModelPrice(input, cached, output, "USD")

    /**
     * 按模型 ID 查参考价。
     *
     * 中转站常见写法带版本后缀（`deepseek-chat-0324`、`gpt-4o-2024-08-06`、`gpt-4o:free`），
     * 所以先精确匹配，再剥后缀，最后按前缀兜底。
     */
    fun find(modelId: String): OfficialModelPrice? {
        val key = modelId.trim().lowercase()
        if (key.isBlank()) return null
        prices[key]?.let { return it }

        val colon = key.substringBefore(':')
        prices[colon]?.let { return it }

        val withoutDate = key.substringBefore("-202").substringBefore("-preview")
        prices[withoutDate]?.let { return it }

        prices.entries
            .filter { key.startsWith(it.key) }
            .maxByOrNull { it.key.length }
            ?.let { return it.value }

        // 最后按厂商家族兜底：deepseek-v4.1-flash → deepseek 这一档。
        val family = key.substringBefore('-').substringBefore('.').substringBefore(':')
        return familyFallback[family]
    }

    /** 供界面展示：把倍率换算成「6 折 / 1.5 倍」这种说法。 */
    fun multiplierLabel(multiplier: Double): String {
        if (multiplier <= 0.0) return ""
        return if (multiplier < 1.0) {
            val zhe = multiplier * 10
            val text = if (zhe == zhe.toLong().toDouble()) zhe.toLong().toString()
            else String.format(java.util.Locale.US, "%.1f", zhe)
            "${text} 折"
        } else if (multiplier == 1.0) {
            "原价"
        } else {
            "加价 " + String.format(java.util.Locale.US, "%.1f", (multiplier - 1.0) * 100) + "%"
        }
    }
}
