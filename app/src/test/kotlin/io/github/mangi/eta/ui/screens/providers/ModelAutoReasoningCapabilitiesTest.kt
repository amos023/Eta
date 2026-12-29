package io.github.mangi.eta.ui.screens.providers

import io.github.mangi.eta.data.model.GeminiProviderSetting
import io.github.mangi.eta.data.provider.OfficialModelCatalog
import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.ModelReasoningCapabilities
import io.github.mangi.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import io.github.mangi.eta.data.model.ReasoningEffort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModelAutoReasoningCapabilitiesTest {
    @Test
    fun unprofiledDeepSeekModelGetsCatalogEfforts() {
        val provider = provider(sourceType = ProviderSourceTypes.DEEPSEEK)
        val model = Model(id = "m1", modelId = "deepseek-v4-pro", displayName = "DS")

        val caps = resolveModelAutoReasoningCapabilities(provider, model, "deepseek-v4-pro")

        assertEquals(
            listOf(ReasoningEffort.OFF, ReasoningEffort.DEFAULT, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            caps.selectableEfforts,
        )
        assertEquals(ReasoningEffort.HIGH, caps.defaultEffort)
    }

    @Test
    fun mandatoryKimiModelExcludesOffAndUsesOwnDefaultEffort() {
        val provider = provider(sourceType = ProviderSourceTypes.MOONSHOT)
        val model = Model(id = "m2", modelId = "kimi-k3", displayName = "K3")

        val caps = resolveModelAutoReasoningCapabilities(provider, model, model.modelId)

        assertEquals(
            listOf(ReasoningEffort.DEFAULT, ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            caps.selectableEfforts,
        )
        assertEquals(ReasoningEffort.MAX, caps.defaultEffort)
    }

    @Test
    fun currentInputModelIdOverridesStaleSavedId() {
        val provider = provider(sourceType = ProviderSourceTypes.ZHIPU)
        val model = Model(id = "m3", modelId = "glm-5.2", displayName = "GLM")

        val caps = resolveModelAutoReasoningCapabilities(provider, model, "  glm-5.4  ")

        // glm-5.4 强制思考（mandatory），切换输入框模型名后不能沿用旧模型的可关闭档位。
        assertEquals(
            listOf(ReasoningEffort.DEFAULT, ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            caps.selectableEfforts,
        )
    }

    @Test
    fun storedCapabilitiesTakePriorityOverCatalogGuess() {
        val provider = provider(sourceType = ProviderSourceTypes.OPENAI)
        val stored = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW),
            canDisable = true,
        )
        val model = Model(
            id = "m4",
            modelId = "gpt-5.5",
            displayName = "GPT",
            reasoningCapabilities = stored,
        )

        val caps = resolveModelAutoReasoningCapabilities(provider, model, model.modelId)

        assertEquals(listOf(ReasoningEffort.OFF, ReasoningEffort.DEFAULT, ReasoningEffort.LOW), caps.selectableEfforts)
    }

    @Test
    fun geminiKnownModelGetsItsConfigurableLevels() {
        val provider = GeminiProviderSetting(id = "g1", name = "Gemini")
        val model = Model(id = "m5", modelId = "gemini-3.8-flash", displayName = "GFlash")

        val caps = resolveModelAutoReasoningCapabilities(provider, model, model.modelId)

        assertEquals(
            listOf(ReasoningEffort.DEFAULT, ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            caps.selectableEfforts,
        )
    }


    @Test
    fun customGatewayModelsGetPresetContextWindowAndThinkingLevels() {
        // 截图里「天枢-国模」是 custom 来源，手动添加的 DeepSeek 型号（含日期快照后缀）都应识别上下文与思考。
        val gateway = provider(sourceType = ProviderSourceTypes.CUSTOM)
        val pro = Model(id = "p", modelId = "deepseek-v4-pro", displayName = "deepseek-v4-pro")
        val flash = Model(id = "f", modelId = "deepseek-v4.1-flash", displayName = "deepseek-v4.1-flash")
        val flash1017 = Model(id = "f1", modelId = "deepseek-v4.1-flash-1017", displayName = "deepseek-v4.1-flash-1017")
        val flash1214 = Model(id = "f2", modelId = "deepseek-v4.1-flash-1214", displayName = "deepseek-v4.1-flash-1214")

        assertEquals(1_048_576, pro.effectiveContextWindow)
        assertEquals(1_000_000, flash.effectiveContextWindow)
        assertEquals(1_000_000, flash1017.effectiveContextWindow)
        assertEquals(1_000_000, flash1214.effectiveContextWindow)

        for (id in listOf(pro.modelId, flash.modelId, flash1017.modelId, flash1214.modelId)) {
            assertEquals(true, OfficialModelCatalog.presetModelFor(id)?.reasoning)
            val caps = resolveModelAutoReasoningCapabilities(gateway, Model(id = id, modelId = id, displayName = id), id)
            assertTrue(caps.supportedEfforts.isNotEmpty(), "expected catalog efforts for $id, got $caps")
            assertTrue(caps.selectableEfforts.contains(ReasoningEffort.HIGH) || caps.defaultEffort != null)
        }
    }

    @Test
    fun explicitContextOverrideStillBeatsPresetFallback() {
        val m = Model(
            id = "o",
            modelId = "deepseek-v4.1-flash-1214",
            displayName = "DS",
            contextWindowOverride = 200_000,
        )
        assertEquals(200_000, m.effectiveContextWindow)
        assertEquals(null, OfficialModelCatalog.presetModelFor("deepseek-unknown-model-1017")?.contextWindow)
    }


    @Test
    fun familyContextFallbackCoversNonDeepSeekBrands() {
        assertEquals(1_050_000, Model(id = "a", modelId = "gpt-6.1-sol-20270101", displayName = "A").effectiveContextWindow)
        assertEquals(1_048_576, Model(id = "b", modelId = "gemini-4-flash-custom", displayName = "B").effectiveContextWindow)
        assertEquals(1_000_000, Model(id = "c", modelId = "glm-5.3-air", displayName = "C").effectiveContextWindow)
        // 未识别的老型号不乱填猜测值，保持 null。
        assertEquals(null, Model(id = "d", modelId = "some-unknown-model-x", displayName = "D").effectiveContextWindow)
    }


    @Test
    fun newFamilyVariantsGetThinkingBadgeFlagLevelsAndContext() {
        val gateway = provider(sourceType = ProviderSourceTypes.CUSTOM)
        val cases = mapOf(
            "kimi-k3.1-pro" to listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            "kimi-k3.2-flash" to listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            "qwen4-max" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
        )
        for ((id, expectedLevels) in cases) {
            val m = Model(id = id, modelId = id, displayName = id)
            assertEquals(true, m.supportsReasoning, "supportsReasoning tag flag for $id")
            assertEquals(true, m.effectiveContextWindow != null, "context not null for $id")
            val caps = resolveModelAutoReasoningCapabilities(gateway, m, id)
            assertEquals(expectedLevels, caps.supportedEfforts, "levels for $id")
        }
        val mm = Model(id = "mm", modelId = "minimax-m4", displayName = "minimax-m4")
        assertEquals(true, mm.supportsReasoning)
        assertEquals(1_000_000, mm.effectiveContextWindow)
        val mmCaps = resolveModelAutoReasoningCapabilities(gateway, mm, mm.modelId)
        assertEquals(listOf(ReasoningEffort.DEFAULT), mmCaps.selectableEfforts)
    }

    private fun provider(sourceType: String) = OpenAiCompatibleProviderSetting(
        id = "p1",
        name = "P1",
        baseUrl = "https://example.invalid/v1",
        sourceType = sourceType,
        apiKey = "key",
    )
}
