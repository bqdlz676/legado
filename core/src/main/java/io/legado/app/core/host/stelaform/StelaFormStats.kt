package io.legado.app.core.host.stelaform

/**
 * 碑形批量统计：只汇总合法结论，非法结论计入错误台账，不污染均值与容量口径。
 *
 * 适用条件：一批碑面录入的建档复盘；空列表返回零值统计，不抛异常、不产生 null。
 */
data class StelaFormStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val denseCount: Int,
    val avgCellWidthMm: Double,
    val avgCellHeightMm: Double,
    val maxCapacity: Long,
    val meanResidualMm: Double,
    val avgDensityPerCm2: Double,
    val smallestCellMm: Double,
    val invalidCodeTally: Map<String, Int>
) {
    companion object {
        /** 空态零值：空批次的确定兜底，字段全为零、台账为空。 */
        val EMPTY: StelaFormStats = StelaFormStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            denseCount = 0,
            avgCellWidthMm = 0.0,
            avgCellHeightMm = 0.0,
            maxCapacity = 0L,
            meanResidualMm = 0.0,
            avgDensityPerCm2 = 0.0,
            smallestCellMm = 0.0,
            invalidCodeTally = emptyMap()
        )
    }

    /** 合法占比：总条目为零时取零，避免 0/0。 */
    val validRatio: Double
        get() = if (total == 0) 0.0 else validCount.toDouble() / total

    /** 过密占比：在全部条目中界格过密的比例。 */
    val denseRatio: Double
        get() = if (total == 0) 0.0 else denseCount.toDouble() / total
}

/**
 * 统计聚合器。
 *
 * 为什么均值只取合法样本：非法条目的字格是零兜底值，混入均值会把平均字格压偏；
 * 非法条目单独按错误码记账，便于回溯是哪一类录入问题最多。
 */
class StelaFormStatsAggregator {

    fun summarize(results: List<StelaFormResult>): StelaFormStats {
        if (results.isEmpty()) {
            return StelaFormStats.EMPTY
        }

        val valid = results.filter { it.valid }
        val invalid = results.filter { !it.valid }
        val dense = results.count { it.code == StelaFormCode.DENSE_CELL }

        val avgCellW = if (valid.isEmpty()) 0.0 else {
            valid.map { it.cellWidthMm }.average()
        }
        val avgCellH = if (valid.isEmpty()) 0.0 else {
            valid.map { it.cellHeightMm }.average()
        }
        val maxCap = valid.maxByOrNull { it.capacity }?.capacity ?: 0L
        val meanResidual = if (valid.isEmpty()) 0.0 else {
            valid.map { absResidual(it) }.average()
        }
        val avgDensity = if (valid.isEmpty()) 0.0 else {
            valid.map { it.cellsPerSqCm }.average()
        }
        val smallest = if (valid.isEmpty()) 0.0 else {
            valid.minOf { minOf(it.cellWidthMm, it.cellHeightMm) }
        }

        // 错误码台账：按 code 字符串归并，同码累计出现次数。
        val tally = invalid.groupingBy { it.code.code }.eachCount()

        return StelaFormStats(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            denseCount = dense,
            avgCellWidthMm = avgCellW,
            avgCellHeightMm = avgCellH,
            maxCapacity = maxCap,
            meanResidualMm = meanResidual,
            avgDensityPerCm2 = avgDensity,
            smallestCellMm = smallest,
            invalidCodeTally = tally
        )
    }

    /** 余量绝对值之和：统计口径与 Host 层保持一致，避免两处定义漂移。 */
    private fun absResidual(r: StelaFormResult): Double {
        val w = if (r.residualWidthMm < 0.0) -r.residualWidthMm else r.residualWidthMm
        val h = if (r.residualHeightMm < 0.0) -r.residualHeightMm else r.residualHeightMm
        return w + h
    }
}
