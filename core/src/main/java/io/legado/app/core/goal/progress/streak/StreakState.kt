package io.legado.app.core.goal.progress.streak

/**
 * 连续达成累计状态（不可变纯数据；计数器产出新状态，不就地改字段）。
 *
 * @param current 当前连续达成天数；断档清零。
 * @param longest 历史最长连续达成天数。
 * @param lastAchievedDayKey 最近一个达成日键；无达成记录为 `null`。
 * @param brokenDayKey 最近一次断档发生日键；断档清零时留断点，无断档为 `null`。
 * @param days 日键 → 是否达成的留痕表（按日归档，供回溯与重放）。
 */
data class StreakState(
    val current: Int,
    val longest: Int,
    val lastAchievedDayKey: Long?,
    val brokenDayKey: Long?,
    val days: Map<Long, Boolean>,
) {
    companion object {
        /** 空基线：连续全零、断点 `null`、留痕空表；首次计数从此起步。 */
        fun empty(): StreakState = StreakState(
            current = 0,
            longest = 0,
            lastAchievedDayKey = null,
            brokenDayKey = null,
            days = emptyMap(),
        )
    }
}
