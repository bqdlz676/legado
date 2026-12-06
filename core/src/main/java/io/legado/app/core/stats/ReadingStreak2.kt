package io.legado.app.core.stats

import kotlin.math.floor

/**
 * FU-262 阅读计时（自然周）纯 JVM 内核：给定阅读区间列表（start, end 毫秒）与周起始定义，
 * 按自然周聚合阅读分钟数，推演连续打卡周数与历史最长连续周数。
 *
 * 为什么归 core：周聚合、跨周切段、连续串推演都是给定纯数据后的规则裁决；本件不读系统时钟、
 * 不读全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。计时落库、提醒、多端同步归接线层。
 *
 * 〔与既有件分工〕
 * - 对 [WeeklyReadingAccumulator]：彼件按「时刻 + 单次时长」记录归周，同周去重 / 区间补零 /
 *   区间外留痕，不出连续周串；本件按「起止区间」入参，跨周区间**先按日切分再归周**，
 *   产出周分钟数与当前 / 最长连续周数。两件口径不同，互不回写，是否合并归 B 段裁决。
 * - 对 [ReadingStreakTracker]：彼件是日级打卡（达标阈值 / 补签 / 断签）；本件是周级计时，
 *   不设单日达标阈值、不做补签。
 *
 * 〔口径冻结〕
 * - 时区：偏移分钟数由入参注入，内核不调 `TimeZone.getDefault()`、不读默认时区；日界按
 *   本地墙钟平移后纯算术切分。
 * - 周起始：[weekStart] 0 = 周一 … 6 = 周日，默认周一（规矩总纲 P-19：周一—周日自然周，
 *   非滚动 7 天）；周锚点为该周起始日 00:00（本地）。
 * - 跨周 / 跨月 / 跨年区间：一律先落到所跨的每个本地日，再按日归周；**禁整段计入单一周**。
 * - 打卡周口径：该周聚合阅读毫秒数 > 0 即记为打卡周；分钟数为毫秒折算，保留两位小数。
 * - 非法输入（区间倒置 / 零时长 / 时刻为负 / 偏移越界 / 周起始越界）整批落 [StreakOutcome2.Invalid]，
 *   空表落 [StreakOutcome2.Empty]，禁 `null` 兜底、禁默认值兜底、禁静默择一。
 */
object ReadingStreak2 {

    /** 一日毫秒数（24 × 60 × 60 × 1000）；集中定义，周 / 日推算不散落魔法数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 一周天数：自然周 7 天。 */
    const val WEEK_DAYS: Int = 7

    /** 合法时区偏移下界（分钟）：UTC-12。 */
    const val MIN_OFFSET_MINUTES: Int = -720

    /** 合法时区偏移上界（分钟）：UTC+14。 */
    const val MAX_OFFSET_MINUTES: Int = 840

    /** 一周起始日序下界：0 = 周一。 */
    const val MIN_WEEK_START: Int = 0

    /** 一周起始日序上界：6 = 周日。 */
    const val MAX_WEEK_START: Int = 6

    /**
     * 一条阅读区间（不可变纯数据；裁决函数只读它，不就地改字段）。
     * @param startMs 区间起点（epoch 毫秒，有限非负）。
     * @param endMs 区间终点（epoch 毫秒，须 ≥ startMs；相等为零时长，判非法）。
     */
    data class ReadInterval(
        val startMs: Long,
        val endMs: Long,
    )

    /**
     * 单个自然周聚合桶（不可变）。
     * @param weekStartDayIndex 周起始日本地日序（自 1970-01-01 起的天数，纯序数，不渲染）。
     * @param weekLabel 周起始日标签 `yyyy-MM-dd`（本地墙钟），供回源与展示对照。
     * @param totalMs 本周聚合阅读毫秒数。
     * @param totalMinutes 本周聚合阅读分钟数（毫秒 / 60000，两位小数）。
     * @param checkIn true = 本周有阅读时长（打卡周）；false 仅兜底出现，正常桶恒为 true。
     */
    data class WeekBucket(
        val weekStartDayIndex: Long,
        val weekLabel: String,
        val totalMs: Long,
        val totalMinutes: Double,
        val checkIn: Boolean,
    )

