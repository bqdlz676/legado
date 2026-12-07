package io.legado.app.core.host.heatday

/**
 * 连续阅读序列四态。
 * Ready：日序号严格连续且字段合法；Degraded：字段合法但日序有缺口；Empty：序列为空；
 * Failed：字段非法（负序号、负字数、重复或逆序）。为什么用 sealed：禁止 null 兜底。
 */
sealed interface HeatDayState {
    object Ready : HeatDayState
    object Degraded : HeatDayState
    object Empty : HeatDayState
    object Failed : HeatDayState
}

/** 单日记录：dayIndex 日序号，words 当日字数。 */
data class HeatDayEntry(val dayIndex: Int, val words: Int)

/**
 * 一段连续日序的阅读统计结果。
 * longestStreak：最长连续阅读天数；currentStreak：截至末日的当前连续天数；
 * hottestDayIndex / hottestWords：最热日（字数最多，并列取最早）；空序列用 -1/0 占位。
 */
data class HeatDayModel(
    val entries: List<HeatDayEntry>,
    val longestStreak: Int,
    val currentStreak: Int,
    val hottestDayIndex: Int,
    val hottestWords: Int,
    val readingDayCount: Int,
    val zeroDayCount: Int,
    val totalWords: Int,
    val state: HeatDayState,
)
