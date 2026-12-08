package io.legado.app.core.host.drainholeweight

/**
 * 双权重排序批量汇总（drainholeweight）。
 * 看整批评分均值、最高分与头名盆品，供排序结论兜底复核。
 */

/** 批量汇总结果。 */
data class DrainholeWeightStats(
    val total: Int,
    val scheme: WeightScheme,
    val avgScore: Double,
    val maxScore: Double,
    val top1Id: String
)

/** 汇总计算器：纯函数，重复汇总结果一致。 */
object DrainholeWeightStatsKeeper {

    /** 汇总评分行；空表头名记为空串，均值与最高分归零。 */
    fun summarize(rows: List<DrainholeScoreRow>): DrainholeWeightStats {
        val total = rows.size
        val avg = if (total == 0) 0.0 else rows.map { it.score }.average()
        val max = rows.maxByOrNull { it.score }?.score ?: 0.0
        val top1 = rows.firstOrNull()?.id ?: ""
        val scheme = rows.firstOrNull()?.scheme ?: WeightScheme.BALANCED
        return DrainholeWeightStats(
            total = total,
            scheme = scheme,
            avgScore = avg,
            maxScore = max,
            top1Id = top1
        )
    }

    /** 两套方案各跑一遍汇总，便于横向对照偏好差异。 */
    fun compareSchemes(items: List<DrainholeWeightItem>): Map<WeightScheme, DrainholeWeightStats> {
        val balanced = DrainholeWeightHost.rank(items, WeightScheme.BALANCED)
        val volumeFirst = DrainholeWeightHost.rank(items, WeightScheme.VOLUME_FIRST)
        return mapOf(
            WeightScheme.BALANCED to summarize(balanced),
            WeightScheme.VOLUME_FIRST to summarize(volumeFirst)
        )
    }

    /** 贡献分解是否自洽：两段占比之和在容差内为 1（总分大于 0 时）。 */
    fun decompositionBalanced(row: DrainholeScoreRow, tolerance: Double = 1e-9): Boolean {
        if (row.score <= 0.0) return row.volShare == 0.0 && row.ventShare == 0.0
        val sum = row.volShare + row.ventShare
        return kotlin.math.abs(sum - 1.0) <= tolerance
    }

    /** 分数段归组计数：TOP / MIDDLE / LOW 三档条数。 */
    fun bandBreakdown(rows: List<DrainholeScoreRow>): Map<ScoreBand, Int> =
        rows.groupingBy { DrainholeWeightHost.scoreBand(it) }.eachCount()

    /** 指定分数段条数；未出现返回 0。 */
    fun countBand(rows: List<DrainholeScoreRow>, band: ScoreBand): Int =
        bandBreakdown(rows)[band] ?: 0

    /** 两套方案头名对照与领先幅度打包。 */
    fun compareTop1(items: List<DrainholeWeightItem>): SchemeComparison {
        val balanced = DrainholeWeightHost.top1(items, WeightScheme.BALANCED)
        val volumeFirst = DrainholeWeightHost.top1(items, WeightScheme.VOLUME_FIRST)
        val margin = DrainholeWeightHost.leadMargin(DrainholeWeightHost.rank(items, WeightScheme.BALANCED))
        return SchemeComparison(
            balancedTop1 = balanced?.id ?: "",
            volumeFirstTop1 = volumeFirst?.id ?: "",
            top1Stable = balanced?.id != null && balanced.id == volumeFirst?.id,
            leadMargin = margin
        )
    }

