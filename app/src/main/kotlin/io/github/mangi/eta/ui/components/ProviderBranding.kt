package io.github.mangi.eta.ui.components

import androidx.annotation.DrawableRes
import io.github.mangi.eta.R
import io.github.mangi.eta.data.model.ProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import io.github.mangi.eta.data.provider.ProviderSourceRegistry

@DrawableRes
internal fun providerBrandLogoRes(provider: ProviderSetting): Int? =
    providerBrandLogoRes(ProviderSourceRegistry.resolve(provider))

@DrawableRes
internal fun providerBrandLogoRes(sourceType: String): Int? =
    when (ProviderSourceRegistry.normalize(sourceType)) {
        ProviderSourceTypes.OPENAI -> R.drawable.provider_logo_openai
        ProviderSourceTypes.XAI -> R.drawable.model_logo_grok
        ProviderSourceTypes.GEMINI -> R.drawable.model_logo_gemini
        ProviderSourceTypes.ANTHROPIC -> R.drawable.provider_logo_anthropic
        ProviderSourceTypes.BAILIAN -> R.drawable.provider_logo_bailian
        ProviderSourceTypes.DEEPSEEK -> R.drawable.provider_logo_deepseek
        ProviderSourceTypes.VOLCENGINE -> R.drawable.model_logo_doubao
        ProviderSourceTypes.ZHIPU -> R.drawable.model_logo_zai
        ProviderSourceTypes.HUNYUAN -> R.drawable.model_logo_hunyuan
        ProviderSourceTypes.MOONSHOT -> R.drawable.provider_logo_kimi
        ProviderSourceTypes.MIMO -> R.drawable.provider_logo_mimo
        ProviderSourceTypes.MINIMAX -> R.drawable.provider_logo_minimax
        ProviderSourceTypes.STEPFUN -> R.drawable.provider_logo_stepfun
        ProviderSourceTypes.SILICONFLOW -> R.drawable.provider_logo_siliconflow
        ProviderSourceTypes.OPENROUTER -> R.drawable.provider_logo_openrouter
        ProviderSourceTypes.MAGPIE -> R.drawable.provider_logo_magpie
        else -> null
    }

@DrawableRes
internal fun modelBrandLogoRes(modelId: String): Int? {
    val normalized = modelId.trim().lowercase()
    if (normalized.isEmpty()) return null
    return MODEL_BRAND_RULES.firstOrNull { it.pattern.containsMatchIn(normalized) }?.logo
}

/**
 * 优先按 `modelId` 识别模型原厂图标；当平台使用不透明内部代号（如 `qoder/jmodel`、`ep-xxx`）时，
 * 回退解析 `displayName`，最后才回退到提供商图标（如路由组 `group/...` 展示 Magpie 图标）。
 */
@DrawableRes
internal fun modelOrProviderBrandLogoRes(
    modelId: String?,
    sourceType: String?,
    displayName: String? = null,
): Int? =
    modelId?.let(::modelBrandLogoRes)
        ?: displayName?.let(::modelBrandLogoRes)
        ?: sourceType?.let(::providerBrandLogoRes)

private data class ModelBrandRule(
    @param:DrawableRes val logo: Int,
    val pattern: Regex,
)

private const val LEFT_BOUNDARY = "(?:^|[/_:.\\s(\\[-])"
private const val RIGHT_BOUNDARY = "(?:$|[/_:.\\s)\\]-]|\\d)"

