package io.legado.app.core.a2.campaign2

/**
 * 行军域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被摘要层与埋点层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与原始行军记录脱节；空程归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param marchCount 上报行军程数
 * @param arrivedCount 抵达目标的程数
 * @param assumedCount 原值采用（assumed）程数
 * @param clampedCount 发生夹取（clamped）程数
 * @param invalidCount 非法兜底（invalid）程数
 * @param totalTraveled 累计推进里程
 * @param avgProgress 平均进度（按程数摊，零记录为 0）
 * @param bestProgress 单程最高进度（零记录为 0）
 */
data class Campaign2Stats(
    val marchCount: Int,
    val arrivedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val totalTraveled: Double,
    val avgProgress: Double,
    val bestProgress: Double,
) {

    companion object {
        /** 空程基线：全部归零，供空态与兜底直接复用。 */
        val EMPTY = Campaign2Stats(
            marchCount = 0,
            arrivedCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            invalidCount = 0,
            totalTraveled = 0.0,
            avgProgress = 0.0,
            bestProgress = 0.0,
        )
    }

    /** 是否有任何上报记录；空态上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = marchCount > 0

    /** 原值采用程数占比；零记录为 0，不除零。 */
    fun assumedShare(): Double = if (marchCount == 0) 0.0 else assumedCount.toDouble() / marchCount

    /** 非法兜底程数占比；零记录为 0，不除零。 */
    fun invalidShare(): Double = if (marchCount == 0) 0.0 else invalidCount.toDouble() / marchCount
}

/**
 * 行军统计累加器：逐条上报行军报告与摘要，冻结一帧只读快照。
 *
 * 为什么进度与里程分开记：非法兜底的里程为 0，混进里程和不影响总量，但按程数摊平均进度时
 * 必须用摘要进度字段；这里里程累加报告值，进度累加摘要值，两条口径互不污染。
 */
class Campaign2StatsRecorder {

    private var marchCount = 0
    private var arrivedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var totalTraveled = 0.0
    private var progressSum = 0.0
    private var bestProgress = 0.0

    /**
     * 上报一条行军报告及其摘要：累计里程、三态计数、进度与单程最高进度。
     */
    fun record(report: MarchReport, digest: RouteDigest) {
        marchCount++
        if (report.arrived) {
            arrivedCount++
        }
        when (report.verdict) {
            Campaign2Verdict.Assumed -> assumedCount++
            Campaign2Verdict.Clamped -> clampedCount++
            Campaign2Verdict.Invalid -> invalidCount++
        }
        totalTraveled += report.totalTraveled
        progressSum += digest.progress
        if (digest.progress > bestProgress) {
            bestProgress = digest.progress
        }
    }

    /** 取当前计数只读快照；平均进度按程数摊，零记录返 0，不除零。 */
    fun snapshot(): Campaign2Stats {
        val avg = if (marchCount == 0) 0.0 else progressSum / marchCount
        return Campaign2Stats(
            marchCount = marchCount,
            arrivedCount = arrivedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            totalTraveled = totalTraveled,
            avgProgress = avg,
            bestProgress = bestProgress,
        )
    }
}
