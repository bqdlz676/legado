package io.legado.app.core.host.eclipseblank

/**
 * 兜底统计快照。
 * fallbackCount 为启用兜底口径的报告数；fallbackRate 为其占比；
 * averageSafeBrightness 为清洗后亮度均值；casesHandled 按出现顺序去重记录情形；
 * warnCount 为缺失类诊断条数，severityLabels 为出现过的严重度标签去重集合。
 */
data class EclipseBlankStats(
    val resolvedCount: Int,
    val fallbackCount: Int,
    val averageSafeBrightness: Double,
    val casesHandled: List<String>,
    val fallbackRate: Double,
    val warnCount: Int,
    val retryableCount: Int,
    val retryableRate: Double,
    val minSafeBrightness: Double,
    val maxSafeBrightness: Double,
    val severityLabels: List<String>
) {
    /** 快照恒等返回：计数与均值在构造时定型。 */
    fun snapshot(): EclipseBlankStats = this

    companion object {
        /** 空态兜底：计数为零，均值与占比置零，列表为空。 */
        val Empty = EclipseBlankStats(
            resolvedCount = 0,
            fallbackCount = 0,
            averageSafeBrightness = 0.0,
            casesHandled = emptyList(),
            fallbackRate = 0.0,
            warnCount = 0,
            retryableCount = 0,
            retryableRate = 0.0,
            minSafeBrightness = 0.0,
            maxSafeBrightness = 0.0,
            severityLabels = emptyList()
        )
    }
}

/** 统计计算器：汇总兜底报告与诊断记录，纯函数、无副作用。 */
class EclipseBlankStatsCalculator {

    /** 汇总报告列表；diagnoses 可选，缺省时告警计数与严重度标签记空。 */
    fun summarize(
        reports: List<EclipseBlankReport>,
        diagnoses: List<EclipseBlankDiagnosis> = emptyList()
    ): EclipseBlankStats {
        if (reports.isEmpty()) {
            return EclipseBlankStats.Empty
        }
        val fallback = reports.count { it.fallbackApplied }
        val average = reports.map { it.safeBrightness }.average()
        val cases = reports.map { it.caseTag }.distinct()
        val fallbackRate = fallback.toDouble() / reports.size
        val warnCount = diagnoses.count { it.severity == EclipseBlankSeverity.WARN }
        val retryableCount = diagnoses.count { it.retryable }
        val retryableRate = retryableCount.toDouble() / reports.size
        val minBrightness = reports.map { it.safeBrightness }.minOrNull() ?: 0.0
        val maxBrightness = reports.map { it.safeBrightness }.maxOrNull() ?: 0.0
        val severityLabels = diagnoses.map { it.severity.label }.distinct()
        return EclipseBlankStats(
            resolvedCount = reports.size,
            fallbackCount = fallback,
            averageSafeBrightness = average,
            casesHandled = cases,
            fallbackRate = fallbackRate,
            warnCount = warnCount,
            retryableCount = retryableCount,
            retryableRate = retryableRate,
            minSafeBrightness = minBrightness,
            maxSafeBrightness = maxBrightness,
            severityLabels = severityLabels
        )
    }
}