private val MODEL_BRAND_RULES = listOf(
    // DeepSeek 优先于 Qwen/Meta，避免 deepseek-r1-distill-qwen / llama 被蒸馏底座抢占。
    ModelBrandRule(R.drawable.provider_logo_deepseek, modelFamilyPattern("deepseek")),
    ModelBrandRule(
        logo = R.drawable.provider_logo_openai,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:(?:gpt|chatgpt|codex)$RIGHT_BOUNDARY|o[1-9](?:$|[/_:.\\s)\\]-]))",
        ),
    ),
    ModelBrandRule(
        logo = R.drawable.model_logo_claude,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:claude$RIGHT_BOUNDARY|(?:opus|sonnet|haiku|fable|mythos)[-_.\\s]?\\d)",
        ),
    ),
    ModelBrandRule(R.drawable.provider_logo_kimi, modelFamilyPattern("kimi", "moonshot")),
    ModelBrandRule(R.drawable.model_logo_qwen, modelFamilyPattern("qwen", "qwq", "qvq")),
    ModelBrandRule(R.drawable.provider_logo_mimo, modelFamilyPattern("mimo")),
    ModelBrandRule(R.drawable.provider_logo_minimax, modelFamilyPattern("minimax", "abab")),
    ModelBrandRule(
        logo = R.drawable.provider_logo_stepfun,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:(?:stepfun|stepaudio)$RIGHT_BOUNDARY|step[-_.\\s]?\\d)",
        ),
    ),
    // 智谱 GLM 4 代及以后（含 GLM-5/6/… 与 zai-glm）统一使用 Z.ai 图标，更早代与 ChatGLM 保留旧标。
    ModelBrandRule(
        logo = R.drawable.model_logo_zai,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:glm[-_.\\s]?[4-9]\\d*(?:v)?(?:$|[/_:.\\s)\\]-])|zai[-_.\\s]?glm$RIGHT_BOUNDARY|z\\.ai(?:$|[/_:.\\s)\\]-]))",
        ),
    ),
    ModelBrandRule(R.drawable.model_logo_chatglm, modelFamilyPattern("glm", "chatglm")),
    ModelBrandRule(R.drawable.model_logo_gemini, modelFamilyPattern("gemini")),
    ModelBrandRule(R.drawable.model_logo_gemma, modelFamilyPattern("gemma")),
    ModelBrandRule(R.drawable.model_logo_grok, modelFamilyPattern("grok")),
    ModelBrandRule(
        logo = R.drawable.model_logo_meta,
        pattern = Regex("$LEFT_BOUNDARY(?:llama$RIGHT_BOUNDARY|muse[-_.\\s]?spark$RIGHT_BOUNDARY)"),
    ),
    ModelBrandRule(
        logo = R.drawable.model_logo_mistral,
        pattern = modelFamilyPattern(
            "mistral",
            "mixtral",
            "codestral",
            "devstral",
            "magistral",
            "pixtral",
            "ministral",
            "voxtral",
        ),
    ),
    ModelBrandRule(
        logo = R.drawable.model_logo_doubao,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:doubao$RIGHT_BOUNDARY|seed[-_.\\s]?(?:\\d|(?:pro|lite|mini|flash|code|coder|thinking|vision|evolving|character)(?:$|[/_:.\\s)\\]-])))",
        ),
    ),
    // 腾讯混元：兼容 hunyuan 全称与 4 代官方简称 Hy4 / hy4flash，严格限定数字后缀避免误伤 hydrogen/hybrid。
    ModelBrandRule(
        logo = R.drawable.model_logo_hunyuan,
        pattern = Regex(
            "$LEFT_BOUNDARY(?:hunyuan$RIGHT_BOUNDARY|hy[-_.\\s]?\\d+(?:\\.\\d+)?(?:$|[/_:.\\s)\\]-]|flash|pro|lite|mini|turbo|max|preview|vision|standard|large))",
        ),
    ),
    ModelBrandRule(R.drawable.model_logo_yi, modelFamilyPattern("yi")),
)

/**
 * 返回模型所属品牌的唯一标识与名称（复用 MODEL_BRAND_RULES 规则顺序与图标）。
 * 未识别品牌时返回 "other"（其他），便于在列表中聚类排列。
 */
internal data class ModelBrandTag(
    val key: String,
    val label: String,
    @param:DrawableRes val logo: Int?,
)

private data class ModelBrandGroupInfo(val key: String, val label: String)

private val MODEL_BRAND_GROUP_INFO = mapOf(
    R.drawable.provider_logo_deepseek to ModelBrandGroupInfo("deepseek", "DeepSeek"),
    R.drawable.provider_logo_openai to ModelBrandGroupInfo("openai", "OpenAI"),
    R.drawable.model_logo_claude to ModelBrandGroupInfo("claude", "Claude"),
    R.drawable.provider_logo_kimi to ModelBrandGroupInfo("kimi", "Kimi"),
    R.drawable.model_logo_qwen to ModelBrandGroupInfo("qwen", "通义千问"),
    R.drawable.provider_logo_mimo to ModelBrandGroupInfo("mimo", "小米 MiMo"),
    R.drawable.provider_logo_minimax to ModelBrandGroupInfo("minimax", "MiniMax"),
    R.drawable.provider_logo_stepfun to ModelBrandGroupInfo("stepfun", "阶跃星辰"),
    // 智谱 Z.ai 系（GLM-4/5…）与早期 ChatGLM 统一归为「智谱（GLM）」，key 相同合到同一组。
    R.drawable.model_logo_zai to ModelBrandGroupInfo("zhipu_glm", "智谱（GLM）"),
    R.drawable.model_logo_chatglm to ModelBrandGroupInfo("zhipu_glm", "智谱（GLM）"),
    R.drawable.model_logo_gemini to ModelBrandGroupInfo("gemini", "Gemini"),
    R.drawable.model_logo_gemma to ModelBrandGroupInfo("gemma", "Gemma"),
    R.drawable.model_logo_grok to ModelBrandGroupInfo("grok", "Grok"),
    R.drawable.model_logo_meta to ModelBrandGroupInfo("meta", "Llama"),
    R.drawable.model_logo_mistral to ModelBrandGroupInfo("mistral", "Mistral"),
    R.drawable.model_logo_doubao to ModelBrandGroupInfo("doubao", "豆包"),
    R.drawable.model_logo_hunyuan to ModelBrandGroupInfo("hunyuan", "混元"),
    R.drawable.model_logo_yi to ModelBrandGroupInfo("yi", "零一万物"),
)

internal fun modelBrandTagOf(modelId: String?, displayName: String? = null): ModelBrandTag {
    val rule = listOfNotNull(modelId, displayName).firstNotNullOfOrNull { text ->
        MODEL_BRAND_RULES.firstOrNull { it.pattern.containsMatchIn(text.lowercase()) }
    }
    if (rule == null) return ModelBrandTag("other", "其他", null)
    val info = MODEL_BRAND_GROUP_INFO[rule.logo] ?: ModelBrandGroupInfo("other", "其他")
    return ModelBrandTag(info.key, info.label, rule.logo)
}

private fun modelFamilyPattern(vararg names: String): Regex {
    val alternatives = names.joinToString("|") { Regex.escape(it) }
    return Regex("$LEFT_BOUNDARY(?:$alternatives)$RIGHT_BOUNDARY")
}
