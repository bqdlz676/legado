package io.legado.app.core.host.rootcarveform

/** 形制批次汇总：只统计有效根材的均值与极值，失败根材单独计数，不混进均值。 */
data class RootcarveformStats(
    val total: Int,
    val validCount: Int,
    val failCount: Int,
    val avgAreaMm2: Double,
    val avgVolumeMm3: Double,
    val avgCurvature: Double,
    val avgUtilization: Double,
    val avgEndFaceMm2: Double,
    val avgEccentricity: Double,
    val rootletTotal: Int,
    val maxAreaMm2: Double,
    val gradeDistribution: Map<String, Int>,
    val segmentUsableCount: Int,
    val failByCode: Map<Int, Int>
)

/**
 * 汇总器。空批次返回全零对象而不是 null，调用方拿到结构就能渲染空态；
 * 均值分母只数有效件，避免失败件把均值拉成无意义的小数。
 */
class RootcarveformStatsHost {

    fun summarize(results: List<RootcarveformResult>): RootcarveformStats {
        val valid = results.filter { it.isValid }
        val fails = results.filter { !it.isValid }

        val avgArea = mean(valid.map { it.carvableAreaMm2 })
        val avgVolume = mean(valid.map { it.removableVolumeMm3 })
        val avgCurve = mean(valid.map { it.curvatureRetention })
        val avgUtil = mean(valid.map { it.utilization })
        val avgEndFace = mean(valid.map { it.endFaceAreaMm2 })
        val avgEcc = mean(valid.map { it.eccentricity })
        val rootletTotal = valid.sumOf { it.rootletEstimate }
        val maxArea = valid.maxOfOrNull { it.carvableAreaMm2 } ?: 0.0

        val gradeDist = valid.groupingBy { it.grade }.eachCount()
        val usableSegments = valid.sumOf { it.segments.count { seg -> seg.usable } }
        val codeBreakdown = fails.groupingBy { it.code }.eachCount()

        return RootcarveformStats(
            total = results.size,
            validCount = valid.size,
            failCount = fails.size,
            avgAreaMm2 = avgArea,
            avgVolumeMm3 = avgVolume,
            avgCurvature = avgCurve,
            avgUtilization = avgUtil,
            avgEndFaceMm2 = avgEndFace,
            avgEccentricity = avgEcc,
            rootletTotal = rootletTotal,
            maxAreaMm2 = maxArea,
            gradeDistribution = gradeDist,
            segmentUsableCount = usableSegments,
            failByCode = codeBreakdown
        )
    }

    /** 有效件雕面面积排序，取前 N；N 大于批次长度时返回全量，不抛越界。 */
    fun topByArea(results: List<RootcarveformResult>, limit: Int): List<RootcarveformResult> {
        val safeLimit = if (limit <= 0) 0 else limit
        return results.filter { it.isValid }
            .sortedByDescending { it.carvableAreaMm2 }
            .take(safeLimit)
    }

    /** 按材积等级筛件；等级标签未知返回空列表。 */
    fun byGrade(results: List<RootcarveformResult>, gradeLabel: String): List<RootcarveformResult> =
        results.filter { it.isValid && it.grade == gradeLabel }

    /** 某一等级的平均雕面面积；该等级无件时返回 0，不做除零。 */
    fun avgAreaByGrade(results: List<RootcarveformResult>, gradeLabel: String): Double {
        val group = byGrade(results, gradeLabel)
        if (group.isEmpty()) return 0.0
        return group.map { it.carvableAreaMm2 }.sum() / group.size
    }

    /** 带风险标记的件数：供排单时判断这批料需要追加多少细凿复核。 */
    fun flaggedCount(results: List<RootcarveformResult>): Int =
        results.count { it.isValid && it.riskFlags.isNotEmpty() }

    /** 均值工具：空序列返回 0，不在空集合上做除法。 */
    private fun mean(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
