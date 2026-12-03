package io.legado.app.ui.readRecord

/**
 * 单条阅读计时区间的跨天切分与丢弃判定纯函数内核。
 *
 * 〔定位〕输入一段已闭合的计时（开始毫秒、结束毫秒、时区偏移），输出按本地自然日切开的
 * 日段列表：跨零点按日切段、单段超阈值截断、时钟回拨整段丢弃。本件不读系统时钟、不引日期库、
 * 不持有可变状态；同一份输入两次调用结果一致。
 *
 * 〔与相邻件分工〕`core/stats/EffectiveReadingAttributor` 吃事件流做有效区间归因，其零点拆分
 * 与上限截断为私有内部实现；`core/stats/ReadingStatsAggregator` 吃整段现成会话做批次日 / 周 / 月
 * 汇总；`core/stats/WeeklyReadingAccumulator` 按自然周累计标量时长。本件面向单条闭合计时区间，
 * 显式接收并校验时区偏移分钟数，不做事件流归因、不做周累计、不碰落库与视图。
 *
 * 〔口径冻结〕时间戳为 epoch 毫秒（Long），由调用方注入；本地墙钟 = epoch + 偏移毫秒，日界按本地
 * 墙钟的整日序数切分。边界一律走封闭 [ReadDurationState] 分支：缺开始时间戳、偏移非法、回拨、
 * 零时长、负时刻整段拒绝；不返回 `null`、不抛运行时异常、不静默补默认值。
 */
object ReadDurationSplitter {

    /** 一日毫秒数（24 小时 × 60 分 × 60 秒 × 1000）；纯算术日界除数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 合法时区偏移下限：UTC-12:00，对应 -720 分钟；口径锚定 WeeklyReadingAccumulator.MIN_OFFSET_MINUTES。 */
    const val MIN_OFFSET_MINUTES: Int = -720

    /** 合法时区偏移上限：UTC+14:00，对应 +840 分钟；口径锚定 WeeklyReadingAccumulator.MAX_OFFSET_MINUTES。 */
    const val MAX_OFFSET_MINUTES: Int = 840

    /**
     * 单段时长上限参照（30 分钟）。兜底理由：与 EffectiveReadingAttributor.DEFAULT_SINGLE_INTERVAL_CAP_MS
     * 同口径，防止挂前台数小时被整段计成有效阅读；单段超过它按上限截断，余量记截断留痕，不进日段列表。
     */
    const val DEFAULT_SEGMENT_CAP_MS: Long = 30 * 60_000L

    /** 拒绝原因：开始时间戳缺失。 */
    const val REASON_MISSING_START: String = "缺少开始时间戳，无法构成计时区间"

    /** 拒绝原因：时区偏移越界。 */
    const val REASON_INVALID_OFFSET: String = "时区偏移越界，须落在 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES] 分钟内"

    /** 拒绝原因：结束早于开始。 */
    const val REASON_END_BEFORE_START: String = "结束时间早于开始时间，时钟回拨，整段丢弃"

    /** 拒绝原因：时长为零。 */
    const val REASON_ZERO_DURATION: String = "起止同毫秒，时长为零，无阅读时长可计"

    /** 拒绝原因：时间戳为负。 */
    const val REASON_NEGATIVE_TIMESTAMP: String = "时间戳为负，epoch 毫秒口径非法"

    /**
     * 切分入口：校验边界 → 按本地自然日切段 → 单段上限截断。
     *
     * 校验顺序固定：① 缺开始时间戳 → ② 时区偏移非法 → ③ 结束早于开始（回拨）→ ④ 负时刻 →
     * ⑤ 时长为零；先命中先返回，不继续后续判定。
     *
     * @param startedAtMs 开始纪元毫秒；null 表示缺开始时间戳，落 [ReadDurationRejectReason.MISSING_START]。
     * @param endedAtMs 结束纪元毫秒（不含）；合法时须晚于 [startedAtMs]。
     * @param zoneOffsetMinutes 记录地相对 UTC 的偏移分钟数；合法区间 [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES]。
     * @return [ReadDurationState.Split] 携带升序日段与截断余量；否则为 [ReadDurationState.Rejected]。
     */
    fun split(
        startedAtMs: Long?,
        endedAtMs: Long,
        zoneOffsetMinutes: Int,
    ): ReadDurationState {
        val startMs = startedAtMs ?: return ReadDurationState.Rejected(
            reason = ReadDurationRejectReason.MISSING_START,
            message = REASON_MISSING_START,
        )

        if (zoneOffsetMinutes < MIN_OFFSET_MINUTES || zoneOffsetMinutes > MAX_OFFSET_MINUTES) {
            return ReadDurationState.Rejected(
                reason = ReadDurationRejectReason.INVALID_OFFSET,
                message = REASON_INVALID_OFFSET,
            )
        }

        if (endedAtMs < startMs) {
            return ReadDurationState.Rejected(
                reason = ReadDurationRejectReason.END_BEFORE_START,
                message = REASON_END_BEFORE_START,
            )
        }

        if (startMs < 0L || endedAtMs < 0L) {
            return ReadDurationState.Rejected(
                reason = ReadDurationRejectReason.NEGATIVE_TIMESTAMP,
                message = REASON_NEGATIVE_TIMESTAMP,
            )
        }

        if (endedAtMs == startMs) {
            return ReadDurationState.Rejected(
                reason = ReadDurationRejectReason.ZERO_DURATION,
                message = REASON_ZERO_DURATION,
            )
        }

        val offsetMs = zoneOffsetMinutes.toLong() * 60_000L
        val localStart = startMs + offsetMs
        val localEnd = endedAtMs + offsetMs
        val startDay = floorDiv(localStart, DAY_MS)
        val endDay = floorDiv(localEnd, DAY_MS)

        val segments = mutableListOf<ReadDurationSegment>()
        var truncatedMs = 0L
        for (day in startDay..endDay) {
            val segLocalStart = maxOf(localStart, day * DAY_MS)
            val segLocalEnd = minOf(localEnd, (day + 1L) * DAY_MS)
            if (segLocalEnd <= segLocalStart) continue

            var segEndLocal = segLocalEnd
            if (segEndLocal - segLocalStart > DEFAULT_SEGMENT_CAP_MS) {
                truncatedMs += segEndLocal - segLocalStart - DEFAULT_SEGMENT_CAP_MS
                segEndLocal = segLocalStart + DEFAULT_SEGMENT_CAP_MS
            }

            segments += ReadDurationSegment(
                dayIndex = day,
                startMs = segLocalStart - offsetMs,
                endMs = segEndLocal - offsetMs,
                durationMs = segEndLocal - segLocalStart,
            )
        }

        return ReadDurationState.Split(
            segments = segments,
            truncatedMs = truncatedMs,
            zoneOffsetMinutes = zoneOffsetMinutes,
        )
    }

    /** 整数向下取整除法：Kotlin `/` 对负数向零取整，日界回推必须向下取整。 */
    private fun floorDiv(value: Long, divisor: Long): Long {
        val quotient = value / divisor
        val remainder = value % divisor
        return if (remainder != 0L && (value < 0L) != (divisor < 0L)) quotient - 1L else quotient
    }
}
