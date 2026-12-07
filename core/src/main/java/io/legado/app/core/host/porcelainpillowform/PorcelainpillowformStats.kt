package io.legado.app.core.host.porcelainpillowform

/**
 * 枕体形制批量统计。
 * 只汇总有效结果；非法条目计入无效数，不参与面积、釉量、容积、质量的均值与极值。
 */
data class PillowFormStats(
    val validCount: Int,
    val invalidCount: Int,
    val avgArea: Double,
    val avgAspectRatio: Double,
    val totalGlaze: Double,
    val totalGlazeWeight: Double,
    val maxCavityVolume: Double,
    val minArea: Double,
    val avgTotalWeight: Double,
    val avgSideArea: Double,
    val avgBottomArea: Double,
    val avgGreenBodyVolume: Double,
    val totalMaterialVolume: Double,
    val shapeCounts: Map<String, Int>,
    val sizeCounts: Map<String, Int>
) {
    companion object {
        /** 空批次的兜底统计：全部归零，避免调用方对空列表取均值得到 NaN。 */
        fun empty(): PillowFormStats = PillowFormStats(
            validCount = 0,
            invalidCount = 0,
            avgArea = 0.0,
            avgAspectRatio = 0.0,
            totalGlaze = 0.0,
            totalGlazeWeight = 0.0,
            maxCavityVolume = 0.0,
            minArea = 0.0,
            avgTotalWeight = 0.0,
            avgSideArea = 0.0,
            avgBottomArea = 0.0,
            avgGreenBodyVolume = 0.0,
            totalMaterialVolume = 0.0,
            shapeCounts = emptyMap(),
            sizeCounts = emptyMap()
        )

        /**
         * 汇总一批推算结果。
         * 均值在有效数为 0 时回 0.0；极值以有效结果为基准，空批次不产生负的初值。
         * 枕形按标签分组计数，供看一批枕料的形制分布。
         */
        fun compute(results: List<PillowFormResult>): PillowFormStats {
            val valid = results.filter { it.valid }
            if (valid.isEmpty()) {
                return empty().copy(invalidCount = results.size)
            }
            val avgArea = valid.map { it.area }.average()
            val avgAspectRatio = valid.map { it.aspectRatio }.average()
            val totalGlaze = valid.sumOf { it.glazeNeeded }
            val totalGlazeWeight = valid.sumOf { it.glazeWeight }
            val maxCavity = valid.maxOf { it.cavityVolume }
            val minArea = valid.minOf { it.area }
            val avgTotalWeight = valid.map { it.totalWeight }.average()
            val avgSideArea = valid.map { it.sideArea }.average()
            val avgBottomArea = valid.map { it.bottomArea }.average()
            val avgGreenBodyVolume = valid.map { it.greenBodyVolume }.average()
            val totalMaterialVolume = valid.sumOf { it.materialVolume }
            val shapeCounts = valid.groupingBy { it.shapeLabel }.eachCount()
            val sizeCounts = valid.groupingBy { it.sizeLabel }.eachCount()
            return PillowFormStats(
                validCount = valid.size,
                invalidCount = results.size - valid.size,
                avgArea = avgArea,
                avgAspectRatio = avgAspectRatio,
                totalGlaze = totalGlaze,
                totalGlazeWeight = totalGlazeWeight,
                maxCavityVolume = maxCavity,
                minArea = minArea,
                avgTotalWeight = avgTotalWeight,
                avgSideArea = avgSideArea,
                avgBottomArea = avgBottomArea,
                avgGreenBodyVolume = avgGreenBodyVolume,
                totalMaterialVolume = totalMaterialVolume,
                shapeCounts = shapeCounts,
                sizeCounts = sizeCounts
            )
        }
    }
}
