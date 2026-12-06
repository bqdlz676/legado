package io.legado.app.core.statweek.weekbucket

/**
 * 7 日自然周窗口归集纯函数内核：记录先按本地日界切分份额，再滚入对应自然周；
 * 跨周溢出的份额分别归并到相邻周；首末有记录周之间的空白周保留为空桶。
 *
 * 为什么是纯对象：不读系统时钟、不读默认时区；本地日界由入参 `offsetSeconds` 平移得到，
 * 周起始由入参 `weekStart` 给定，同一份输入两次调用结果完全一致，离线可重放、测试可固定断言。
 */
object WeekBucketer {

    /** 一日毫秒数；集中定义避免日界推算处散落魔法数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 一周天数：自然周固定 7 日。 */
    const val WEEK_DAYS: Int = 7

    /** 合法偏移下限：UTC-12:00，-43200 秒。 */
    const val MIN_OFFSET_SECONDS: Int = -12 * 3_600

    /** 合法偏移上限：UTC+14:00，+50400 秒。 */
    const val MAX_OFFSET_SECONDS: Int = 14 * 3_600

    /** 周起始日序下界：0 = 周一。 */
    const val MIN_WEEK_START: Int = 0

    /** 周起始日序上界：6 = 周日。 */
    const val MAX_WEEK_START: Int = 6

    /** 剔除原因：结束时刻早于开始时刻，负时长钳 0。 */
    const val REASON_NEGATIVE_DURATION: String = "负时长钳 0"

    /** 剔除原因：时区偏移越界，已钳到合法区间。 */
    const val REASON_OFFSET_CLAMPED: String = "时区偏移越界已钳制"

    /** 剔除原因：周起始日序越界，已钳到合法区间。 */
    const val REASON_WEEK_START_CLAMPED: String = "周起始越界已钳制"

    /**
     * 归集结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 返回 null：空记录、归集成功各自是显式分支；
     * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface BucketOutcome {

        /** 空记录态：输入列表为空，不产出任何归集桶。 */
        data object NoRecords : BucketOutcome

