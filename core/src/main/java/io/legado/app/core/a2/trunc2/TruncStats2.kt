package io.legado.app.core.a2.trunc2

/**
 * 截断省略画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「真截断了几条、落在词边界几条、回退字边界几条、
 * 不可截断处几条、推定 / 钳制 / 非法各几处」，混在一个总数里无法定位兜底环节。
 *
 * @param rounds 入趟次数
 * @param truncatedCount 实际触发截断的条数（未截断不计）
 * @param wordBoundaryCount 落在词边界的条数
 * @param charFallbackCount 词边界回退字边界的条数
 * @param nonTruncatableCount 标注为不可截断处的条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class TruncStats2(
    val rounds: Int,
    val truncatedCount: Int,
    val wordBoundaryCount: Int,
    val charFallbackCount: Int,
    val nonTruncatableCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: TruncStats2 = TruncStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            truncatedCount: Int,
            wordBoundaryCount: Int,
            charFallbackCount: Int,
            nonTruncatableCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): TruncStats2 = TruncStats2(
            rounds = rounds,
            truncatedCount = truncatedCount,
            wordBoundaryCount = wordBoundaryCount,
            charFallbackCount = charFallbackCount,
            nonTruncatableCount = nonTruncatableCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：截断回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class TruncStats2Recorder {

    private var rounds = 0
    private var truncatedCount = 0
    private var wordBoundaryCount = 0
    private var charFallbackCount = 0
    private var nonTruncatableCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次截断回执。 */
    fun record(result: TruncResult2) {
        rounds++
        if (result.boundary != Boundary2.NONE) truncatedCount++
        if (result.boundary == Boundary2.WORD) wordBoundaryCount++
        if (result.mark == TruncMark2.ASSUMED && result.boundary == Boundary2.CHAR) charFallbackCount++
        if (result.nonTruncatable) nonTruncatableCount++
        when (result.mark) {
            TruncMark2.ASSUMED -> assumedCount++
            TruncMark2.CLAMPED -> clampedCount++
            TruncMark2.INVALID -> invalidCount++
            TruncMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TruncStats2 = TruncStats2.snapshot(
        rounds = rounds,
        truncatedCount = truncatedCount,
        wordBoundaryCount = wordBoundaryCount,
        charFallbackCount = charFallbackCount,
        nonTruncatableCount = nonTruncatableCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
