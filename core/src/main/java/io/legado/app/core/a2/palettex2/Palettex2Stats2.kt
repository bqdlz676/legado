package io.legado.app.core.a2.palettex2

/**
 * palettex2 统计画像只读快照。
 *
 * @param rounds 调色板上报总次数（出板 + 裁剪 + 查找 + 合并合计）
 * @param medianRounds 中位切分出板次数
 * @param trimRounds 频次裁剪次数
 * @param nearestRounds 最近色查找次数
 * @param mergeRounds 调色板合并次数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界截断态次数
 * @param invalidCount 非法输入态次数
 * @param keptColors 累计保留 / 命中颜色条数
 */
data class Palettex2Stats2(
    val rounds: Long,
    val medianRounds: Long,
    val trimRounds: Long,
    val nearestRounds: Long,
    val mergeRounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val keptColors: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Palettex2Stats2 = Palettex2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：调色板回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；出板 / 裁剪 / 查找 / 合并口径归 [Palettex2]。实例私有状态，不构成可变全局。
 */
class Palettex2Stats2Recorder {

    private var rounds = 0L
    private var medianRounds = 0L
    private var trimRounds = 0L
    private var nearestRounds = 0L
    private var mergeRounds = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var keptColors = 0L

    /** 上报一条中位切分出板回执。 */
    fun recordMedian(out: Palettex2Out2) {
        rounds++
        medianRounds++
        keptColors += out.actual
        bucket(out.mark)
    }

    /** 上报一条频次裁剪回执。 */
    fun recordTrim(out: TrimOut2) {
        rounds++
        trimRounds++
        keptColors += out.kept.size.toLong()
        bucket(out.mark)
    }

    /** 上报一条最近色查找回执。 */
    fun recordNearest(out: Nearest2) {
        rounds++
        nearestRounds++
        if (out.index >= 0) keptColors++
        bucket(out.mark)
    }

    /** 上报一条调色板合并回执。 */
    fun recordMerge(out: MergedPalette2) {
        rounds++
        mergeRounds++
        keptColors += out.colors.size.toLong()
        bucket(out.mark)
    }

    private fun bucket(mark: Palettex2Mark2) {
        when (mark) {
            Palettex2Mark2.PLAIN -> plainCount++
            Palettex2Mark2.ASSUMED -> assumedCount++
            Palettex2Mark2.CLAMPED -> clampedCount++
            Palettex2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Palettex2Stats2 =
        Palettex2Stats2(
            rounds = rounds,
            medianRounds = medianRounds,
            trimRounds = trimRounds,
            nearestRounds = nearestRounds,
            mergeRounds = mergeRounds,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            keptColors = keptColors,
        )
}