    /**
     * 裁决封闭三态：有效出结果 / 空表 / 输入非法，互斥禁 `null`。
     */
    sealed interface StreakOutcome2 {

        /**
         * 有效裁决：周桶按周起始日升序；[currentStreakWeeks] 为截至最近打卡周的连续串，
         * [longestStreakWeeks] 为历史最长连续打卡周串；无打卡周时两者均为 0。
         */
        data class Valid(
            val weeks: List<WeekBucket>,
            val currentStreakWeeks: Int,
            val longestStreakWeeks: Int,
        ) : StreakOutcome2

        /** 区间列表为空：无任何周聚合口径可出。 */
        data class Empty(val reason: String) : StreakOutcome2

        /** 输入非法：区间倒置 / 零时长 / 时刻为负 / 偏移越界 / 周起始越界；不猜默认统计值。 */
        data class Invalid(val reason: String) : StreakOutcome2
    }

    /**
     * 聚合入口：区间列表 + 时区偏移 + 周起始 → 三态结论。纯函数，不读时钟、不抛运行时异常。
     *
     * @param intervals 阅读区间列表；顺序不限，出口周桶一律升序。
     * @param zoneOffsetMinutes 本地时区偏移（分钟）；合法区间 [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES]。
     * @param weekStart 周起始日序：0 = 周一 … 6 = 周日，默认周一。
     */
    fun tally(
        intervals: List<ReadInterval>,
        zoneOffsetMinutes: Int,
        weekStart: Int = MIN_WEEK_START,
    ): StreakOutcome2 {
        if (intervals.isEmpty()) {
            return StreakOutcome2.Empty("阅读区间数为 0，无周聚合 / 连续周口径可裁决")
        }
        if (zoneOffsetMinutes < MIN_OFFSET_MINUTES || zoneOffsetMinutes > MAX_OFFSET_MINUTES) {
            return StreakOutcome2.Invalid(
                "时区偏移 $zoneOffsetMinutes 分钟越界：合法区间 " +
                    "[$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]",
            )
        }
        if (weekStart !in MIN_WEEK_START..MAX_WEEK_START) {
            return StreakOutcome2.Invalid(
                "周起始日序 $weekStart 越界：须落 $MIN_WEEK_START..$MAX_WEEK_START（0 周一 … 6 周日）",
            )
        }

        intervals.forEachIndexed { index, interval ->
            when {
                interval.startMs < 0 ->
                    return StreakOutcome2.Invalid("第 $index 条区间起点为负：${interval.startMs}，epoch 毫秒口径非法")
                interval.endMs < interval.startMs ->
                    return StreakOutcome2.Invalid(
                        "第 $index 条区间倒置：终点 ${interval.endMs} 早于起点 ${interval.startMs}，不静默纠正",
                    )
                interval.endMs == interval.startMs ->
                    return StreakOutcome2.Invalid("第 $index 条区间零时长：起点终点相同，无阅读时长可计")
            }
        }

        val offsetMs = zoneOffsetMinutes * 60_000L
        val msByDay = HashMap<Long, Long>()
        for (interval in intervals) {
            splitByDay(interval, offsetMs, msByDay)
        }

        val msByWeek = HashMap<Long, Long>()
        for ((dayIndex, ms) in msByDay) {
            val anchor = weekAnchor(dayIndex, weekStart)
            msByWeek[anchor] = (msByWeek[anchor] ?: 0L) + ms
        }

        val weeks = msByWeek.entries.sortedBy { it.key }.map { (anchor, ms) ->
            val (y, m, d) = civilFromEpochDay(anchor)
            WeekBucket(
                weekStartDayIndex = anchor,
                weekLabel = "%04d-%02d-%02d".format(y, m, d),
                totalMs = ms,
                totalMinutes = round2(ms / 60_000.0),
                checkIn = ms > 0L,
            )
        }

        val qualified = weeks.filter { it.checkIn }.map { it.weekStartDayIndex }
        val longest = longestStreak(qualified)
        val current = currentStreak(qualified)
        return StreakOutcome2.Valid(weeks = weeks, currentStreakWeeks = current, longestStreakWeeks = longest)
    }

