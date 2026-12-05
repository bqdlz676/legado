package io.legado.app.core.a2.dash2

/**
 * 破折连字画像只读快照。
 *
 * 为什么破折 / 间隔 / 省略 / 重复分列：上层对账时要分清哪一类标点被改过、
 * 各改了多少；混在一个总数里无法定位是破折串失控还是句末重复刷屏。
 *
 * @param rounds 累计规范化回执条数
 * @param dashPairs 成对对破折号计数
 * @param interpuncts 间隔号计数
 * @param ellipses 成对省略号计数
 * @param compressedRuns 被压缩的重复标点串个数
 * @param assumedCount 推定条目数（单破折 / 单省略号语境补足）
 * @param clampedCount 钳制条目数（超长串压缩丢弃多余字符）
 * @param invalidCount 非法条目数（空串 / 纯空白）
 */
data class DashStats2(
    val rounds: Int,
    val dashPairs: Int,
    val interpuncts: Int,
    val ellipses: Int,
    val compressedRuns: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: DashStats2 = DashStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            dashPairs: Int,
            interpuncts: Int,
            ellipses: Int,
            compressedRuns: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): DashStats2 = DashStats2(
            rounds = rounds,
            dashPairs = dashPairs,
            interpuncts = interpuncts,
            ellipses = ellipses,
            compressedRuns = compressedRuns,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份规范化回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class DashStats2Recorder {

    private var rounds = 0
    private var dashPairs = 0
    private var interpuncts = 0
    private var ellipses = 0
    private var compressedRuns = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份规范化回执，按项分列累计。 */
    fun record(report: DashReport2) {
        rounds++
        dashPairs += report.dashPairs
        interpuncts += report.interpuncts
        ellipses += report.ellipses
        compressedRuns += report.compressedRuns
        when (report.mark) {
            DashMark2.ASSUMED -> assumedCount++
            DashMark2.CLAMPED -> clampedCount++
            DashMark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DashStats2 = DashStats2.snapshot(
        rounds = rounds,
        dashPairs = dashPairs,
        interpuncts = interpuncts,
        ellipses = ellipses,
        compressedRuns = compressedRuns,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
