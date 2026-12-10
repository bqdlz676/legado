package io.legado.app.core.nightdim.schedule

/**
 * 窗口归属判定；支持跨零点（start>end），时间比较全部基于当天分钟数。
 */
object DimWindowResolver {

    /**
     * @param s 定时窗口；start<=end 为同日区间，start>end 为跨夜区间。
     * @param minuteOfDay 待判定分钟 0..1439，越界按不在窗口处理。
     */
    fun contains(s: DimSchedule, minuteOfDay: Int): Boolean {
        if (minuteOfDay !in 0..1439) return false

        return if (s.startMinuteOfDay <= s.endMinuteOfDay) {
            // 同日窗口：闭区间 [start, end]，两端分钟都算窗内。
            minuteOfDay >= s.startMinuteOfDay && minuteOfDay <= s.endMinuteOfDay
        } else {
            // 跨零点：[start, 1439] ∪ [0, end]，两段都算窗内。
            minuteOfDay >= s.startMinuteOfDay || minuteOfDay <= s.endMinuteOfDay
        }
    }
}
