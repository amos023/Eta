package io.github.mangi.eta.ui.screens.providers

import java.text.Collator
import java.util.Locale

internal enum class ProviderAutoSortRule {
    NameAsc,
    NameDesc,
    ModelCountDesc,
    ModelCountAsc,
}

/**
 * 计算自动排序后的完整 provider id 列表。
 * 只重排 [targetIds] 子集内部的顺序并填回原槽位，其余 provider（如已禁用分组、纯生图分组）位置保持不变。
 */
internal fun computeAutoSortedProviderIds(
    allIdsInOrder: List<String>,
    targetIds: List<String>,
    modelCounts: Map<String, Int>,
    displayNames: Map<String, String>,
    rule: ProviderAutoSortRule,
    collator: Collator = Collator.getInstance(Locale.CHINA),
): List<String> {
    val targetSet = targetIds.toSet()
    val targets = allIdsInOrder.filter { it in targetSet }
    if (targets.size <= 1) return allIdsInOrder

    fun compareByName(a: String, b: String): Int =
        collator.compare(displayNames[a].orEmpty(), displayNames[b].orEmpty())

    val comparator: Comparator<String> = when (rule) {
        ProviderAutoSortRule.NameAsc -> Comparator { a, b ->
            compareByName(a, b).let { if (it != 0) it else a.compareTo(b) }
        }
        ProviderAutoSortRule.NameDesc -> Comparator { a, b ->
            compareByName(b, a).let { if (it != 0) it else a.compareTo(b) }
        }
        ProviderAutoSortRule.ModelCountDesc -> Comparator { a, b ->
            val byCount = (modelCounts[b] ?: 0).compareTo(modelCounts[a] ?: 0)
            if (byCount != 0) byCount else compareByName(a, b).let { if (it != 0) it else a.compareTo(b) }
        }
        ProviderAutoSortRule.ModelCountAsc -> Comparator { a, b ->
            val byCount = (modelCounts[a] ?: 0).compareTo(modelCounts[b] ?: 0)
            if (byCount != 0) byCount else compareByName(a, b).let { if (it != 0) it else a.compareTo(b) }
        }
    }

    val sortedTargets = targets.sortedWith(comparator)
    val iterator = sortedTargets.iterator()
    return allIdsInOrder.map { id -> if (id in targetSet) iterator.next() else id }
}