        /** 归集成功态：周桶序列（含保留空桶）+ 钳制留痕。 */
        data class Bucketed(
            val buckets: List<WeekBucketCell>,
            val traces: List<BucketTrace>,
        ) : BucketOutcome
    }

    /**
     * 把一批时长记录归到 7 日周桶。
     *
     * 规则：跨周记录按本地日界先切日份额、再按日滚入周；同日多段累加；负时长钳 0 不进桶
     * 并留痕；偏移秒数、周起始日序越界先钳制；首末记录周之间无份额的周也发出空桶。
     *
     * @param records 待归集记录；空列表返回 [BucketOutcome.NoRecords]
     * @param offsetSeconds 记录地相对 UTC 的偏移秒数；越界钳到合法区间并留痕
     * @param weekStart 周起始日序，0 = 周一 … 6 = 周日；越界钳到合法区间并留痕
     */
    fun bucket(
        records: List<WeekRecord>,
        offsetSeconds: Int = 0,
        weekStart: Int = MIN_WEEK_START,
    ): BucketOutcome {
        val traces = mutableListOf<BucketTrace>()

        // 偏移钳制先于切分：越界偏移会把整条记录整体错日，先收进合法区间再切日界。
        val offset = offsetSeconds.coerceIn(MIN_OFFSET_SECONDS, MAX_OFFSET_SECONDS)
        if (offset != offsetSeconds) {
            traces += BucketTrace("", offsetSeconds.toLong(), offset.toLong(), REASON_OFFSET_CLAMPED)
        }

        // 周起始钳制先于周序数推算：越界值会平移整周锚点，先收进 0–6 再归周。
        val ws = weekStart.coerceIn(MIN_WEEK_START, MAX_WEEK_START)
        if (ws != weekStart) {
            traces += BucketTrace("", weekStart.toLong(), ws.toLong(), REASON_WEEK_START_CLAMPED)
        }

        if (records.isEmpty()) {
            return BucketOutcome.NoRecords
        }

        // 先落本地日份额；周归并在日份额之上做，跨周溢出天然按日拆分到相邻周。
        val dayPortions = LinkedHashMap<Long, MutableDayPortion>()
        for (record in records) {
            val reported = record.endMs - record.startMs
            if (reported < 0) {
                // 负时长钳 0：不进任何桶，原值进留痕，避免负贡献把周累计冲成负值。
                traces += BucketTrace(
                    sourceId = record.sourceId,
                    reportedMs = reported,
                    clampedMs = 0L,
                    reason = REASON_NEGATIVE_DURATION,
                )
                continue
            }
            distribute(record, offset, dayPortions)
        }

        if (dayPortions.isEmpty()) {
            // 记录非空但全部被判负：只回留痕，不发空桶，避免前端把「全被剔除」当成空白周。
            return BucketOutcome.Bucketed(emptyList(), traces)
        }

        val firstDay = dayPortions.keys.min()
        val lastDay = dayPortions.keys.max()
        val firstWeek = weekIndexOf(firstDay, ws)
        val lastWeek = weekIndexOf(lastDay, ws)

        val buckets = mutableListOf<WeekBucketCell>()
        var week = firstWeek
        while (week <= lastWeek) {
            val anchor = anchorDayOfWeek(week, ws)
            var totalMs = 0L
            val sourceSet = mutableSetOf<String>()
            var occupied = false
            val dayKeys = ArrayList<String>(WEEK_DAYS)

            for (k in 0 until WEEK_DAYS) {
                val dayIndex = anchor + k
                dayKeys += dayKeyOf(dayIndex)
                val portion = dayPortions[dayIndex]
                if (portion != null) {
                    // 该日有份额：周桶记为非空；零时长份额也算贡献过来源。
                    occupied = true
                    totalMs += portion.ms
                    sourceSet += portion.sourceIds
                }
            }

            buckets += WeekBucketCell(
                weekIndex = week,
                weekLabel = dayKeyOf(anchor),
                dayKeys = dayKeys,
                totalMs = totalMs,
                sourceIds = sourceSet.sorted(),
                empty = !occupied,
            )
            week += 1
        }
        return BucketOutcome.Bucketed(buckets, traces)
    }

    /** 归集过程中的可变日份额；输出前转换为不可变周桶，外部改不到累计值。 */
    private class MutableDayPortion {
        var ms: Long = 0L
        val sourceIds = mutableSetOf<String>()
    }

    /** 把一条记录按本地日界切成若干份额，分别落到对应日序号。 */
    private fun distribute(
        record: WeekRecord,
        offsetSeconds: Int,
        map: MutableMap<Long, MutableDayPortion>,
    ) {
        val offsetMs = offsetSeconds * 1_000L
        val localStart = record.startMs + offsetMs
        val localEnd = record.endMs + offsetMs
        val startDay = floorDiv(localStart, DAY_MS)
        val endDay = floorDiv(localEnd, DAY_MS)

        if (startDay == endDay) {
            addPortion(map, startDay, record.endMs - record.startMs, record.sourceId)
            return
        }

        // 跨日：首份到当日日界，末份从末日日界起，中间整日全天落入对应自然日。
        val firstBoundary = (startDay + 1) * DAY_MS - offsetMs
        addPortion(map, startDay, firstBoundary - record.startMs, record.sourceId)
        var day = startDay + 1
        while (day < endDay) {
            addPortion(map, day, DAY_MS, record.sourceId)
            day += 1
        }
        val lastBoundary = endDay * DAY_MS - offsetMs
        addPortion(map, endDay, record.endMs - lastBoundary, record.sourceId)
    }

    /** 把一段份额并入对应日；同一来源重复贡献到同日时来源 id 去重。 */
    private fun addPortion(
        map: MutableMap<Long, MutableDayPortion>,
        dayIndex: Long,
        portionMs: Long,
        sourceId: String,
    ) {
        val portion = map.getOrPut(dayIndex) { MutableDayPortion() }
        portion.ms += portionMs
        portion.sourceIds += sourceId
    }

    /** 本地日序对应的星期序：1970-01-01 为周四（周一=0 时序为 3）。 */
    private fun weekdayOf(dayIndex: Long): Int {
        val r = (dayIndex + 3) % 7
        return if (r < 0) (r + 7).toInt() else r.toInt()
    }

    /** 某日本地日序所属的周序数；锚到周起始日再按 7 日切窗。 */
    private fun weekIndexOf(dayIndex: Long, weekStart: Int): Long {
        val since = floorMod7(weekdayOf(dayIndex) - weekStart)
        val anchor = dayIndex - since
        return floorDiv(anchor, 7)
    }

    /** 某一周序数对应的周起始日序号；与 [weekIndexOf] 互为逆算。 */
    private fun anchorDayOfWeek(weekIndex: Long, weekStart: Int): Long {
        val base = weekIndex * 7
        val shift = floorMod7(weekStart - weekdayOf(base))
        return base + shift
    }

    /** 非负取模 7；偏移可能为负，纯算术兜住，不依赖时钟库。 */
    private fun floorMod7(value: Int): Int {
        val r = value % 7
        return if (r < 0) r + 7 else r
    }

    /** 向下取整除法；负数 epoch 也能落到正确日界，替代 truncating 除法。 */
    private fun floorDiv(a: Long, b: Long): Long = if (a >= 0) a / b else (a - b + 1) / b

    /**
     * 由纪元日序号（自 1970-01-01 起的天数）推算 `yyyy-MM-dd` 日键。
     *
     * 为什么手写历法换算：本层禁引 `java.time`，日界归属又必须落到可读日期键；
     * 用纯算术的公历 civil-date 换算，正负日序号都由向下取整除法兜住，不依赖默认时区。
     */
    internal fun dayKeyOf(dayIndex: Long): String {
        val z = dayIndex + 719468L
        val era = floorDiv(if (z >= 0) z else z - 146096L, 146097L)
        val doe = z - era * 146097L
        val yoe = floorDiv(doe - doe / 1460 + doe / 36524 - doe / 146096, 365L)
        val yearEstimate = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val monthPos = floorDiv(5 * doy + 2, 153L)
        val day = doy - (153 * monthPos + 2) / 5 + 1
        val month = if (monthPos < 10) monthPos + 3 else monthPos - 9
        val year = yearEstimate + if (month <= 2) 1 else 0
        return "%04d-%02d-%02d".format(year, month, day)
    }
}
