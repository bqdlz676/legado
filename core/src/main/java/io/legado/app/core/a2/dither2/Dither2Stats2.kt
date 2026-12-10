package io.legado.app.core.a2.dither2

/**
 * dither2 统计画像只读快照。
 *
 * @param rounds 抖动上报总次数（有序 + 扩散合计）
 * @param orderedRounds 有序抖动次数
 * @param fsRounds 误差扩散次数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 边界收口态次数
 * @param invalidCount 非法输入态次数
 * @param keptPixels 累计输出像素条数
 */
data class Dither2Stats2(
    val rounds: Long,
    val orderedRounds: Long,
    val fsRounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val keptPixels: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Dither2Stats2 = Dither2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：抖动回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；抖动口径归 [Dither2]。实例私有状态，不构成可变全局。
 */
class Dither2Stats2Recorder {

    private var rounds = 0L
    private var orderedRounds = 0L
    private var fsRounds = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var keptPixels = 0L

    /** 上报一条有序抖动回执。 */
    fun recordOrdered(out: OrderedDither2) {
        rounds++
        orderedRounds++
        keptPixels += out.pixels.size.toLong()
        bucket(out.mark)
    }

    /** 上报一条误差扩散回执。 */
    fun recordFs(out: FsDither2) {
        rounds++
        fsRounds++
        keptPixels += out.pixels.size.toLong()
        bucket(out.mark)
    }

    private fun bucket(mark: Dither2Mark2) {
        when (mark) {
            Dither2Mark2.PLAIN -> plainCount++
            Dither2Mark2.ASSUMED -> assumedCount++
            Dither2Mark2.CLAMPED -> clampedCount++
            Dither2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dither2Stats2 =
        Dither2Stats2(
            rounds = rounds,
            orderedRounds = orderedRounds,
            fsRounds = fsRounds,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            keptPixels = keptPixels,
        )
}
