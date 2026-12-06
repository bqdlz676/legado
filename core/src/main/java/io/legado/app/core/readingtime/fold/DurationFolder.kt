package io.legado.app.core.readingtime.fold

/**
 * 阅读时长归集纯函数内核：按「书 + 本地自然日」累加时长，跨零点按本地日界切分，
 * 同日多会话累加，负时长钳 0 并留痕。
 *
 * 为什么是纯对象：不读系统时钟、不读默认时区；本地日界由入参 `offsetSeconds` 平移得到，
 * 同一份输入两次调用结果完全一致，离线可重放、测试可固定断言。
 */
object DurationFolder {

    /** 一日毫秒数；集中定义避免日界推算处散落魔法数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 合法偏移下限：UTC-12:00，-43200 秒。 */
    const val MIN_OFFSET_SECONDS: Int = -12 * 3_600

    /** 合法偏移上限：UTC+14:00，+50400 秒。 */
    const val MAX_OFFSET_SECONDS: Int = 14 * 3_600

    /** 剔除原因：结束时刻早于开始时刻，负时长钳 0。 */
    const val REASON_NEGATIVE_DURATION: String = "负时长钳 0"

    /** 剔除原因：时区偏移越界，已钳到合法区间。 */
    const val REASON_OFFSET_CLAMPED: String = "时区偏移越界已钳制"

    /**
     * 归集结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 返回 null：空记录、归集成功各自是显式分支；
     * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface FoldOutcome {

        /** 空记录态：输入列表为空，不产出任何归集桶。 */
        data object NoRecords : FoldOutcome

        /** 归集成功态：书日桶序列 + 钳制留痕。 */
        data class Folded(
            val buckets: List<DayBucket>,
            val traces: List<FoldTrace>,
        ) : FoldOutcome
    }

    /**
     * 归集一批时长记录到书日桶。
     *
     * 规则：同书同日的多段时长累加；跨零点记录按本地日界切成多份分落相邻日；
     * 负时长钳 0 不进桶并留痕；偏移秒数越界先钳制。
     *
     * @param records 待归集记录；空列表返回 [FoldOutcome.NoRecords]
     * @param offsetSeconds 记录地相对 UTC 的偏移秒数；越界钳到合法区间并留痕
     */
    fun fold(records: List<FoldRecord>, offsetSeconds: Int = 0): FoldOutcome {
        val traces = mutableListOf<FoldTrace>()

        // 偏移钳制先于归集：越界偏移会把整条记录整体错日，先收进合法区间再切日界。
        val offset = offsetSeconds.coerceIn(MIN_OFFSET_SECONDS, MAX_OFFSET_SECONDS)
        if (offset != offsetSeconds) {
            traces += FoldTrace(
                sourceId = "",
                reportedMs = offsetSeconds.toLong(),
                clampedMs = offset.toLong(),
                reason = REASON_OFFSET_CLAMPED,
            )
        }

        if (records.isEmpty()) {
            return FoldOutcome.NoRecords
        }

        // 桶键 = bookId + 日键；先按入参出现顺序落桶，输出时来源 id 排序保证确定性。
        val bucketMap = LinkedHashMap<String, MutableBucket>()

        for (record in records) {
            val reported = record.endMs - record.startMs
            if (reported < 0) {
                // 负时长钳 0：不进任何桶，原值进留痕，避免负贡献把当日累计冲成负值。
                traces += FoldTrace(
                    sourceId = record.sourceId,
                    reportedMs = reported,
                    clampedMs = 0L,
                    reason = REASON_NEGATIVE_DURATION,
                )
                continue
            }
            distribute(record, offset, bucketMap)
        }

        val buckets = bucketMap.values.map { bucket ->
            DayBucket(
                bookId = bucket.bookId,
                dayKey = bucket.dayKey,
                totalMs = bucket.totalMs,
                sourceIds = bucket.sourceIds.sorted(),
            )
        }
        return FoldOutcome.Folded(buckets = buckets, traces = traces)
    }

    /** 归集过程中的可变桶；输出前转换为不可变 [DayBucket]，外部改不到累计值。 */
    private class MutableBucket(
        val bookId: String,
        val dayKey: String,
    ) {
        var totalMs: Long = 0L
        val sourceIds = mutableSetOf<String>()
    }

    /** 把一条记录按本地日界切成若干份额，分别落桶；跨零点首末两段 + 中间整日。 */
    private fun distribute(
        record: FoldRecord,
        offsetSeconds: Int,
        bucketMap: MutableMap<String, MutableBucket>,
    ) {
        val offsetMs = offsetSeconds * 1_000L
        val localStart = record.startMs + offsetMs
        val localEnd = record.endMs + offsetMs
        val startDay = localStart.floorDiv(DAY_MS)
        val endDay = localEnd.floorDiv(DAY_MS)

        if (startDay == endDay) {
            addPortion(bucketMap, record, dayKeyOf(startDay), record.endMs - record.startMs)
            return
        }

        // 跨零点：首份到当日日界，末份从末日日界起，中间整日全天落入对应自然日。
        val firstBoundary = (startDay + 1) * DAY_MS - offsetMs
        addPortion(bucketMap, record, dayKeyOf(startDay), firstBoundary - record.startMs)
        var day = startDay + 1
        while (day < endDay) {
            addPortion(bucketMap, record, dayKeyOf(day), DAY_MS)
            day += 1
        }
        val lastBoundary = endDay * DAY_MS - offsetMs
        addPortion(bucketMap, record, dayKeyOf(endDay), record.endMs - lastBoundary)
    }

    /** 把一段份额并入对应书日桶；同一来源重复贡献到同桶时来源 id 去重。 */
    private fun addPortion(
        map: MutableMap<String, MutableBucket>,
        record: FoldRecord,
        dayKey: String,
        portionMs: Long,
    ) {
        val key = record.bookId + "|" + dayKey
        val bucket = map.getOrPut(key) { MutableBucket(record.bookId, dayKey) }
        bucket.totalMs += portionMs
        bucket.sourceIds += record.sourceId
    }

    /**
     * 由纪元日序号（自 1970-01-01 起的天数）推算 `yyyy-MM-dd` 日键。
     *
     * 为什么手写历法换算：本层禁引 `java.time`，日界归属又必须落到可读日期键；
     * 用纯算术的公历 civil-date 换算，正负日序号都由 floorDiv / floorMod 兜住，不依赖默认时区。
     */
    internal fun dayKeyOf(dayIndex: Long): String {
        var z = dayIndex + 719468L
        val era = (if (z >= 0) z else z - 146096L).floorDiv(146097L)
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096).floorDiv(365)
        val yearEstimate = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val monthPos = (5 * doy + 2).floorDiv(153)
        val day = doy - (153 * monthPos + 2) / 5 + 1
        val month = if (monthPos < 10) monthPos + 3 else monthPos - 9
        val year = yearEstimate + if (month <= 2) 1 else 0
        return "%04d-%02d-%02d".format(year, month, day)
    }
}
