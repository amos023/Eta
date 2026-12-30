package io.github.mangi.eta.data.provider

import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.ModelReasoningCapabilities
import io.github.mangi.eta.data.model.ProviderSourceTypes
import io.github.mangi.eta.data.model.ReasoningEffort

internal object ReasoningCapabilityResolver {
    private val lowToMax = listOf(
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
        ReasoningEffort.MAX,
    )
    private val lowToXHigh = listOf(
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
    )

    fun resolve(
        sourceType: String,
        model: Model,
        inferExactCatalogModel: Boolean = false,
    ): ModelReasoningCapabilities? {
        if (model.effectiveReasoning == false) return null
        model.effectiveReasoningCapabilities?.let { return it }
        if (model.effectiveReasoning != true) {
            return crossBrandModelCapabilities(model.modelId)
                ?: if (inferExactCatalogModel) catalogCapabilities(sourceType, model.modelId) else null
                ?: presetCapabilities(model.modelId)
        }
        return catalogCapabilities(sourceType, model.modelId)
            ?: familyCapabilities(sourceType, model.modelId)
            ?: crossBrandModelCapabilities(model.modelId)
            ?: presetCapabilities(model.modelId)
            ?: ModelReasoningCapabilities(
                defaultEnabled = true,
                mandatory = true,
            )
    }

