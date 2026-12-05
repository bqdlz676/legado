package io.legado.app.core.a2.pad2

/**
 * 对齐填充画像只读快照。
 *
 * 为什么按体例分项计数：上层要对账「左 / 中 / 右各补了几条、令牌越界几条、
 * 推定 / 钳制 / 非法各几处」，混在一个总数里无法定位兜底环节。
 *
 * @param rounds 入趟次数
 * @param paddedCount 实际发生填充的条数（原样未补不计）
 * @param leftAligned 左对齐条数
 * @param centerAligned 居中条数
 * @param rightAligned 右对齐条数
 * @param overshootCount 多宽令牌导致越出目标宽的条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class PadStats2(
    val rounds: Int,
    val paddedCount: Int,
    val leftAligned: Int,
    val centerAligned: Int,
    val rightAligned: Int,
    val overshootCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PadStats2 = PadStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            paddedCount: Int,
            leftAligned: Int,
            centerAligned: Int,
            rightAligned: Int,
            overshootCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): PadStats2 = PadStats2(
            rounds = rounds,
            paddedCount = paddedCount,
            leftAligned = leftAligned,
            centerAligned = centerAligned,
            rightAligned = rightAligned,
            overshootCount = overshootCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：填充回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class PadStats2Recorder {

    private var rounds = 0
    private var paddedCount = 0
    private var leftAligned = 0
    private var centerAligned = 0
    private var rightAligned = 0
    private var overshootCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次填充回执。 */
    fun record(result: PadResult2) {
        rounds++
        if (result.mark != PadMark2.INVALID) paddedCount++
        when (result.align) {
            PadAlign2.LEFT -> leftAligned++
            PadAlign2.CENTER -> centerAligned++
            PadAlign2.RIGHT -> rightAligned++
        }
        when (result.mark) {
            PadMark2.ASSUMED -> {
                assumedCount++
                overshootCount++
            }
            PadMark2.CLAMPED -> clampedCount++
            PadMark2.INVALID -> invalidCount++
            PadMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): PadStats2 = PadStats2.snapshot(
        rounds = rounds,
        paddedCount = paddedCount,
        leftAligned = leftAligned,
        centerAligned = centerAligned,
        rightAligned = rightAligned,
        overshootCount = overshootCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
