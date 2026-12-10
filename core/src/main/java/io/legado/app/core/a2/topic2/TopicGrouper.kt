package io.legado.app.core.a2.topic2

/**
 * 专题聚合核心件：条目按主题归并、去重合并与稳定排序都在这里裁定。
 *
 * 为什么存在：上层视图只关心「每个专题最后剩哪些条目」，归并口径必须由功能侧纯函数
 * 统一，避免专题卡片各写一套合并规则导致同名条目重复出现。本件不查远端、不读会话
 * 状态，同一输入两次调用分组顺序逐序一致。
 */
object TopicGrouper {

    /** 聚合条目（不可变纯数据）。 */
    data class TopicItem(
        val id: String,
        val topic: String,
        val weight: Int,
        val note: String,
    )

    /** 聚合回执三态。 */
    sealed interface GroupOutcome {

        /** 归并成功：按主题分组后的条目表，组内顺序稳定。 */
        data class Assumed(val groups: List<List<TopicItem>>) : GroupOutcome

        /** 部分条目缺主题 / 缺标识已剔除，回执带上剔除条数与剩余分组。 */
        data class Clamped(
            val groups: List<List<TopicItem>>,
            val droppedCount: Int,
        ) : GroupOutcome

        /** 整批输入非法：返回空表兜底，不抛异常、不返 null。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
            val fallback: List<TopicItem>,
        ) : GroupOutcome
    }

    /**
     * 把一批条目按主题归并；同主题内按权重降序、标识升序做稳定排序。
     *
     * 纯函数：不读随机源、不读时钟；条目缺标识或主题时先剔除，剩余再分组；
     * 一条有效条目都不剩时返回 [GroupOutcome.Invalid]。
     */
    fun group(items: List<TopicItem>): GroupOutcome {
        if (items.isEmpty()) {
            return GroupOutcome.Invalid(
                field = "items",
                rawValue = "",
                fallback = emptyList(),
            )
        }
        val valid = mutableListOf<TopicItem>()
        var dropped = 0
        for (item in items) {
            if (item.id.isBlank() || item.topic.isBlank()) {
                dropped += 1
                continue
            }
            valid.add(item)
        }
        if (valid.isEmpty()) {
            return GroupOutcome.Invalid(
                field = "items",
                rawValue = "all-invalid",
                fallback = emptyList(),
            )
        }
        val grouped: Map<String, List<TopicItem>> = valid.groupBy { it.topic }
        val groups = grouped.values.map { members -> stableSort(members) }
        return if (dropped > 0) {
            GroupOutcome.Clamped(groups = groups, droppedCount = dropped)
        } else {
            GroupOutcome.Assumed(groups = groups)
        }
    }

    /**
     * 合并两条同主题条目：权重相加，备注取并集，标识保留字典序较大者作为主标识。
     * 为什么在核心件内：去重合并是归并的第二支路，与分组共用同一批条目类型。
     */
    fun mergeDuplicates(left: TopicItem, right: TopicItem): TopicItem {
        val mergedWeight = left.weight + right.weight
        val mergedNote = mergeNotes(left.note, right.note)
        val mergedId = if (left.id >= right.id) left.id else right.id
        return TopicItem(
            id = mergedId,
            topic = left.topic,
            weight = mergedWeight,
            note = mergedNote,
        )
    }

    /**
     * 稳定排序：权重降序在前，同权重按标识升序；排序不改变等权条目之外的语义。
     * 为什么需要单独出口：列表页面与归并后处理都会复排，口径必须一致。
     */
    fun stableSort(items: List<TopicItem>): List<TopicItem> {
        return items.sortedWith(
            compareByDescending<TopicItem> { it.weight }.thenBy { it.id },
        )
    }

    /**
     * 取每个分组的首条作为代表项；分组为空表时返回空表，不猜代表。
     */
    fun representatives(groups: List<List<TopicItem>>): List<TopicItem> {
        if (groups.isEmpty()) return emptyList()
        return groups.mapNotNull { members -> members.firstOrNull() }
    }

    /**
     * 主题覆盖度：有效条目数 / 输入总数；输入为空时返回 0，不做除零。
     */
    fun coverageRatio(items: List<TopicItem>): Double {
        if (items.isEmpty()) return 0.0
        val validCount = items.count { it.id.isNotBlank() && it.topic.isNotBlank() }
        return validCount.toDouble() / items.size.toDouble()
    }

    /** 备注合并：两段非空备注用顿号连接；任一段为空时只保留另一段。 */
    private fun mergeNotes(left: String, right: String): String {
        val parts = mutableListOf<String>()
        if (left.isNotBlank()) parts.add(left.trim())
        if (right.isNotBlank()) parts.add(right.trim())
        return parts.joinToString("；")
    }
}