    fun catalogCapabilities(
        sourceType: String,
        modelId: String,
    ): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.OPENAI -> when {
                model == "gpt-6-astra" -> capabilities(lowToMax, mandatory = true)
                model == "gpt-6.1-sol" -> capabilities(
                    lowToMax, mandatory = true, defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-6-sol" || model == "gpt-6-luna" -> capabilities(
                    lowToMax,
                    canDisable = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-5.6" || model in setOf(
                    "gpt-5.6-sol", "gpt-5.6-terra", "gpt-5.6-luna",
                ) -> capabilities(
                    lowToMax,
                    canDisable = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-5.5" ->
                    capabilities(
                        lowToXHigh,
                        canDisable = true,
                        defaultEffort = ReasoningEffort.MEDIUM,
                    )
                else -> null
            }

            ProviderSourceTypes.GEMINI -> GeminiModelCapabilities.reasoningCapabilities(model)

            ProviderSourceTypes.ANTHROPIC -> when (model) {
                "claude-fable-5", "claude-fable-5-1" ->
                    capabilities(
                        lowToMax,
                        mandatory = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                "claude-opus-5-5" ->
                    capabilities(
                        lowToMax,
                        mandatory = true,
                        defaultEffort = ReasoningEffort.MEDIUM,
                    )
                "claude-opus-4-8", "claude-sonnet-5" ->
                    capabilities(
                        lowToMax,
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                else -> null
            }

            ProviderSourceTypes.BAILIAN -> when {
                model.startsWith("qwen4-") -> capabilities(
                    supported = listOf(
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.HIGH,
                    ),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("qwen3.8-") -> capabilities(
                    supported = listOf(
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.XHIGH,
                    ),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.XHIGH,
                )
                model.startsWith("qwen3.7-") -> capabilities(
                    supported = lowToMax,
                    canDisable = true,
                    supportsBudget = true,
                    maxBudgetTokens = 262_144,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model == "deepseek-v4.1-flash" || model.startsWith("deepseek-v4.1-flash-") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model == "kimi-k3" || model.startsWith("kimi-k3-") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.VOLCENGINE -> when {
                model.startsWith("doubao-seed-") -> capabilities(
                    supported = listOf(
                        ReasoningEffort.MINIMAL,
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.HIGH,
                    ),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                else -> null
            }

            ProviderSourceTypes.ZHIPU -> when {
                model == "glm-5.4" || model.startsWith("glm-5.4-") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("glm-5.2") || model.startsWith("glm-5.3") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("glm-5") ||
                    model.startsWith("glm-4.7") ||
                    model.startsWith("glm-4.6") ||
                    model.startsWith("glm-4.5") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.HUNYUAN -> when {
                model == "hy4" || model.startsWith("hy4-") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.DEEPSEEK -> when {
                model == "deepseek-flash" || model.startsWith("deepseek-flash-") ->
                    capabilities(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                model.startsWith("deepseek-v4-flash") || model.startsWith("deepseek-v4.1-flash") ->
                    capabilities(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                model.startsWith("deepseek-v4-pro") || model.startsWith("deepseek-v4.1-pro") ->
                    capabilities(
                        listOf(ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                else -> null
            }

            ProviderSourceTypes.MOONSHOT -> when {
                model.startsWith("kimi-k3") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") || model.startsWith("kimi-k2.5") ->
                    capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.MIMO -> when {
                model.startsWith("mimo-v2.5") || model.startsWith("mimo-v2.6") ->
                    capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.MINIMAX -> mandatoryDefault()
            ProviderSourceTypes.STEPFUN -> when {
                model == "step-5-preview" || model == "step-3.7-flash" -> capabilities(
                    listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model.startsWith("step-3.5-flash-2603") -> capabilities(
                    listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                    mandatory = true,
                )
                else -> mandatoryDefault()
            }

            else -> null
        }
    }

    /**
     * 按模型 ID 自身的品牌命名空间跨来源识别思考能力，与供应商 sourceType 解耦。
     * 供 custom/聚合网关下手动添加的型号、以及聊天运行时与模型列表统一判断。
     */
    /** 按官方模型目录兜底（支持带 -1214 等日期快照后缀的型号），与模型编辑页自动识别使用同一份能力表。 */
    private fun presetCapabilities(modelId: String): ModelReasoningCapabilities? =
        OfficialModelCatalog.presetModelFor(modelId)
            ?.takeIf { it.reasoning != false }
            ?.reasoningCapabilities
            ?.takeIf { it.supportedEfforts.isNotEmpty() || it.canDisable || it.mandatory }

    fun crossBrandModelCapabilities(modelId: String): ModelReasoningCapabilities? {
        val id = modelId.trim().lowercase()
        return when {
            id.startsWith("gpt-") -> catalogCapabilities(ProviderSourceTypes.OPENAI, id)
            id.startsWith("claude-") -> catalogCapabilities(ProviderSourceTypes.ANTHROPIC, id)
            id.startsWith("glm-") -> catalogCapabilities(ProviderSourceTypes.ZHIPU, id)
            id.startsWith("kimi-") -> catalogCapabilities(ProviderSourceTypes.MOONSHOT, id)
            id.startsWith("deepseek-") -> catalogCapabilities(ProviderSourceTypes.DEEPSEEK, id)
                ?: familyCapabilities(ProviderSourceTypes.DEEPSEEK, id)
            id.startsWith("qwen") -> catalogCapabilities(ProviderSourceTypes.BAILIAN, id)
            id.startsWith("doubao-") -> catalogCapabilities(ProviderSourceTypes.VOLCENGINE, id)
            id.startsWith("mimo-") -> catalogCapabilities(ProviderSourceTypes.MIMO, id)
            id.startsWith("minimax-") -> catalogCapabilities(ProviderSourceTypes.MINIMAX, id)
            id.startsWith("step-") -> catalogCapabilities(ProviderSourceTypes.STEPFUN, id)
            else -> null
        }
    }

    private fun familyCapabilities(
        sourceType: String,
        modelId: String,
    ): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.BAILIAN -> when {
                model.startsWith("qwen3.7-") -> catalogCapabilities(sourceType, model)
                model.startsWith("qwen3.8-") -> catalogCapabilities(sourceType, model)
                model == "deepseek-v4.1-flash" -> catalogCapabilities(sourceType, model)
                model == "kimi-k3" -> catalogCapabilities(sourceType, model)
                "deepseek" in model -> capabilities(
                    listOf(ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("kimi-k3") -> capabilities(
                    listOf(ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.DEEPSEEK,
            ProviderSourceTypes.MOONSHOT,
            ProviderSourceTypes.MIMO,
            ProviderSourceTypes.MINIMAX,
            ProviderSourceTypes.STEPFUN -> catalogCapabilities(sourceType, model)

            else -> null
        }
    }

    private fun mandatoryDefault() = ModelReasoningCapabilities(
        defaultEnabled = true,
        mandatory = true,
    )

    private fun capabilities(
        supported: List<ReasoningEffort>,
        canDisable: Boolean = false,
        mandatory: Boolean = false,
        supportsBudget: Boolean = false,
        maxBudgetTokens: Int? = null,
        defaultEffort: ReasoningEffort? = null,
    ) = ModelReasoningCapabilities(
        supportedEfforts = supported,
        defaultEffort = defaultEffort,
        defaultEnabled = true,
        mandatory = mandatory,
        canDisable = canDisable,
        supportsBudget = supportsBudget,
        maxBudgetTokens = maxBudgetTokens,
    )
}
