package io.legado.app.core.host.cagedoorblank

/**
 * 兜底结果汇总（cagedoorblank）。
 * 统计六类兜底各占多少、兜底回收率多高，便于回看输入质量。
 */

/**
 * 一批兜底结果的汇总注记。空批次计数为零、均值为零，确定非空。
 */
data class CagedoorblankBlankSummary(
    val total: Int,
    val okCount: Int,
    val recoveredCount: Int,
    /** 类别码 → 件数。 */
    val caseCounts: Map<Int, Int>,
    /** 出现过的类别数。 */
    val distinctCaseCount: Int,
    /** 件数最多的类别码；空批记 0。 */
    val topCaseCode: Int,
    /** 兜底件平均安全笼径。 */
    val avgSafeDiameter: Double,
    val avgSafeHeight: Double,
    val avgSafeSpacing: Double
)

/** 汇总计算器：纯函数。 */
object CagedoorblankStats {

    /** 汇总列表；空列表返回全零摘要，不除零。 */
    fun summarize(guards: List<CagedoorblankGuard>): CagedoorblankBlankSummary {
        val recovered = guards.filter { it.recovered }
        val ok = guards.filter { !it.recovered }
        val caseCounts = guards.groupingBy { it.caseCode }.eachCount()
        val topCase = caseCounts.maxByOrNull { it.value }?.key ?: 0
        val avgD = if (recovered.isEmpty()) 0.0 else recovered.sumOf { it.safeDiameter } / recovered.size
        val avgH = if (recovered.isEmpty()) 0.0 else recovered.sumOf { it.safeHeight } / recovered.size
        val avgS = if (recovered.isEmpty()) 0.0 else recovered.sumOf { it.safeSpacing } / recovered.size
        return CagedoorblankBlankSummary(
            total = guards.size,
            okCount = ok.size,
            recoveredCount = recovered.size,
            caseCounts = caseCounts,
            distinctCaseCount = caseCounts.size,
            topCaseCode = topCase,
            avgSafeDiameter = avgD,
            avgSafeHeight = avgH,
            avgSafeSpacing = avgS
        )
    }

    /** 兜底回收率：兜底件 / 总件数；空批次记 0。 */
    fun recoveryRate(summary: CagedoorblankBlankSummary): Double =
        if (summary.total == 0) 0.0 else summary.recoveredCount.toDouble() / summary.total

    /** 取某一类别的全部兜底结果，便于单独复盘。 */
    fun listByCase(guards: List<CagedoorblankGuard>, caseCode: Int): List<CagedoorblankGuard> =
        guards.filter { it.caseCode == caseCode }

    /** 某类别件数；未出现记 0。 */
    fun countOfCase(summary: CagedoorblankBlankSummary, caseCode: Int): Int =
        summary.caseCounts[caseCode] ?: 0

    /** 分类计数报告：按件数降序，附类别名。 */
    fun caseReport(guards: List<CagedoorblankGuard>): List<CagedoorblankCaseCount> =
        guards.groupingBy { it.caseCode }.eachCount()
            .map { (code, count) -> CagedoorblankCaseCount(code, CagedoorblankCase.of(code).label, count) }
            .sortedByDescending { it.count }

    /** 只取兜底件。 */
    fun recoveredOnly(guards: List<CagedoorblankGuard>): List<CagedoorblankGuard> =
        guards.filter { it.recovered }

    /** 只取成立件。 */
    fun okOnly(guards: List<CagedoorblankGuard>): List<CagedoorblankGuard> =
        guards.filter { !it.recovered }

    /** 出现最多的类别名；空批记“无”。 */
    fun mostFrequentLabel(summary: CagedoorblankBlankSummary): String =
        if (summary.total == 0) "无" else CagedoorblankCase.of(summary.topCaseCode).label

    /** 兜底件安全笼径的跨度：最大减最小；不足两件记 0。 */
    fun safeDiameterSpread(guards: List<CagedoorblankGuard>): Double {
        val recovered = recoveredOnly(guards)
        if (recovered.size < 2) return 0.0
        val diameters = recovered.map { it.safeDiameter }
        return (diameters.maxOrNull() ?: 0.0) - (diameters.minOrNull() ?: 0.0)
    }

    /** 一批结果转原始留痕注记列表，供回溯触发类别。 */
    fun rawNotes(guards: List<CagedoorblankGuard>): List<CagedoorblankRawNote> =
        guards.map { CagedoorblankRawNote(it.rawDiameter, it.rawHeight, it.rawSpacing, it.caseCode) }

    /** 某类别的兜底占比：该类件数 / 总件数；空批记 0。 */
    fun caseRate(summary: CagedoorblankBlankSummary, caseCode: Int): Double =
        if (summary.total == 0) 0.0 else countOfCase(summary, caseCode).toDouble() / summary.total

    /** 兜底件平均安全口径；空批返回默认安全值，保证非空。 */
    fun averageSafeSpec(guards: List<CagedoorblankGuard>): CagedoorblankSafeSpec {
        val recovered = recoveredOnly(guards)
        if (recovered.isEmpty()) {
            return CagedoorblankSafeSpec(SAFE_DIAMETER, SAFE_HEIGHT, SAFE_SPACING)
        }
        return CagedoorblankSafeSpec(
            diameter = recovered.sumOf { it.safeDiameter } / recovered.size,
            height = recovered.sumOf { it.safeHeight } / recovered.size,
            spacing = recovered.sumOf { it.safeSpacing } / recovered.size
        )
    }
}
