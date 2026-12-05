package io.legado.app.core.a2.abbr2

/**
 * 缩写归一画像只读快照。
 *
 * 为什么按三态分列：上层要对账「归一了多少条、直出 / 歧义双解 / 夹取 /
 * 非法各几例」，混在一个调用总数里无法分桶定位。
 *
 * @property rounds 归一调用轮次
 * @property resolvedCount 出展开成功数（含推定与夹取，不含非法）
 * @property plainCount 唯一解直出条数
 * @property assumedCount 歧义双解条数
 * @property clampedCount 夹取条数
 * @property invalidCount 非法条数
 */
data class Abbr2Stats2(
    val rounds: Int,
    val resolvedCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Abbr2Stats2 = Abbr2Stats2(0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            resolvedCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Abbr2Stats2 = Abbr2Stats2(
            rounds = rounds,
            resolvedCount = resolvedCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各通路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class Abbr2Stats2Recorder {

    private var rounds = 0
    private var resolvedCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次归一回执。 */
    fun record(out: AbbrOut2) {
        rounds++
        if (out.mark != AbbrMark2.INVALID) resolvedCount++
        when (out.mark) {
            AbbrMark2.PLAIN -> plainCount++
            AbbrMark2.ASSUMED -> assumedCount++
            AbbrMark2.CLAMPED -> clampedCount++
            AbbrMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Abbr2Stats2 = Abbr2Stats2.snapshot(
        rounds = rounds,
        resolvedCount = resolvedCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
