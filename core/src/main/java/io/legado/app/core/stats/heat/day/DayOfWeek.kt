package io.legado.app.core.stats.heat.day

/**
 * 星期换算纯函数件。
 *
 * 口径固定：0 = 周日 … 6 = 周六（与既有 `WeekAnchor.SUNDAY` 行序 `value % 7` 一致），
 * 本层不再提供另一种锚点；切换周一首行由网格层在排坐标时做偏移，不改这里的取值。
 *
 * 算法：以 1970-01-01（周四，周日口径下 = 4）为锚，按日序数平移取模 7；等价整数算法，
 * 不引蔡勒公式之外的日期库，负数序数先归一再取模。
 */
object DayOfWeek {

    /** 1970-01-01 在周日口径下是周四。 */
    private const val ANCHOR_DOW: Int = 4

    /** 周日。 */
    const val SUNDAY: Int = 0

    /** 周六。 */
    const val SATURDAY: Int = 6

    /** 由日期算星期几：0=周日 … 6=周六。 */
    fun dayOfWeek(key: DayKey): Int {
        val raw = ((key.toEpochDay() % 7L) + ANCHOR_DOW) % 7
        val normalized = if (raw < 0) raw + 7 else raw
        return normalized.toInt()
    }

    /** 是否周末（周六或周日）；供视图层筛选用，不参与分档。 */
    fun isWeekend(key: DayKey): Boolean {
        val dow = dayOfWeek(key)
        return dow == SUNDAY || dow == SATURDAY
    }
}
