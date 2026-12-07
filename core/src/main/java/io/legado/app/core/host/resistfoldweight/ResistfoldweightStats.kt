package io.legado.app.core.host.resistfoldweight

/**
 * 排序结果汇总：TopK 条目的最高分、平均分与两条线的平均贡献占比。
 * 空列表返回全零统计；占比均值只对有效条目计算，避免零值稀释。
 */

/** 汇总结果：全部字段恒有确定值，上层渲染不需要判空 */
data class RankStats(
    val batchCount: Int,
    val validCount: Int,
    val topScore: Double,
    val meanScore: Double,
    val meanDepthShare: Double,
    val meanConsShare: Double
)

class ResistfoldweightStats {

    /** 主入口：对排序后条目列表做汇总；入参为空时返回零值统计 */
    fun summarize(ranked: List<RankedBatch>): RankStats {
        if (ranked.isEmpty()) {
            return zeroStats()
        }

        var valid = 0
        var scoreSum = 0.0
        var depthSum = 0.0
        var consSum = 0.0
        var top = 0.0

        for (item in ranked) {
            if (!item.valid) continue
            valid++
            scoreSum += item.score
            depthSum += item.depthShare
            consSum += item.consShare
            // 列表已按得分降序，首条即最高分；这里逐条比较兜底顺序被打乱的情况
            if (item.score > top) top = item.score
        }

        val meanScore = if (valid > 0) scoreSum / valid else 0.0
        val meanDepth = if (valid > 0) depthSum / valid else 0.0
        val meanCons = if (valid > 0) consSum / valid else 0.0

        return RankStats(
            batchCount = ranked.size,
            validCount = valid,
            topScore = top,
            meanScore = meanScore,
            meanDepthShare = meanDepth,
            meanConsShare = meanCons
        )
    }

    /** 贡献合计反查：单条目的两条线占比之和，应近似为 1（得分非零时） */
    fun shareTotal(item: RankedBatch): Double {
        return item.depthShare + item.consShare
    }

    /** 贡献均衡度：两条线平均占比之差，越接近 0 越均衡 */
    fun shareGap(stats: RankStats): Double {
        return kotlin.math.abs(stats.meanDepthShare - stats.meanConsShare)
    }

    /** 名次清单反查：返回名次到批次号的映射，供排名表按序渲染 */
    fun rankMap(ranked: List<RankedBatch>): Map<Int, String> {
        return ranked.associate { it.rank to it.id }
    }

    /** 有效条目平均得分反查：空列表回 0，不除零 */
    fun averageScore(ranked: List<RankedBatch>): Double {
        val valid = ranked.filter { it.valid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.score } / valid.size
    }

    /** 最高分批次号：取首条编号；空列表回空串 */
    fun topId(ranked: List<RankedBatch>): String = ranked.firstOrNull()?.id ?: ""

    /** 有效占比：有效条目 ÷ 列表条数；空列表回 0 */
    fun validRatio(ranked: List<RankedBatch>): Double {
        if (ranked.isEmpty()) return 0.0
        return ranked.count { it.valid }.toDouble() / ranked.size
    }

    /** 榜首名次反查：首条名次；空列表回 0 */
    fun topRank(ranked: List<RankedBatch>): Int {
        return ranked.firstOrNull()?.rank ?: 0
    }

    /** 得分区间：最高分减最低分；空列表回 0，不除零 */
    fun scoreSpan(ranked: List<RankedBatch>): Double {
        if (ranked.isEmpty()) return 0.0
        val scores = ranked.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 条目总数反查：列表条数，空列表为 0 */
    fun batchCount(ranked: List<RankedBatch>): Int = ranked.size

    /** 榜首深度份额反查：首条上染段占比；空列表回 0 */
    fun topDepthShare(ranked: List<RankedBatch>): Double {
        return ranked.firstOrNull()?.depthShare ?: 0.0
    }

    /** 榜首省靛份额反查：首条耗靛段占比；空列表回 0 */
    fun topConsShare(ranked: List<RankedBatch>): Double {
        return ranked.firstOrNull()?.consShare ?: 0.0
    }

    /** 空态构造：全零口径，与 Host 空结果对齐 */
    private fun zeroStats(): RankStats {
        return RankStats(
            batchCount = 0,
            validCount = 0,
            topScore = 0.0,
            meanScore = 0.0,
            meanDepthShare = 0.0,
            meanConsShare = 0.0
        )
    }
}
