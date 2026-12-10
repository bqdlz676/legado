package io.legado.app.core.host.seamsealweight

import kotlin.math.abs

/**
 * 用板量—双权重排序汇总 Stats。
 * 职责：对排名条目做均分、最佳条目、两项总量与有效率统计；空列表返回零值口径，不抛异常。
 */
object SeamSealWeightStats {

    /** 汇总主入口：条目原始清单 + 已排名条目一起入参，有效率按原始清单算。 */
    fun summarize(
        items: List<SeamSealWeightItem>,
        entries: List<SeamSealWeightEntry>,
        scheme: SeamSealWeightScheme
    ): SeamSealWeightSummary {
        val valid = items.filter { it.isValid() }
        val invalid = items.filter { !it.isValid() }
        val avgScore = if (entries.isEmpty()) 0.0 else entries.sumOf { it.score } / entries.size
        val best = entries.firstOrNull()?.name ?: ""

        return SeamSealWeightSummary(
            schemeLabel = scheme.label,
            sampleCount = items.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            bestName = best,
            avgScore = avgScore,
            totalVolume = valid.sumOf { it.volume },
            totalBoardUsage = valid.sumOf { it.boardUsage }
        )
    }

    /** 有效率：可参与排序的条目占比；空列表返回 0.0。 */
    fun validRatio(items: List<SeamSealWeightItem>): Double {
        if (items.isEmpty()) return 0.0
        return items.count { it.isValid() }.toDouble() / items.size.toDouble()
    }

    /** 容积段占比合计：正常口径应趋近 1；总量为 0 时合计为 0。 */
    fun volumeShareSum(entries: List<SeamSealWeightEntry>): Double =
        entries.sumOf { it.volumeShare }

    /** 耗板段占比合计：正常口径应趋近 1；总量为 0 时合计为 0。 */
    fun boardShareSum(entries: List<SeamSealWeightEntry>): Double =
        entries.sumOf { it.boardShare }

    /** 最高得分：挑第一名；空排名返回 0.0。 */
    fun topScore(entries: List<SeamSealWeightEntry>): Double =
        entries.firstOrNull()?.score ?: 0.0

    /** 最低得分：挑末名；空排名返回 0.0。 */
    fun bottomScore(entries: List<SeamSealWeightEntry>): Double =
        entries.lastOrNull()?.score ?: 0.0

    /** 首尾得分差：第一名与末名的分差，衡量批次拉开档次的程度；空排名返回 0.0。 */
    fun scoreGap(entries: List<SeamSealWeightEntry>): Double =
        topScore(entries) - bottomScore(entries)

    /** 容积占比极差：最大与最小容积段占比之差，看容积是否集中在少数条目。 */
    fun volumeShareSpread(entries: List<SeamSealWeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val shares = entries.map { it.volumeShare }
        return (shares.maxOrNull() ?: 0.0) - (shares.minOrNull() ?: 0.0)
    }

    /** 贡献分解是否闭合：容积贡献加省板贡献与总分差值在容差内即视为闭合。 */
    fun decompositionClosed(entry: SeamSealWeightEntry, tolerance: Double = 1e-9): Boolean {
        val recomposed = entry.volumeContribution + entry.boardContribution
        return abs(recomposed - entry.score) <= tolerance
    }

    /** 不合格原因计数：按原因分组；全合格返回空表。 */
    fun invalidReasonCounts(items: List<SeamSealWeightItem>): Map<SeamSealInvalidReason, Int> =
        items.filter { !it.isValid() }
            .groupingBy { it.invalidReason() }
            .eachCount()

    /** 平均耗板量：合法条目耗板量均值，备料总量参考；空列表返回 0.0。 */
    fun avgBoardUsage(items: List<SeamSealWeightItem>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.boardUsage } / valid.size
    }

    /** 平均容积：合法条目容积均值；空列表返回 0.0。 */
    fun avgVolume(items: List<SeamSealWeightItem>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.volume } / valid.size
    }

    /** 领头条目名：与 Host.bestName 对齐，汇总层单独留一条便于报表直取。 */
    fun leaderName(entries: List<SeamSealWeightEntry>): String =
        entries.firstOrNull()?.name ?: ""

    /** 平均容积段占比：各条目容积占比均值；空排名返回 0.0。 */
    fun avgVolumeShare(entries: List<SeamSealWeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.sumOf { it.volumeShare } / entries.size
    }

    /** 平均耗板段占比：各条目耗板占比均值；空排名返回 0.0。 */
    fun avgBoardShare(entries: List<SeamSealWeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.sumOf { it.boardShare } / entries.size
    }

    /** 合法条目名清单：按原始顺序列出，供下料单回勾；全非法返回空表。 */
    fun validItemNames(items: List<SeamSealWeightItem>): List<String> =
        items.filter { it.isValid() }.map { it.name }

    /** 非法条目名清单：按原始顺序列出，供退回返工勾单；全合法返回空表。 */
    fun invalidItemNames(items: List<SeamSealWeightItem>): List<String> =
        items.filter { !it.isValid() }.map { it.name }

    /** 条目总数：原始清单长度，与汇总 sampleCount 对齐。 */
    fun sampleCount(items: List<SeamSealWeightItem>): Int = items.size

    /** 非法条数：不合格条目计数，与汇总 invalidCount 对齐。 */
    fun invalidCount(items: List<SeamSealWeightItem>): Int =
        items.count { !it.isValid() }

    /** 合法条数：可参与排序的条目计数，与汇总 validCount 对齐。 */
    fun validCount(items: List<SeamSealWeightItem>): Int =
        items.count { it.isValid() }
}
