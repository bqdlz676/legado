package io.legado.app.ui2.sourcepage.state

import java.text.Collator
import java.util.Locale

/**
 * 书源启用态筛选三档：仅启用 / 仅停用 / 全部。
 * 纯枚举 + 纯函数，零 Compose 依赖；筛选与分组全程稳定排序，不改写原列表。
 */
enum class SourceFilterMode {
    /** 仅显示启用中的书源。 */
    Enabled,

    /** 仅显示已停用的书源。 */
    Disabled,

    /** 全部书源都显示，不做启用态分流。 */
    All,
}

/** 分组兜底键：分组名为空白时归入此组，避免屏上出现空分组头。 */
const val UNGROUPED: String = "未分组"

/**
 * 按 [mode] 筛出可见条目：
 * - [SourceFilterMode.Enabled]：保留 `enabled = true`；
 * - [SourceFilterMode.Disabled]：保留 `enabled = false`；
 * - [SourceFilterMode.All]：原样返回（同一实例，不复制）。
 * 空列表返回空表，不抛异常。
 */
fun apply(list: List<SourceItemUi>, mode: SourceFilterMode): List<SourceItemUi> = when (mode) {
    SourceFilterMode.Enabled -> list.filter { it.enabled }
    SourceFilterMode.Disabled -> list.filter { !it.enabled }
    SourceFilterMode.All -> list
}

/**
 * 按分组名归组：分组名去空白，空白归 [UNGROUPED]；
 * 组名按中文拼音字典序升序落表（与书源名排序口径一致），组内保持原列表相对顺序
 * （Kotlin 集合排序稳定）。空列表返回空 Map，不抛异常。
 */
fun groupBy(list: List<SourceItemUi>): Map<String, List<SourceItemUi>> {
    val buckets = LinkedHashMap<String, MutableList<SourceItemUi>>()
    for (item in list) {
        val key = item.group.trim().ifBlank { UNGROUPED }
        buckets.getOrPut(key) { mutableListOf() }.add(item)
    }
    val collator = Collator.getInstance(Locale.CHINA)
    return buckets.keys.sortedWith(collator).associateWith { buckets[it].orEmpty() }
}
