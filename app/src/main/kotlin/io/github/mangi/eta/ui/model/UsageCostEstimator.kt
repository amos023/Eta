package io.github.mangi.eta.ui.model

import io.github.mangi.eta.data.model.ModelPricing
import java.util.Locale

/** 会话花费估算结果；[configured] 为 false 表示一个单价都没配，界面不该显示金额。 */
internal data class SessionCostEstimate(
    val amount: Double = 0.0,
    val currency: String = ModelPricing.DEFAULT_CURRENCY,
    val configured: Boolean = false,
    /** 有用量但对应模型没配单价，金额只是部分覆盖。 */
    val incomplete: Boolean = false,
) {
    val display: String get() = formatCost(amount, currency)
}

/**
 * 把会话累计的 token 用量换算成金额。
 *
 * 缓存命中单独计价：DeepSeek 这类供应商的 inputTokens 是「命中 + 未命中」的总和，
 * 混在一起乘输入价会把费用高估十倍以上。
 *
 * 压缩和子代理的用量单独记账：压缩通常跑在更便宜的模型上，可以和主对话用不同单价。
 */
internal object UsageCostEstimator {
    private const val PER_MILLION = 1_000_000.0

    fun estimate(
        stats: SessionStatsSummaryUi,
        primary: ModelPricing?,
        compactionPricing: ModelPricing? = null,
    ): SessionCostEstimate {
        val mainPricing = primary?.takeIf { it.isConfigured }
        val foldPricing = (compactionPricing?.takeIf { it.isConfigured }) ?: mainPricing
        if (mainPricing == null && foldPricing == null) {
            return SessionCostEstimate(configured = false, incomplete = hasUsage(stats))
        }

        var amount = 0.0
        var incomplete = false

        if (hasUsage(stats)) {
            if (mainPricing == null) {
                incomplete = true
            } else {
                amount += costOf(
                    pricing = mainPricing,
                    uncachedInput = stats.uncachedInputTokens,
                    cachedInput = stats.cachedTokens,
                    cacheWrite = stats.cacheWriteTokens,
                    output = stats.outputTokens,
                )
            }
        }

        if (stats.subagentPromptTokens + stats.subagentOutputTokens > 0) {
            if (mainPricing == null) {
                incomplete = true
            } else {
                val uncached = (stats.subagentPromptTokens - stats.subagentCachedTokens).coerceAtLeast(0)
                amount += costOf(
                    pricing = mainPricing,
                    uncachedInput = uncached,
                    cachedInput = stats.subagentCachedTokens,
                    cacheWrite = 0,
                    output = stats.subagentOutputTokens,
                )
            }
        }

        val foldTokens = stats.compactionUncachedTokens + stats.compactionCachedTokens +
            stats.compactionOutputTokens
        if (foldTokens > 0) {
            val pricing = foldPricing
            if (pricing == null) {
                incomplete = true
            } else {
                amount += costOf(
                    pricing = pricing,
                    uncachedInput = stats.compactionUncachedTokens,
                    cachedInput = stats.compactionCachedTokens,
                    cacheWrite = stats.compactionCacheWriteTokens,
                    output = stats.compactionOutputTokens,
                )
            }
        }

        return SessionCostEstimate(
            amount = amount,
            currency = (mainPricing ?: foldPricing)?.currency ?: ModelPricing.DEFAULT_CURRENCY,
            configured = true,
            incomplete = incomplete,
        )
    }

    private fun hasUsage(stats: SessionStatsSummaryUi): Boolean =
        stats.uncachedInputTokens + stats.cachedTokens + stats.outputTokens > 0

    private fun costOf(
        pricing: ModelPricing,
        uncachedInput: Int,
        cachedInput: Int,
        cacheWrite: Int,
        output: Int,
    ): Double {
        val inputCost = uncachedInput.coerceAtLeast(0).toDouble() * pricing.inputPerMillion
        val cachedCost = cachedInput.coerceAtLeast(0).toDouble() * pricing.effectiveCachedInputPerMillion
        // 缓存写入按输入价计；没单独配缓存价时这就是保守估计。
        val writeCost = cacheWrite.coerceAtLeast(0).toDouble() * pricing.inputPerMillion
        val outputCost = output.coerceAtLeast(0).toDouble() * pricing.outputPerMillion
        return (inputCost + cachedCost + writeCost + outputCost) / PER_MILLION
    }
}

/** 金额格式化：太小的时候给个下限，避免显示 ¥0.00 让人误会成免费。 */
internal fun formatCost(amount: Double, currency: String = ModelPricing.DEFAULT_CURRENCY): String {
    val symbol = when (currency.uppercase(Locale.ROOT)) {
        "CNY", "RMB" -> "¥"
        "USD" -> "$"
        else -> "$currency "
    }
    val safe = if (amount.isFinite() && amount > 0.0) amount else 0.0
    return when {
        safe == 0.0 -> symbol + "0"
        safe < 0.01 -> "<" + symbol + "0.01"
        safe < 1.0 -> symbol + String.format(Locale.US, "%.3f", safe).trimEnd('0').trimEnd('.')
        safe < 100.0 -> symbol + String.format(Locale.US, "%.2f", safe)
        else -> symbol + String.format(Locale.US, "%.0f", safe)
    }
}
