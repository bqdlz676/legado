package io.legado.app.core.host.cakeform

/**
 * 饼形批次汇总：把一批 [CakeformModel] 聚合成均值、极值与排序视图。
 *
 * 口径：
 * - 只统计 isValid 的样本；坏样本计入 count 但不进均值/极值，避免零值拉低批次水平。
 * - 空批次返回全零对象，字段不允许为 null；上层拿到后可直接渲染空态。
 */
data class CakeformStats(
    val count: Int,
    val validCount: Int,
    val avgVolume: Double,
    val avgHeatedArea: Double,
    val avgEfficiency: Double,
    val minVolume: Double,
    val maxVolume: Double,
    val minEfficiency: Double,
    val maxEfficiency: Double,
    val totalVolume: Double
) {

    /** 有效样本占比：count 为 0 时返回 0，避免除零。 */
    val validRatio: Double
        get() = if (count == 0) 0.0 else validCount.toDouble() / count

    companion object {
        /** 空批次兜底：全部标零，note 口径由调用方补。 */
        fun empty(): CakeformStats = CakeformStats(
            count = 0,
            validCount = 0,
            avgVolume = 0.0,
            avgHeatedArea = 0.0,
            avgEfficiency = 0.0,
            minVolume = 0.0,
            maxVolume = 0.0,
            minEfficiency = 0.0,
            maxEfficiency = 0.0,
            totalVolume = 0.0
        )
    }
}

/**
 * 汇总器：纯函数聚合，不持有可变状态；重复调用同一批次结果一致。
 */
class CakeformStatsAggregator {

    /**
     * 主汇总入口。
     * @param items 批次样本；可为空，空批次返回 [CakeformStats.empty]
     */
    fun summarize(items: List<CakeformModel>): CakeformStats {
        val valid = items.filter { it.isValid }
        if (items.isEmpty()) return CakeformStats.empty()
        if (valid.isEmpty()) {
            // 全坏批次：count 如实记录，派生均值留零，避免把零值误读成真实平均水平。
            return CakeformStats(
                count = items.size,
                validCount = 0,
                avgVolume = 0.0,
                avgHeatedArea = 0.0,
                avgEfficiency = 0.0,
                minVolume = 0.0,
                maxVolume = 0.0,
                minEfficiency = 0.0,
                maxEfficiency = 0.0,
                totalVolume = 0.0
            )
        }

        val totalVolume = valid.sumOf { it.volume }
        val avgVolume = totalVolume / valid.size
        val avgHeatedArea = valid.sumOf { it.heatedArea } / valid.size
        val avgEfficiency = valid.sumOf { it.efficiency } / valid.size
        val minVolume = valid.minOf { it.volume }
        val maxVolume = valid.maxOf { it.volume }
        val minEfficiency = valid.minOf { it.efficiency }
        val maxEfficiency = valid.maxOf { it.efficiency }

        return CakeformStats(
            count = items.size,
            validCount = valid.size,
            avgVolume = avgVolume,
            avgHeatedArea = avgHeatedArea,
            avgEfficiency = avgEfficiency,
            minVolume = minVolume,
            maxVolume = maxVolume,
            minEfficiency = minEfficiency,
            maxEfficiency = maxEfficiency,
            totalVolume = totalVolume
        )
    }

    /** 只取有效样本：坏样本在汇总前剔除；保留原列表次序。 */
    fun filterValid(items: List<CakeformModel>): List<CakeformModel> =
        items.filter { it.isValid }

    /** 体积降序：大件在前；等值时保留原次序，排序稳定性由 sortedByDescending 保证。 */
    fun rankByVolume(items: List<CakeformModel>): List<CakeformModel> =
        filterValid(items).sortedByDescending { it.volume }

    /** 模具效率降序：纹面覆盖越满越靠前；用于比较压模工艺水平。 */
    fun rankByEfficiency(items: List<CakeformModel>): List<CakeformModel> =
        filterValid(items).sortedByDescending { it.efficiency }

    /** 批次总体积：坏样本体积为零，求和自然剔除，不重复过滤。 */
    fun totalVolume(items: List<CakeformModel>): Double =
        items.sumOf { it.volume }

    /**
     * 单只体积占批次总体积比例：供贡献分解使用；批次总体积为零时返回 0。
     * 适用条件：传入的 model 属于该批次；跨批次调用比例无意义。
     */
    fun volumeShare(model: CakeformModel, items: List<CakeformModel>): Double {
        val total = totalVolume(items)
        return if (total > 0.0) model.volume / total else 0.0
    }

    /** 批次内最大效率与最小效率之差：衡量纹面工艺的离散程度。 */
    fun efficiencySpread(items: List<CakeformModel>): Double {
        val stats = summarize(items)
        return stats.maxEfficiency - stats.minEfficiency
    }

    /** 体积前 n 大：n ≤0 返回空列表；n 超过有效条数时返回全部有效样本。 */
    fun largest(items: List<CakeformModel>, n: Int): List<CakeformModel> =
        rankByVolume(items).take(n.coerceAtLeast(0))

    /** 平均顶面面积：只计有效样本；无有效样本返回 0。 */
    fun averageTopArea(items: List<CakeformModel>): Double {
        val valid = filterValid(items)
        return if (valid.isEmpty()) 0.0 else valid.sumOf { it.topArea } / valid.size
    }

    /** 批次纹面密度：总纹数 / 总顶面面积；总面积为零返回 0。 */
    fun batchPatternDensity(items: List<CakeformModel>): Double {
        val valid = filterValid(items)
        val topTotal = valid.sumOf { it.topArea }
        return if (topTotal > 0.0) valid.sumOf { it.patternCount }.toDouble() / topTotal else 0.0
    }

    /** 按效率阈值过滤：保留效率不低于 threshold 的有效样本；阈值超出 0..1 时先裁剪。 */
    fun filterByEfficiencyThreshold(items: List<CakeformModel>, threshold: Double): List<CakeformModel> {
        val clipped = threshold.coerceIn(0.0, 1.0)
        return filterValid(items).filter { it.efficiency >= clipped }
    }

    /** 平均厚度：只计有效样本；无有效样本返回 0。 */
    fun averageThickness(items: List<CakeformModel>): Double {
        val valid = filterValid(items)
        return if (valid.isEmpty()) 0.0 else valid.sumOf { it.thickness } / valid.size
    }

    /** 体积跨度：最大体积减最小体积；全坏批次返回 0。 */
    fun volumeSpread(items: List<CakeformModel>): Double {
        val stats = summarize(items)
        return stats.maxVolume - stats.minVolume
    }
}
