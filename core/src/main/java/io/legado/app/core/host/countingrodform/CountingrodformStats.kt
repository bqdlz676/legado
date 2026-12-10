package io.legado.app.core.host.countingrodform

/** 形制批次汇总台账：备筹、束径、束面积与空间松紧逐项累加。 */
data class FormStats(
    val validCount: Int,
    val invalidCount: Int,
    val totalRods: Int,
    val totalMinRods: Int,
    val totalMaxRods: Int,
    val totalBundleAreaMm2: Double,
    val averageBundleDiameterMm: Double,
    val maxDigitBound: Int,
    val averageCoverage: Double,
    val bundleBands: Map<String, Int>
)

/** 汇总主机：只统计 ok 记录的数值；空批返回零值台账，不抛异常、不给 null。 */
class CountingrodformStats {

    /** 汇总入口：先按 ok 分流，合法记录再逐项累加。 */
    fun summarize(results: List<FormResult>): FormStats {
        val valid = results.filter { it.ok }
        val invalid = results.size - valid.size
        if (valid.isEmpty()) {
            return FormStats(
                validCount = 0,
                invalidCount = invalid,
                totalRods = 0,
                totalMinRods = 0,
                totalMaxRods = 0,
                totalBundleAreaMm2 = 0.0,
                averageBundleDiameterMm = 0.0,
                maxDigitBound = 0,
                averageCoverage = 0.0,
                bundleBands = emptyMap()
            )
        }
        val totalRods = valid.sumOf { it.rodCount }
        val totalMin = valid.sumOf { it.minRodCount }
        val totalMax = valid.sumOf { it.maxRodCount }
        val totalArea = valid.map { it.bundleAreaMm2 }.sum()
        val avgBundle = valid.map { it.bundleDiameterMm }.average()
        val maxBound = valid.maxOf { it.digitUpperBound }
        val avgCoverage = valid.map { it.coverageRatio }.average()
        val bands = valid.groupingBy { bundleBand(it.bundleDiameterMm) }.eachCount()
        return FormStats(
            validCount = valid.size,
            invalidCount = invalid,
            totalRods = totalRods,
            totalMinRods = totalMin,
            totalMaxRods = totalMax,
            totalBundleAreaMm2 = totalArea,
            averageBundleDiameterMm = avgBundle,
            maxDigitBound = maxBound,
            averageCoverage = avgCoverage,
            bundleBands = bands
        )
    }

    /** 备筹余量：满筹上界减估计筹数，余量为正说明备筹充足。 */
    fun rodMargin(result: FormResult): Int = result.maxRodCount - result.rodCount

    /** 省筹空间：估计筹数减稀筹下界，反映可压缩到最省筹情形的差额。 */
    fun savingSpace(result: FormResult): Int = result.rodCount - result.minRodCount

    /** 束径分档：按毫米口径把束径归入细 / 中 / 粗三档，供工艺注记归类。 */
    fun bundleBand(diameterMm: Double): String = when {
        diameterMm <= 0.0 -> "无束"
        diameterMm < FormLimits.BAND_THIN_MM -> "细束"
        diameterMm < FormLimits.BAND_MID_MM -> "中束"
        else -> "粗束"
    }

    /** 批次最大备筹余量：取所有合法记录余量的最大值，供备料排程参考。 */
    fun maxMargin(results: List<FormResult>): Int =
        results.filter { it.ok }.maxOfOrNull { rodMargin(it) } ?: 0

    /** 批次最小束径：取合法记录束径最小值，供细束工艺对照。 */
    fun minBundleDiameter(results: List<FormResult>): Double =
        results.filter { it.ok }.minOfOrNull { it.bundleDiameterMm } ?: 0.0

    /** 束面积台账合计：空批为零；供木料与捆扎材料预算。 */
    fun totalArea(results: List<FormResult>): Double =
        results.filter { it.ok }.sumOf { it.bundleAreaMm2 }

    /** 档位条数：按束径分档取计数，未出现记零。 */
    fun bandCount(stats: FormStats, band: String): Int =
        stats.bundleBands[band] ?: 0
}
