package io.legado.app.core.host.frayedgeblank

/**
 * 兜底工况汇总：各工况计数、回收率与正常占比。
 * 为什么按 caseKey 聚合：六种兜底是并列工况，用键名计数便于直接对照规格逐条验收。
 */
data class FrayEdgeBlankSummary(
    val total: Int,
    val recoveredCount: Int,
    val normalCount: Int,
    val recoveryRate: Double,
    val byCase: Map<String, Int>
) {
    companion object {
        /** 空列表兜底：计数为零、回收率为 0.0，映射为空。 */
        val EMPTY = FrayEdgeBlankSummary(
            total = 0,
            recoveredCount = 0,
            normalCount = 0,
            recoveryRate = 0.0,
            byCase = emptyMap()
        )
    }
}

/**
 * 兜底统计器：对一批 [FrayEdgeBlankResult] 做工况分布聚合。
 * 适用条件：结果已由 Host 识别并清洗；本类只统计，不重复纠正数值。
 */
class FrayEdgeStats {

    /** 汇总入口；空列表回 [FrayEdgeBlankSummary.EMPTY]，回收率分母先判空防除零。 */
    fun summarize(results: List<FrayEdgeBlankResult>): FrayEdgeBlankSummary {
        if (results.isEmpty()) {
            return FrayEdgeBlankSummary.EMPTY
        }

        val total = results.size
        val recoveredCount = results.count { it.recovered }
        val normalCount = results.count { !it.recovered }
        val byCase = results.groupingBy { it.caseKey }.eachCount()

        // 回收率 = 已纠正样本 / 总样本；总样本为零时给 0.0。
        val recoveryRate = if (total == 0) 0.0 else recoveredCount.toDouble() / total

        return FrayEdgeBlankSummary(
            total = total,
            recoveredCount = recoveredCount,
            normalCount = normalCount,
            recoveryRate = recoveryRate,
            byCase = byCase
        )
    }

    /** 取指定工况的样本数；无样本返回 0，不抛异常。 */
    fun countOfCase(results: List<FrayEdgeBlankResult>, caseKey: String): Int {
        return results.count { it.caseKey == caseKey }
    }

    /** 清洗后平均直径：只在已兜底样本上求均值，用于核对默认值是否被正确夹紧。 */
    fun averageRecoveredDiameter(results: List<FrayEdgeBlankResult>): Double {
        val recovered = results.filter { it.recovered }
        if (recovered.isEmpty()) {
            return 0.0
        }
        return recovered.sumOf { it.diameterCm } / recovered.size
    }

    /** 兜底样本的三项平均尺寸：直径、厚度、绳径一并汇总，空池回全零。 */
    fun averageSafeDimensions(results: List<FrayEdgeBlankResult>): Triple<Double, Double, Double> {
        val recovered = results.filter { it.recovered }
        if (recovered.isEmpty()) {
            return Triple(0.0, 0.0, 0.0)
        }
        val n = recovered.size
        val avgD = recovered.sumOf { it.diameterCm } / n
        val avgH = recovered.sumOf { it.thicknessCm } / n
        val avgR = recovered.sumOf { it.ropeDiameterCm } / n
        return Triple(avgD, avgH, avgR)
    }

    /** 工况标签清单：按样本顺序罗列，供报告逐条对照六种兜底。 */
    fun caseLabelList(results: List<FrayEdgeBlankResult>): List<String> {
        return results.map { it.caseLabel }
    }

    /**
     * 指定工况在总样本中的占比：分母为总样本数；总样本为零回 0.0。
     * 与回收率口径不同：这里按单工况看分布，便于定位哪类坏输入最多。
     */
    fun ratioOfCase(results: List<FrayEdgeBlankResult>, caseKey: String): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.caseKey == caseKey }.toDouble() / results.size
    }

    /** 是否存在未纠正样本：正常样本不算未纠正；本模块只统计 recovered=false 且非正常的边缘情况。 */
    fun hasUnrecovered(results: List<FrayEdgeBlankResult>): Boolean {
        return results.any { !it.recovered && it.caseKey != FrayEdgeBlankResult.CASE_NORMAL }
    }
}
