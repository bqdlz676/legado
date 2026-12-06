package io.legado.app.core.stats.heat.day

/**
 * 一段闭合日期区间（含起止两天）。
 *
 * 为什么区间单独成件：网格补零、连续段截断、日均口径都要反复判定"某日是否落在区间内"，
 * 把起止两件与天数/迭代序收拢在一处，避免三处各写一遍比较条件导致口径漂移。
 *
 * @property start 区间起点（含）
 * @property end 区间终点（含）；构造要求不早于起点，反转区间走 [of] 工厂返回 null
 */
data class DayRange(val start: DayKey, val end: DayKey) {

    init {
        require(!end.isBefore(start)) { "区间起点晚于终点：$start > $end" }
    }

    /** 某日是否落在闭合区间内（两端都算）。 */
    fun contains(key: DayKey): Boolean = !key.isBefore(start) && !key.isAfter(end)

    /** 区间天数，含起止两端；单日区间为 1。 */
    fun size(): Int = (start.daysUntil(end)).toInt() + 1

    /** 迭代序：从起点到终点升序排列的全部日期，逐日推进，不漏不重。 */
    fun days(): List<DayKey> {
        val count = size()
        return ArrayList<DayKey>(count).apply {
            for (i in 0 until count) add(start.plusDays(i.toLong()))
        }
    }

    companion object {

        /** 工厂：起点晚于终点返回 null，不抛异常；合法则包成 [DayRange]。 */
        fun of(start: DayKey, end: DayKey): DayRange? =
            if (end.isBefore(start)) null else DayRange(start, end)
    }
}