    /** 批次内最高分与最低分之差，看分数离散程度。 */
    fun scoreSpread(rows: List<DrainholeScoreRow>): Double {
        if (rows.isEmpty()) return 0.0
        val scores = rows.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 头名容积占比：头名靠容积还是透气拿分。 */
    fun top1ShareBreakdown(rows: List<DrainholeScoreRow>): Pair<Double, Double> {
        val top = rows.firstOrNull() ?: return 0.0 to 0.0
        return top.volShare to top.ventShare
    }

    /** 排序名次是否连续无并列遗漏：行数等于输入条数。 */
    fun rankComplete(rows: List<DrainholeScoreRow>, inputCount: Int): Boolean =
        rows.size == inputCount

    /** 前 K 名 id 列表；K 非法返回空表。 */
    fun topKIds(rows: List<DrainholeScoreRow>, k: Int): List<String> =
        if (k <= 0) emptyList() else rows.take(k).map { it.id }

    /** 相邻名次平均分差；不足两名返回 0。 */
    fun averageGap(rows: List<DrainholeScoreRow>): Double {
        val gaps = DrainholeWeightHost.rankGaps(rows)
        return if (gaps.isEmpty()) 0.0 else gaps.map { it.gap }.average()
    }

    /** 评分中位数；空集返回 0，偶数取中间两值平均。 */
    fun medianScore(rows: List<DrainholeScoreRow>): Double {
        val vals = rows.map { it.score }.sorted()
        if (vals.isEmpty()) return 0.0
        val mid = vals.size / 2
        return if (vals.size % 2 == 1) vals[mid] else (vals[mid - 1] + vals[mid]) / 2.0
    }

    /** 整批是否偏容积驱动：平均容积段占比高于透气段。 */
    fun volumeDriven(rows: List<DrainholeScoreRow>): Boolean =
        DrainholeWeightHost.averageVolShare(rows) > DrainholeWeightHost.averageVentShare(rows)

    /** 达标盆品种数：总分不低于阈值。 */
    fun qualifiedCount(rows: List<DrainholeScoreRow>, threshold: Double): Int =
        rows.count { DrainholeWeightHost.qualifies(it, threshold) }

    /** 达标率：达标条数占总量；空批返回 0。 */
    fun qualifiedRate(rows: List<DrainholeScoreRow>, threshold: Double): Double {
        if (rows.isEmpty()) return 0.0
        return qualifiedCount(rows, threshold).toDouble() / rows.size
    }

    /** 各分数段标签拼成一行，供分层展示。 */
    fun bandBreakdownText(rows: List<DrainholeScoreRow>): String =
        bandBreakdown(rows).entries.joinToString("；") { "${it.key}:${it.value}" }

    /** 两套方案头名 id 对照映射。 */
    fun top1ByScheme(items: List<DrainholeWeightItem>): Map<WeightScheme, String> = mapOf(
        WeightScheme.BALANCED to (DrainholeWeightHost.top1(items, WeightScheme.BALANCED)?.id ?: ""),
        WeightScheme.VOLUME_FIRST to (DrainholeWeightHost.top1(items, WeightScheme.VOLUME_FIRST)?.id ?: "")
    )

    /** 评分最高条目 id；空批返回空串。 */
    fun championId(rows: List<DrainholeScoreRow>): String = rows.firstOrNull()?.id ?: ""

    /** 整批评分是否集中：最高分与最低分差小于给定容差。 */
    fun scoresTight(rows: List<DrainholeScoreRow>, tolerance: Double): Boolean =
        scoreSpread(rows) <= tolerance

    /** 头名之外其余条目数；空批返回 0。 */
    fun runnersUp(rows: List<DrainholeScoreRow>): Int = (rows.size - 1).coerceAtLeast(0)

    /** 评分是否全部非负；归一化与加权后不应出现负分。 */
    fun allScoresNonNegative(rows: List<DrainholeScoreRow>): Boolean =
        rows.all { it.score >= 0.0 }

    /** 方案权重名称对照映射，供表头列名使用。 */
    fun schemeLabels(): Map<WeightScheme, String> = mapOf(
        WeightScheme.BALANCED to DrainholeWeightHost.schemeName(WeightScheme.BALANCED),
        WeightScheme.VOLUME_FIRST to DrainholeWeightHost.schemeName(WeightScheme.VOLUME_FIRST)
    )
}
