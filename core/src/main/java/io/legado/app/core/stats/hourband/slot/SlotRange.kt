package io.legado.app.core.stats.hourband.slot

/**
 * 一段小时的闭区间：两端小时都含。
 *
 * 跨零点口径：`start > end` 视为夜间跨零段，拆成 `[start, 23]` 与 `[0, end]` 两段；
 * 包含判定、长度、分段都按跨零口径走。`start == end` 是单格段，不跨零。
 *
 * 为什么闭区间：阅读时段圈选（如「22:00–02:00」）端点整点都算在内，半开口径会丢边界格。
 *
 * @property start 起始小时 0..23
 * @property end 结束小时 0..23；小于 start 即跨零点
 */
data class SlotRange(
    val start: Int,
    val end: Int,
) {

    /** 是否跨零点（start > end）。 */
    val wrapsMidnight: Boolean = start > end

    /** 小时是否落在本段内；非法小时一律不算包含。 */
    fun contains(hour: Int): Boolean = when {
        !HourSlot.isValid(hour) -> false
        wrapsMidnight -> hour >= start || hour <= end
        else -> hour in start..end
    }

    /** 闭区间格数：普通段 end-start+1；跨零段 24-start + end+1。 */
    fun size(): Int =
        if (wrapsMidnight) HourSlot.SIZE - start + end + 1 else end - start + 1

    /** 拆成一段或两段闭区间；跨零返回 [start..23, 0..end]，否则单段。 */
    fun parts(): List<IntRange> =
        if (wrapsMidnight) listOf(start..HourSlot.SIZE - 1, 0..end) else listOf(start..end)

    companion object {

        /** 两端小时都合法才构造；任一越界返回 null（脏区间不进分布层）。 */
        fun of(start: Int, end: Int): SlotRange? =
            if (HourSlot.isValid(start) && HourSlot.isValid(end)) SlotRange(start, end) else null
    }
}
