package io.legado.app.core.a2.selmatch2

/**
 * 选择器匹配画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「命中几条、未命中几条、复合段总数、
 * 非法 / 推定 / 钳制各几例」，混在一个总数里无法定位匹配支路。
 *
 * @param rounds 匹配轮次
 * @param matchCount 命中回执数
 * @param unmatchedCount 未命中回执数
 * @param compoundCount 复合段总数
 * @param invalidCount 非法回执数
 * @param assumedCount 推定回执数
 * @param clampedCount 钳制回执数
 */
data class SelMatchStats2(
    val rounds: Int,
    val matchCount: Int,
    val unmatchedCount: Int,
    val compoundCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SelMatchStats2 = SelMatchStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            matchCount: Int,
            unmatchedCount: Int,
            compoundCount: Int,
            invalidCount: Int,
            assumedCount: Int,
            clampedCount: Int,
        ): SelMatchStats2 = SelMatchStats2(
            rounds = rounds,
            matchCount = matchCount,
            unmatchedCount = unmatchedCount,
            compoundCount = compoundCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
        )
    }
}

/**
 * 可变累加器：匹配回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例私有字段，不构成全局可变状态。
 */
class SelMatchStats2Recorder {

    private var rounds = 0
    private var matchCount = 0
    private var unmatchedCount = 0
    private var compoundCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0

    /** 上报一次匹配回执。 */
    fun recordResult(result: SelMatchResult2) {
        rounds++
        if (result.matched) matchCount++ else unmatchedCount++
        compoundCount += result.parts.size
        when (result.mark) {
            SelMark2.INVALID -> invalidCount++
            SelMark2.ASSUMED -> assumedCount++
            SelMark2.CLAMPED -> clampedCount++
            SelMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SelMatchStats2 = SelMatchStats2.snapshot(
        rounds = rounds,
        matchCount = matchCount,
        unmatchedCount = unmatchedCount,
        compoundCount = compoundCount,
        invalidCount = invalidCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
    )
}
