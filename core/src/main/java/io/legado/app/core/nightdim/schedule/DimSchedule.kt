package io.legado.app.core.nightdim.schedule

/**
 * 一条定时调光窗口；时间以“当天第几分钟”表示（0..1439），不依赖 java.time。
 */
data class DimSchedule(
    val startMinuteOfDay: Int, // 窗口起始分钟 0..1439。
    val endMinuteOfDay: Int,   // 窗口结束分钟 0..1439；start>end 表示跨零点。
    val level: Int             // 窗口内亮度 0..100。
)
