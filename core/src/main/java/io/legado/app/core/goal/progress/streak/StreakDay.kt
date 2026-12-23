package io.legado.app.core.goal.progress.streak

/**
 * 单日达成记录（不可变纯数据）。
 *
 * @param dayKey 本地日历日键 `yyyyMMdd`（由 [StreakCalendar] 产出）。
 * @param achieved 当日是否达成；未记录日不进本件，由判定面标 `NOT_RECORDED`。
 */
data class StreakDay(
    val dayKey: Long,
    val achieved: Boolean,
)