    // ---- 内部实现 ----

    /**
     * 区间按本地日切分：逐日落入所跨日的 [dayStart, dayEnd) 内时长；跨周 / 跨月 / 跨年同理，
     * 不在区间整体上直接归周。切分结果累加进 [msByDay]，不就地改入参区间。
     */
    private fun splitByDay(
        interval: ReadInterval,
        offsetMs: Long,
        msByDay: HashMap<Long, Long>,
    ) {
        val startDay = floorDiv(interval.startMs + offsetMs, DAY_MS)
        val endDay = floorDiv(interval.endMs + offsetMs, DAY_MS)
        for (dayIndex in startDay..endDay) {
            val dayStartMs = dayIndex * DAY_MS - offsetMs
            val dayEndMs = (dayIndex + 1) * DAY_MS - offsetMs
            val portionStart = maxOf(interval.startMs, dayStartMs)
            val portionEnd = minOf(interval.endMs, dayEndMs)
            if (portionEnd > portionStart) {
                msByDay[dayIndex] = (msByDay[dayIndex] ?: 0L) + (portionEnd - portionStart)
            }
        }
    }

    /** 日序 → 所在自然周起始日序；[weekStart] 为周起始日序（0 周一）。 */
    private fun weekAnchor(dayIndex: Long, weekStart: Int): Long {
        val weekday = ((dayIndex + 3) % WEEK_DAYS + WEEK_DAYS) % WEEK_DAYS // 1970-01-01 周四 = 3
        val back = ((weekday - weekStart) % WEEK_DAYS + WEEK_DAYS) % WEEK_DAYS
        return dayIndex - back
    }

    /** 连续周串：相邻周锚点差恰为 7 天计同一段；空集合为 0。 */
    private fun longestStreak(qualified: List<Long>): Int {
        if (qualified.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until qualified.size) {
            run = if (qualified[i] - qualified[i - 1] == WEEK_DAYS.toLong()) run + 1 else 1
            best = maxOf(best, run)
        }
        return best
    }

    /** 当前连续周串：从最近打卡周向前数，断在缺口处；无打卡周为 0。 */
    private fun currentStreak(qualified: List<Long>): Int {
        if (qualified.isEmpty()) return 0
        var run = 1
        for (i in qualified.size - 1 downTo 1) {
            if (qualified[i] - qualified[i - 1] == WEEK_DAYS.toLong()) run += 1 else break
        }
        return run
    }

    /** 分钟数保留两位小数；避免浮点尾数让周桶输出不稳定。 */
    private fun round2(value: Double): Double =
        floor(value * 100.0 + 0.5) / 100.0

    /** 纪元日 → (年, 月, 日)；Hinnant 纯算术 civil 算法，不引日期库，可负日序回卷。 */
    private fun civilFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468L
        val era = floor((if (z >= 0) z else z - 146096L).toDouble() / 146097.0).toLong()
        val dayOfEra = z - era * 146097L
        val yearOfEra = floor(
            (dayOfEra - dayOfEra / 1460L + dayOfEra / 36524L - dayOfEra / 146096L)
                .toDouble() / 365.0,
        ).toLong()
        val year = yearOfEra + era * 400L
        val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
        val monthPrime = floor((5 * dayOfYear + 2) / 153.0).toLong()
        val day = dayOfYear - (153 * monthPrime + 2) / 5 + 1L
        val month = if (monthPrime < 10L) monthPrime + 3L else monthPrime - 9L
        val civilYear = if (month <= 2L) year + 1L else year
        return Triple(civilYear.toInt(), month.toInt(), day.toInt())
    }

    /** 向下取整整除：与 floorDiv 同口径，负日序回卷可用。 */
    private fun floorDiv(value: Long, divisor: Long): Long = Math.floorDiv(value, divisor)
}
