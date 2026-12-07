package io.github.mangi.eta.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Model(
    val id: String,
    val modelId: String,
    val displayName: String,
    val ownedBy: String? = null,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0,
    val contextWindow: Int? = null,
    val contextWindowOverride: Int? = null,
    val inputModalities: List<String> = listOf(TEXT_MODALITY),
    val outputModalities: List<String> = listOf(TEXT_MODALITY),
    val attachment: Boolean? = null,
    val toolCall: Boolean? = null,
    val reasoning: Boolean? = null,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val reasoningOverride: Boolean? = null,
    val reasoningCapabilitiesOverride: ModelReasoningCapabilities? = null,
    val structuredOutput: Boolean? = null,
    val supportsTemperature: Boolean? = null,
    /** 生图能力：true 表示该模型用于图像生成而不是对话。 */
    val imageGeneration: Boolean? = null,
    /** 用户手改的生图能力，优先级高于远端值与推断值。 */
    val imageGenerationOverride: Boolean? = null,
    /** 覆盖生图接口地址；为空时按服务商 baseUrl 拼 images/generations。 */
    val imageEndpoint: String? = null,
    /** 默认出图尺寸，例如 1024x1024；为空时用服务商默认档。 */
    val defaultImageSize: String? = null,
    /** 默认出图格式：png / jpeg / webp。 */
    val defaultImageFormat: String? = null,
    val customHeaders: List<CustomHeader> = emptyList(),
    val customBody: List<CustomBody> = emptyList(),
    /** 计费单价；为空表示未配置，会话统计不显示金额。中转站按自己的价格填这里。 */
    val pricing: ModelPricing? = null,
    val source: ModelSource = ModelSource.MANUAL,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 生效的上下文窗口：手改值优先，否则用远端/预设填入的声明值。 */
    val effectiveContextWindow: Int?
        get() = contextWindowOverride ?: contextWindow

    val effectiveReasoning: Boolean?
        get() = reasoningOverride ?: reasoning

    val effectiveReasoningCapabilities: ModelReasoningCapabilities?
        get() = when (reasoningOverride) {
            false -> null
            true -> reasoningCapabilitiesOverride ?: ModelReasoningCapabilities()
            null -> reasoningCapabilities
        }

    val supportsVision: Boolean
        get() = attachment == true || inputModalities.any { it.equals(IMAGE_MODALITY, ignoreCase = true) }

    val supportsTools: Boolean
        get() = toolCall == true

    val supportsReasoning: Boolean
        get() = effectiveReasoning == true

    val supportsImageGeneration: Boolean
        get() = when {
            imageGenerationOverride != null -> imageGenerationOverride
            imageGeneration != null -> imageGeneration
            else -> looksLikeImageGenerationModel
        }

    /**
     * 历史数据兜底：早期版本把 Z-Image 等生图模型写成了 image_generation = NULL，
     * 只改拉取分类不会回填已有记录，这里按 id 特征再判一次。
     * 仅当用户或远端都没有明确表态时生效，显式给定值优先。
     */
    private val looksLikeImageGenerationModel: Boolean
        get() {
            if (imageGeneration != null || imageGenerationOverride != null) return false
            val id = modelId.lowercase()
            return IMAGE_MODEL_ID_HINTS.any { it in id }
        }

    /** 该模型能否参与对话：生图模型不进入聊天模型选择。 */
    val isChatModel: Boolean
        get() = !supportsImageGeneration

    companion object {
        const val TEXT_MODALITY = "text"
        const val IMAGE_MODALITY = "image"

        /** 与 RemoteModelFetcher 的生图特征保持一致的兜底判定集合。 */
        private val IMAGE_MODEL_ID_HINTS = listOf(
            "dall-e", "gpt-image", "flux", "stable-diffusion", "sdxl",
            "wanx", "cogview", "kolors", "seedream", "hidream",
            "image-generation", "text-to-image", "txt2img", "imagen",
            "qwen-image", "doubao-seedream", "midjourney", "nijijourney",
            "z-image", "image",
        )
    }
}

