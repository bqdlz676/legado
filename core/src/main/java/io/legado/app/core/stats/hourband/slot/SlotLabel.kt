package io.legado.app.core.stats.hourband.slot

/**
 * 小时格 → 展示串 的纯格式化件。
 *
 * 整点格标签补零成两位（`09:00`），对齐日历横轴等宽排版；区间串按圈选口径不补零，
 * 形如 `9:00–10:00`，跨零段同样直接首尾相连（`22:00–2:00`）。非法小时返 null，不吐占位串。
 */
object SlotLabel {

    /** 整点标签：两位小时补零 + `:00`；非法小时返回 null。 */
    fun hour(hour: Int): String? =
        if (HourSlot.isValid(hour)) "%02d:00".format(hour) else null

    /** 区间标签：`起:00–止:00`（en dash）；任一端非法返回 null。 */
    fun range(start: Int, end: Int): String? {
        if (!HourSlot.isValid(start) || !HourSlot.isValid(end)) return null
        return "%d:00–%d:00".format(start, end)
    }
}
