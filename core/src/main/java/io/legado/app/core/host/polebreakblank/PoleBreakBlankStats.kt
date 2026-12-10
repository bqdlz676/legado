package io.legado.app.core.host.polebreakblank

/**
 * 兜底情形汇总 Stats（polebreakblank）。
 *
 * 统计一批输入里六类兜底各命中多少、回收成功多少、回收率多少。
 * 为什么汇总按情形计数：备料预检要知道异常主要来自空身还是细径，便于对症补料。
 */

/** 汇总结果；空批时计数为 0、回收率为 0.0，不抛异常。 */
data class PoleBreakBlankStats(
    val total: Int,
    val recovered: Int,
    val normal: Int,
    val byKind: Map<Int, Int>,
    val recoveryRatio: Double,
) {
    companion object {
        /** 空批兜底。 */
        fun empty(): PoleBreakBlankStats =
            PoleBreakBlankStats(0, 0, 0, emptyMap(), 0.0)
    }
}

object PoleBreakBlankStatsHost {

    /**
     * 汇总一批兜底结果。
     *
     * 口径：byKind 按错误码计数；recovered 为已回收到边界内的条数；
     * 回收率 = recovered / total，空批返回 0.0，禁除零。
     */
    fun summarize(results: List<PoleBreakBlankResult>): PoleBreakBlankStats {
        if (results.isEmpty()) return PoleBreakBlankStats.empty()

        var recovered = 0
        var normal = 0
        val byKind = HashMap<Int, Int>()

        for (result in results) {
            byKind[result.errorCode] = (byKind[result.errorCode] ?: 0) + 1
            if (result.recovered) recovered += 1 else normal += 1
        }

        val ratio = if (results.isNotEmpty()) recovered.toDouble() / results.size else 0.0
        return PoleBreakBlankStats(
            total = results.size,
            recovered = recovered,
            normal = normal,
            byKind = byKind,
            recoveryRatio = ratio,
        )
    }

    /** 指定情形命中条数；未命中返回 0。 */
    fun countOfKind(results: List<PoleBreakBlankResult>, kind: BlankKind): Int {
        val stats = summarize(results)
        return stats.byKind[kind.errorCode] ?: 0
    }

    /** 无需回收（正常）条目占比；空批返回 0.0，禁除零。 */
    fun normalRatio(results: List<PoleBreakBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        val stats = summarize(results)
        return stats.normal.toDouble() / stats.total
    }

    /** 命中的兜底情形标签去重列表；空批返回空表。 */
    fun recoveredKindLabels(results: List<PoleBreakBlankResult>): List<String> =
        results.filter { it.recovered }.map { it.kind.label }.distinct()

    /**
     * 不可回收条数：当前六类兜底均可回收，恒为 0；
     * 保留口径是为后续新增“无法回收”情形时统计口径不返工。
     */
    fun unrecoveredCount(results: List<PoleBreakBlankResult>): Int =
        results.count { !it.recovered && it.kind != BlankKind.NORMAL }

    /** 可回收情形是否全部回收成功；存在不可回收条目时返回 false。 */
    fun allRecovered(results: List<PoleBreakBlankResult>): Boolean =
        unrecoveredCount(results) == 0

    /** 回收后料长合计（米）；空批返回 0.0。 */
    fun recoveredLengthSum(results: List<PoleBreakBlankResult>): Double =
        results.sumOf { it.fallbackLengthM }

    /** 回收后平均竹径（厘米）；空批返回 0.0，禁除零。 */
    fun fallbackDiameterMean(results: List<PoleBreakBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.fallbackDiameterCm }.average()
    }

    /** 各条目错误码列表，按原顺序保留；供注记逐条回溯。 */
    fun errorCodes(results: List<PoleBreakBlankResult>): List<Int> =
        results.map { it.errorCode }

    /** 回收后料宽合计（米）；空批返回 0.0。 */
    fun recoveredWidthSum(results: List<PoleBreakBlankResult>): Double =
        results.sumOf { it.fallbackWidthM }

    /** 回收后平均料长（米）；空批返回 0.0，禁除零。 */
    fun fallbackLengthMean(results: List<PoleBreakBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.fallbackLengthM }.average()
    }

    /** 回收后平均料宽（米）；空批返回 0.0，禁除零。 */
    fun fallbackWidthMean(results: List<PoleBreakBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.fallbackWidthM }.average()
    }

    /** 各条目情形标签列表，按原顺序保留；正常条目记“正常”。 */
    fun kindLabels(results: List<PoleBreakBlankResult>): List<String> =
        results.map { it.kind.label }

    /** 回收后竹径合计（厘米）；空批返回 0.0。 */
    fun recoveredDiameterSum(results: List<PoleBreakBlankResult>): Double =
        results.sumOf { it.fallbackDiameterCm }

    /** 整批是否全部正常、无需回收；空批视为正常。 */
    fun isAllNormal(results: List<PoleBreakBlankResult>): Boolean =
        results.all { it.kind == BlankKind.NORMAL }

    /** 回收后筏身平面面积合计（平方米）；空批返回 0.0。 */
    fun fallbackAreaSum(results: List<PoleBreakBlankResult>): Double =
        results.sumOf { it.fallbackLengthM * it.fallbackWidthM }
}