@Serializable
enum class ModelSource {
    MANUAL,
    REMOTE,
    CATALOG,
}

/**
 * 模型的计费单价，单位一律是「每百万 token」，币种由 [currency] 决定。
 *
 * 之所以挂在模型上而不是服务商上：中转站和官方站卖同一个 modelId，价格完全不同，
 * 同一个服务商下不同模型的单价也差很多。
 */
@Serializable
data class ModelPricing(
    /** 未命中缓存的输入单价（最终价）。 */
    val inputPerMillion: Double = 0.0,
    /** 缓存命中的输入单价；留 0 表示按 [inputPerMillion] 计。 */
    val cachedInputPerMillion: Double = 0.0,
    /** 输出单价（最终价）。 */
    val outputPerMillion: Double = 0.0,
    /** 币种符号前的标识，例如 CNY / USD。 */
    val currency: String = DEFAULT_CURRENCY,
    /**
     * 计价方式：
     * [MODE_MANUAL] 上面三档就是最终价；
     * [MODE_MULTIPLIER] 上面的三档忽略，按「基准价 × 倍率」算，`resolve()` 会换成最终价。
     */
    val mode: String = MODE_MANUAL,
    /** 倍率模式下的输入基准价；0 表示用内置官方参考价。 */
    val baseInputPerMillion: Double = 0.0,
    val baseCachedInputPerMillion: Double = 0.0,
    val baseOutputPerMillion: Double = 0.0,
    /** 倍率：0.6 表示 6 折，1.5 表示加价 50%。 */
    val multiplier: Double = 1.0,
) {
    val isMultiplierMode: Boolean get() = mode == MODE_MULTIPLIER

    val isConfigured: Boolean
        get() = if (isMultiplierMode) {
            multiplier > 0.0
        } else {
            inputPerMillion > 0.0 || cachedInputPerMillion > 0.0 || outputPerMillion > 0.0
        }

    /** 缓存命中价没单独填时按输入价算。 */
    val effectiveCachedInputPerMillion: Double
        get() = if (cachedInputPerMillion > 0.0) cachedInputPerMillion else inputPerMillion

    /**
     * 算出最终单价。
     *
     * 倍率模式下基准价优先取用户填的值，没填就用内置官方参考价；
     * 两者都没有时返回 null，表示这条配置算不出金额。
     */
    fun resolve(modelId: String): ModelPricing? {
        if (!isMultiplierMode) return this
        val official = OfficialModelPrices.find(modelId)
        val baseInput = baseInputPerMillion.takeIf { it > 0.0 } ?: official?.inputPerMillion
        val baseOutput = baseOutputPerMillion.takeIf { it > 0.0 } ?: official?.outputPerMillion
        if (baseInput == null || baseOutput == null) return null
        val baseCached = baseCachedInputPerMillion.takeIf { it > 0.0 }
            ?: official?.cachedInputPerMillion
            ?: baseInput
        val scale = multiplier.coerceAtLeast(0.0)
        val customBase = baseInputPerMillion > 0.0 || baseOutputPerMillion > 0.0
        return ModelPricing(
            inputPerMillion = baseInput * scale,
            cachedInputPerMillion = baseCached * scale,
            outputPerMillion = baseOutput * scale,
            currency = if (customBase) currency else official?.currency ?: currency,
        )
    }

    companion object {
        const val DEFAULT_CURRENCY = "CNY"
        const val MODE_MANUAL = "manual"
        const val MODE_MULTIPLIER = "multiplier"
        val CURRENCIES = listOf("CNY", "USD")
        val MODES = listOf(MODE_MANUAL, MODE_MULTIPLIER)
    }
}

/** 带模型 ID 的最终单价；倍率模式在这里换算成具体价格。 */
val Model.resolvedPricing: ModelPricing?
    get() = pricing?.resolve(modelId)
