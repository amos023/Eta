package io.github.mangi.eta.ui.screens.providers

import java.text.Collator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderAutoSortTest {
    private val collator: Collator = Collator.getInstance(Locale.CHINA)

    private fun sort(
        all: List<String>,
        targets: List<String> = all,
        counts: Map<String, Int> = emptyMap(),
        names: Map<String, String> = emptyMap(),
        rule: ProviderAutoSortRule,
    ): List<String> = computeAutoSortedProviderIds(
        allIdsInOrder = all,
        targetIds = targets,
        modelCounts = counts,
        displayNames = names,
        rule = rule,
        collator = collator,
    )

    @Test
    fun nameSortOrdersChineseByPinyinAndEnglishAlphabetically() {
        val all = listOf('a', 'b', 'c', 'd')
        val names = mapOf('a' to '天枢', 'b' to 'DeepSeek', 'c' to '基元律动', 'd' to '反代')
        assertEquals(
            listOf('b', 'd', 'c', 'a'),
            sort(all, names = names, rule = ProviderAutoSortRule.NameAsc),
        )
        assertEquals(
            listOf('a', 'c', 'd', 'b'),
            sort(all, names = names, rule = ProviderAutoSortRule.NameDesc),
        )
    }

    @Test
    fun modelCountSortBreaksTiesByName() {
        val all = listOf('x', 'y', 'z', 'w')
        val counts = mapOf('x' to 4, 'y' to 2, 'z' to 4, 'w' to 1)
        val names = mapOf('x' to 'Beta', 'y' to 'Gamma', 'z' to 'Alpha', 'w' to 'One')
        assertEquals(
            listOf('z', 'x', 'y', 'w'),
            sort(all, counts = counts, names = names, rule = ProviderAutoSortRule.ModelCountDesc),
        )
        assertEquals(
            listOf('w', 'y', 'z', 'x'),
            sort(all, counts = counts, names = names, rule = ProviderAutoSortRule.ModelCountAsc),
        )
    }

    @Test
    fun nonTargetProvidersKeepTheirOriginalSlots() {
        val all = listOf('enabledB', 'disabled1', 'enabledA', 'imageOnly1', 'enabledC', 'disabled2')
        val targets = listOf('enabledB', 'enabledA', 'enabledC')
        val names = mapOf('enabledB' to 'B', 'enabledA' to 'A', 'enabledC' to 'C')
        val result = sort(all, targets = targets, names = names, rule = ProviderAutoSortRule.NameAsc)
        assertEquals(
            listOf('enabledA', 'disabled1', 'enabledB', 'imageOnly1', 'enabledC', 'disabled2'),
            result,
        )
        assertEquals(all.sorted(), result.sorted())
    }

    @Test
    fun zeroOrOneTargetIsNoop() {
        val all = listOf('a', 'b')
        assertEquals(all, sort(all, targets = listOf('b'), rule = ProviderAutoSortRule.NameAsc))
        assertEquals(all, sort(all, targets = emptyList(), rule = ProviderAutoSortRule.NameAsc))
    }
}
