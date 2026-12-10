package io.legado.app.core.host.silkform

/**
 * Stats：对一批 [SilkFormResult] 做聚合。
 * 口径：错误样本只计入 errorCount，不进入均值与极值，避免脏数据拉偏底纹参数。
 */
/** 汇总执行器：命名带 Calculator 以区别于同包的记录类 [SilkFormStats]，避免同名重声明。 */
class SilkFormStatsCalculator {

    /** 按样本顺序汇总；空列表返回全零确定对象，不抛异常、不含 null。 */
    fun aggregate(results: List<SilkFormResult>): SilkFormStats {
        val valid = results.filter { it.errorCode == SilkFormCode.OK }
        val errorCount = results.size - valid.size

        if (valid.isEmpty()) {
            return SilkFormStats(
                sampleCount = results.size,
                validCount = 0,
                errorCount = errorCount,
                meanPeriodWarp = 0.0,
                meanPeriodWeft = 0.0,
                meanAnisotropy = 0.0,
                meanGloss = 0.0,
                maxAnisotropy = 0.0,
                minGloss = 0.0
            )
        }

        val meanPeriodWarp = average(valid) { it.periodWarp }
        val meanPeriodWeft = average(valid) { it.periodWeft }
        val meanAnisotropy = average(valid) { it.anisotropy }
        val meanGloss = average(valid) { it.gloss }
        val maxAnisotropy = valid.maxOf { it.anisotropy }
        val minGloss = valid.minOf { it.gloss }

        return SilkFormStats(
            sampleCount = results.size,
            validCount = valid.size,
            errorCount = errorCount,
            meanPeriodWarp = meanPeriodWarp,
            meanPeriodWeft = meanPeriodWeft,
            meanAnisotropy = meanAnisotropy,
            meanGloss = meanGloss,
            maxAnisotropy = maxAnisotropy,
            minGloss = minGloss
        )
    }

    /** 平均值：提取函数由调用方传入；样本已在上一步判空，这里不再重复防御。 */
    private fun average(items: List<SilkFormResult>, pick: (SilkFormResult) -> Double): Double {
        var sum = 0.0
        for (item in items) {
            sum += pick(item)
        }
        return sum / items.size
    }

    /** 错误率：错误样本占比，0..1；全空样本记 0，供磨砂毛玻璃质感分层时参考。 */
    fun errorRate(stats: SilkFormStats): Double {
        if (stats.sampleCount == 0) return 0.0
        return stats.errorCount.toDouble() / stats.sampleCount
    }

    /** 对称性判定：最大各向异性接近 1 即视为经纬对称；阈值写死 1.05，避免浮点抖动误判。 */
    fun isSymmetric(stats: SilkFormStats): Boolean {
        return stats.maxAnisotropy <= SYMMETRY_THRESHOLD
    }

    /** 方差：衡量指标在样本间的离散程度，离散过大说明底纹需要分区采样而不能整体套用。 */
    fun variance(results: List<SilkFormResult>, pick: (SilkFormResult) -> Double): Double {
        val valid = results.filter { it.errorCode == SilkFormCode.OK }
        if (valid.isEmpty()) return 0.0
        val mean = average(valid, pick)
        var sumSq = 0.0
        for (item in valid) {
            val diff = pick(item) - mean
            sumSq += diff * diff
        }
        return sumSq / valid.size
    }

    /** 中位数：按序取中间值，样本数为偶时取两数平均，抗极值干扰，适合张力这类偏态指标。 */
    fun median(results: List<SilkFormResult>, pick: (SilkFormResult) -> Double): Double {
        val valid = results.filter { it.errorCode == SilkFormCode.OK }
        if (valid.isEmpty()) return 0.0
        val sorted = valid.map(pick).sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 光泽极差：最高与最低光泽之差，反映一批样本里反光层次的跨度。 */
    fun glossSpread(results: List<SilkFormResult>): Double {
        val valid = results.filter { it.errorCode == SilkFormCode.OK }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.gloss } - valid.minOf { it.gloss }
    }

    /** 批次画像：由汇总指标推出主纹理与光泽档位，balanced 表示经纬取向接近对称。 */
    fun buildProfile(results: List<SilkFormResult>): SilkFormProfile {
        val stats = aggregate(results)
        val host = SilkFormHost()
        val band = host.glossBandOf(stats.meanGloss)
        val texture = host.classifyTexture(stats.maxAnisotropy, stats.meanGloss)
        return SilkFormProfile(
            sampleCount = stats.sampleCount,
            meanAnisotropy = stats.meanAnisotropy,
            glossBand = band,
            texture = texture,
            balanced = isSymmetric(stats)
        )
    }

    /** 前后两批各向异性均值之差：后批减前批，正值表示取向偏斜在加深，供翻页滚动趋势参考。 */
    fun trend(earlier: SilkFormStats, later: SilkFormStats): Double {
        return later.meanAnisotropy - earlier.meanAnisotropy
    }

    companion object {
        private const val SYMMETRY_THRESHOLD = 1.05
    }
}
