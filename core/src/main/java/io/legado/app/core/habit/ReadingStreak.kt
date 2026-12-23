package io.legado.app.core.habit

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * FU-262 阅读计时（自然周）纯计算内核（纯 JVM，零平台依赖；不读系统时钟，`nowMs` 一律入参）。
 *
 * 〔口径冻结〕
 * - 周起点固定为**周一 00:00 本地**；本地日界由 [zoneId] 决定（UTC 与 +08:00 同一时刻可能落在
 *   不同周，归属以本地日历为准）。
 * - 跨周 / 跨日区间**先按本地日切分，再把当日片段归入所在周**；禁止把整段时长整体计入某一周。
 * - 片段时长按整分钟向下取整（不足 1 分钟不计）；同一周内多片段累加求和。
 * - `endMs <= startMs` 的非法区间整段丢弃，并把丢弃条数计入 [StreakResult.droppedIntervals] 返回。
 * - 当前连续：从 `nowMs` 所在周起，往前一周一周数，遇无数据周即断；当前周无数据则当前连续为 0。
 * - 最长连续：有数据周按周序排，相邻周序差 1 视为相接，取最长一段。
 *
 * 本件纯函数、确定性：同入参两次调用结果一致；无 I/O、无线程、无可变全局、无随机。
 */
object ReadingStreak {

    /** 单分钟毫秒数。 */
    private const val MINUTE_MS: Long = 60_000L

    /**
     * 汇总区间为自然周统计。
     *
     * @param intervals 阅读区间（epoch 毫秒，调用方注入）。
     * @param zoneId 时区标识（如 `UTC`、`Asia/Shanghai`、`+08:00`），决定本地日界。
     * @param nowMs 当前时刻（epoch 毫秒，入参注入；内核不读系统时钟）。
     * @return [StreakResult]：按周升序的周统计、当前连续周数、最长连续周数、丢弃非法区间数。
     */
    fun compute(intervals: List<Interval>, zoneId: String, nowMs: Long): StreakResult {
        val zone = ZoneId.of(zoneId)
        var dropped = 0
        val minutesByWeek = HashMap<Long, Int>()

        for (interval in intervals) {
            if (interval.endMs <= interval.startMs) {
                dropped++
                continue
            }
            accumulateByLocalDay(interval, zone, minutesByWeek)
        }

        val weeks = minutesByWeek.entries
            .sortedBy { it.key }
            .map { WeekStat(it.key, it.value) }

        val nowWeekStart = mondayStartOf(nowMs, zone)
        val current = currentStreak(nowWeekStart, minutesByWeek.keys, zone)
        val longest = longestRun(weeks, zone)

        return StreakResult(
            weeks = weeks,
            currentStreak = current,
            longestStreak = longest,
            droppedIntervals = dropped,
        )
    }

    /** 按本地日把区间切段，每段按整分钟归入所在周；跨日 / 跨周不在此整段归并。 */
    private fun accumulateByLocalDay(
        interval: Interval,
        zone: ZoneId,
        out: MutableMap<Long, Int>,
    ) {
        var date = Instant.ofEpochMilli(interval.startMs).atZone(zone).toLocalDate()
        val endDate = Instant.ofEpochMilli(interval.endMs).atZone(zone).toLocalDate()

        while (!date.isAfter(endDate)) {
            val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val clipStart = maxOf(interval.startMs, dayStart)
            val clipEnd = minOf(interval.endMs, dayEnd)

            if (clipEnd > clipStart) {
                val minutes = ((clipEnd - clipStart) / MINUTE_MS).toInt()
                if (minutes > 0) {
                    val weekStart = mondayStartOf(date, zone)
                    out[weekStart] = (out[weekStart] ?: 0) + minutes
                }
            }
            date = date.plusDays(1)
        }
    }

    /** 某时刻所在周的周一 00:00（epoch 毫秒，本地时区）。 */
    private fun mondayStartOf(ms: Long, zone: ZoneId): Long =
        mondayStartOf(Instant.ofEpochMilli(ms).atZone(zone).toLocalDate(), zone)

    /** 某本地日期所在周的周一 00:00。 */
    private fun mondayStartOf(date: LocalDate, zone: ZoneId): Long =
        date.with(DayOfWeek.MONDAY).atStartOfDay(zone).toInstant().toEpochMilli()

    /** 周序号：周一的 epoch 日序整除 7；相邻周一序差恰为 1。 */
    private fun weekOrdinal(weekStartMs: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(weekStartMs).atZone(zone).toLocalDate().toEpochDay() / 7

    /** 当前连续：自 `nowWeekStart` 对应周向前数，遇缺周即断。 */
    private fun currentStreak(nowWeekStart: Long, present: Set<Long>, zone: ZoneId): Int {
        val presentOrdinals = present.map { weekOrdinal(it, zone) }.toSet()
        var ordinal = weekOrdinal(nowWeekStart, zone)
        var count = 0
        while (presentOrdinals.contains(ordinal)) {
            count++
            ordinal--
        }
        return count
    }

    /** 最长连续：周序升序后，相邻差 1 相接，取最长段；无数据周返回 0。 */
    private fun longestRun(weeks: List<WeekStat>, zone: ZoneId): Int {
        if (weeks.isEmpty()) return 0
        val ordinals = weeks.map { weekOrdinal(it.weekStartMs, zone) }.sorted()
        var best = 1
        var run = 1
        for (i in 1 until ordinals.size) {
            run = if (ordinals[i] == ordinals[i - 1] + 1) run + 1 else 1
            best = maxOf(best, run)
        }
        return best
    }
}

/**
 * 一段阅读时长（不可变纯数据；非法判定见 [ReadingStreak] 口径）。
 * @param startMs 开始时刻（epoch 毫秒）。
 * @param endMs 结束时刻（epoch 毫秒）；`<= startMs` 视为非法丢弃。
 */
data class Interval(val startMs: Long, val endMs: Long)

/**
 * 单周阅读统计（不可变纯数据）。
 * @param weekStartMs 本周一 00:00（epoch 毫秒，本地时区）。
 * @param minutes 本周累计阅读整分钟数。
 */
data class WeekStat(val weekStartMs: Long, val minutes: Int)

/**
 * 阅读计时汇总结果（不可变纯数据）。
 * @param weeks 按周起点升序的周统计。
 * @param currentStreak 当前连续有数据周数（自 `nowMs` 所在周向前）。
 * @param longestStreak 历史最长连续有数据周数。
 * @param droppedIntervals 被丢弃的非法区间条数（`endMs <= startMs`）。
 */
data class StreakResult(
    val weeks: List<WeekStat>,
    val currentStreak: Int,
    val longestStreak: Int,
    val droppedIntervals: Int,
)
