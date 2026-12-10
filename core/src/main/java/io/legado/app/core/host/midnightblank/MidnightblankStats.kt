package io.legado.app.core.host.midnightblank

/**
 * 兜底形态统计：补出有限/非有限计数与高低高度角，供界面在空态下展示确定信息。
 * 统计只读结果与原采样，不改写分类。
 */

/** 兜底统计结果；无有限值时高低高度角落 NaN，计数仍给确定整数。 */
data class BlankStats(
    val caseName: String,
    val sampleCount: Int,
    val finiteCount: Int,
    val nanCount: Int,
    val aboveCount: Int,
    val belowCount: Int,
    val maxAltitude: Double,
    val minAltitude: Double,
    val amplitude: Double,
    val guarded: Boolean,
) {
    companion object {
        /** 空兜底：计数 0、高低值 NaN，字段齐备。 */
        fun empty(): BlankStats = BlankStats(
            caseName = BlankCase.EMPTY.display,
            sampleCount = 0,
            finiteCount = 0,
            nanCount = 0,
            aboveCount = 0,
            belowCount = 0,
            maxAltitude = Double.NaN,
            minAltitude = Double.NaN,
            amplitude = Double.NaN,
            guarded = true,
        )
    }
}

/** 统计计算器：从结果与原采样双向对账有限值数量。 */
class MidnightblankStats {

    /**
     * 汇总兜底结果。
     * 对账口径：nanCount = 总数 - 有限数；有限数为 0 时高低角记 NaN，不算极值。
     * guarded 恒为 true：本模块所有对象都已保证非空、不崩。
     */
    fun summarize(result: BlankResult, samples: List<BlankSample>): BlankStats {
        if (samples.isEmpty()) return BlankStats.empty()

        val finite = samples.filter { it.finite() }
        val nanCount = samples.size - finite.size
        val above = samples.count { it.side() == 1 }
        val below = samples.count { it.side() == -1 }
        val maxAltitude = if (finite.isEmpty()) Double.NaN else finite.maxOf { it.altitude }
        val minAltitude = if (finite.isEmpty()) Double.NaN else finite.minOf { it.altitude }
        val amplitude = if (finite.isEmpty()) Double.NaN else maxAltitude - minAltitude

        return BlankStats(
            caseName = result.case.display,
            sampleCount = samples.size,
            finiteCount = finite.size,
            nanCount = nanCount,
            aboveCount = above,
            belowCount = below,
            maxAltitude = maxAltitude,
            minAltitude = minAltitude,
            amplitude = amplitude,
            guarded = true,
        )
    }

    /** 非有限值占比；总数为 0 时回 0，避免除零。 */
    fun nanRatio(stats: BlankStats): Double =
        if (stats.sampleCount == 0) 0.0 else stats.nanCount.toDouble() / stats.sampleCount.toDouble()

    /** 有限值占比：与非有限占比互补，凑成 1。 */
    fun finiteRatio(stats: BlankStats): Double =
        if (stats.sampleCount == 0) 0.0 else stats.finiteCount.toDouble() / stats.sampleCount.toDouble()

    /** 地上占比：有限值中高于地平的份额；无样本回 0。 */
    fun aboveRatio(stats: BlankStats): Double =
        if (stats.finiteCount == 0) 0.0 else stats.aboveCount.toDouble() / stats.finiteCount.toDouble()

    /** 是否为坏值主导：非有限数过半即记坏值主导，界面应走空态展示。 */
    fun isNanDominant(stats: BlankStats): Boolean =
        stats.sampleCount > 0 && stats.nanCount > stats.sampleCount / 2

    /** 地下占比：有限值中低于地平的份额；无样本回 0。 */
    fun belowRatio(stats: BlankStats): Double =
        if (stats.finiteCount == 0) 0.0 else stats.belowCount.toDouble() / stats.finiteCount.toDouble()

    /** 起伏是否为零：等角形态幅度为 0，极值重合。 */
    fun isFlat(stats: BlankStats): Boolean =
        !stats.amplitude.isNaN() && stats.amplitude == 0.0

    /** 有限值与坏值是否对账一致：有限加坏值等于总数。 */
    fun reconciled(stats: BlankStats): Boolean =
        stats.finiteCount + stats.nanCount == stats.sampleCount

    /** 地上份额：有限值中高于地平的比例，0..1。 */
    fun dayShare(stats: BlankStats): Double = aboveRatio(stats)

    /** 地下份额：与地上份额互补，有限值为 0 时回 0。 */
    fun nightShare(stats: BlankStats): Double = belowRatio(stats)

    /** 极值差快照：幅度即最高减最低，无有限值回 NaN。 */
    fun extremeSpread(stats: BlankStats): Double = stats.amplitude

    /** 地上条数快照：供趋势示意直接读取。 */
    fun aboveCount(stats: BlankStats): Int = stats.aboveCount

    /** 地下条数快照：与地上条数对照。 */
    fun belowCount(stats: BlankStats): Int = stats.belowCount

    /** 是否全有限：坏值数为 0 即没有 NaN 或 ±∞ 采样。 */
    fun allFinite(stats: BlankStats): Boolean = stats.nanCount == 0

    /** 有限值占比快照：与 finiteRatio 同源，外部直接读。 */
    fun finiteShare(stats: BlankStats): Double = finiteRatio(stats)

    /** 坏值占比快照：与 nanRatio 同源，外部直接读。 */
    fun nanShare(stats: BlankStats): Double = nanRatio(stats)

    /** 统计是否受保护：guarded 恒 true，供上层断言空态不崩。 */
    fun isGuarded(stats: BlankStats): Boolean = stats.guarded

    /** 样本总数快照：供界面头部直接读取，不再回原列表取 size。 */
    fun totalCount(stats: BlankStats): Int = stats.sampleCount
}
