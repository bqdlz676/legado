package io.legado.app.core.stats.heat.streak

import io.legado.app.core.stats.heat.day.DayKey
import java.util.TreeMap

/**
 * 一笔日读数（连续段扫描层输入件）。
 *
 * @property day 当日日期
 * @property seconds 当日阅读秒数；负值按 0 参与判定，零读数断链
 */
data class DayAmount(
    val day: DayKey,
    val seconds: Long,
)

/**
 * 连续段扫描纯函数件：扫一段日读数，求当前连续 / 最长连续 / 截至日。
 *
 * 口径：
 * - 同日重复读数取最大（打平保留首现，确定性优先）；
 * - 零读数与负值按 0，不进正向集合，遇到即断链；
 * - 连续 = 相邻两日序数差 1；跨月 / 跨年不断链，只认序数；
 * - 当前连续从锚点日往回数：锚点当天有读则含当天；当天无读则看前一天（昨日有读仍算在续）；
 *   再往前断开即 0。锚点日由上层从 `nowMs` 经 `DayFromMs` 换算传入，本件不读系统钟。
 */
object StreakScan {

    /**
     * 扫描日读数列表。
     *
     * @param readings 日读数列表；同日重复取最大
     * @param anchorDay 判定当前连续所用的锚点日（通常为今天）
     */
    fun scan(readings: List<DayAmount>, anchorDay: DayKey): Streak {
        val byDay = TreeMap<DayKey, Long>()
        for (entry in readings) {
            val clamped = if (entry.seconds < 0L) 0L else entry.seconds
            val previous = byDay[entry.day]
            if (previous == null || clamped > previous) {
                byDay[entry.day] = clamped
            }
        }
        val positive = byDay.filterValues { it > 0L }.keys

        if (positive.isEmpty()) return Streak.EMPTY

        // 最长连续段：按日序遍历，相邻序数差 1 续段，否则重开。
        var longest = 0
        var run = 0
        var previous: DayKey? = null
        for (day in positive) {
            run = if (previous != null && previous.daysUntil(day) == 1L) run + 1 else 1
            if (run > longest) longest = run
            previous = day
        }

        // 当前连续：锚点当天无读则退到前一天；再断即 0。
        var cursor = anchorDay
        if (!positive.contains(cursor)) {
            cursor = cursor.plusDays(-1)
        }
        var current = 0
        while (positive.contains(cursor)) {
            current += 1
            cursor = cursor.plusDays(-1)
        }

        return Streak(current = current, longest = longest, until = positive.maxOrNull())
    }
}
