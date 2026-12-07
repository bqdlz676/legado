package io.legado.app.core.host.patternrepeatweight

/**
 * 排序批次统计。
 *
 * Stats 独立于排序入口：Host 出榜，Stats 汇总得分与贡献结构；
 * 空榜返回零值外壳，不抛异常、不放 null。
 */

/** 榜单汇总量 */
data class RankStats(
    val count: Int,
    val top1Id: String,
    val avgScore: Double,
    val totalRepeatContrib: Double,
    val totalWorkContrib: Double,
    val repeatSplit: Double,
    val workSplit: Double
)

class PatternRepeatWeightStats {

    /** 汇总一条排序结果；空榜各量为 0，top1Id 为空串占位 */
    fun summarize(outcome: RankOutcome): RankStats {
        if (outcome.entries.isEmpty()) {
            return emptyStats()
        }
        var totalRepeat = 0.0
        var totalWork = 0.0
        var totalScore = 0.0
        for (entry in outcome.entries) {
            totalRepeat += entry.repeatContrib
            totalWork += entry.workContrib
            totalScore += entry.score
        }
        val top1 = outcome.entries.first().id
        return RankStats(
            count = outcome.entries.size,
            top1Id = top1,
            avgScore = totalScore / outcome.entries.size,
            totalRepeatContrib = totalRepeat,
            totalWorkContrib = totalWork,
            repeatSplit = if (totalScore > 0.0) totalRepeat / totalScore else 0.0,
            workSplit = if (totalScore > 0.0) totalWork / totalScore else 0.0
        )
    }

    /** 两条榜单前 K 名的交集条数；用于比较两套方案的头部稳定性 */
    fun topKOverlap(first: RankOutcome, second: RankOutcome, k: Int): Int {
        val a = first.entries.take(k).map { it.id }.toSet()
        val b = second.entries.take(k).map { it.id }.toSet()
        return a.intersect(b).size
    }

    /** 两条榜单名次一致的条目数；id 不在对方榜中记不一致 */
    fun rankAgreement(first: RankOutcome, second: RankOutcome): Int {
        val left = first.entries.associate { it.id to it.rank }
        val right = second.entries.associate { it.id to it.rank }
        var agree = 0
        for ((id, rank) in left) {
            if (right[id] == rank) agree += 1
        }
        return agree
    }

    /** 榜单总分；空榜记 0 */
    fun totalScore(outcome: RankOutcome): Double =
        outcome.entries.sumOf { it.score }

    /** 贡献分解是否自洽：每条花纹段加工时段等于总分；全部自洽返回 true */
    fun decompositionBalanced(outcome: RankOutcome): Boolean =
        outcome.entries.all {
            kotlin.math.abs((it.repeatContrib + it.workContrib) - it.score) <= 1e-9
        }

    /** 头部条目花纹段占比；空榜记 0 */
    fun top1RepeatShare(outcome: RankOutcome): Double =
        outcome.entries.firstOrNull()?.repeatShare() ?: 0.0

    /** 头部条目工时段占比；空榜记 0 */
    fun top1WorkShare(outcome: RankOutcome): Double =
        outcome.entries.firstOrNull()?.workShare() ?: 0.0

    /** 两套榜单名次发生变化的条目数；id 缺失视为不一致 */
    fun rankDrift(first: RankOutcome, second: RankOutcome): Int {
        val left = first.entries.associate { it.id to it.rank }
        val right = second.entries.associate { it.id to it.rank }
        var drift = 0
        for ((id, rank) in left) {
            if (right[id] != rank) drift += 1
        }
        return drift
    }

    /** 得分分档计数：低 <0.34、中 0.34–0.67、高 >0.67；阈值取三等分参考线 */
    fun scoreBuckets(outcome: RankOutcome): Map<String, Int> {
        var low = 0
        var mid = 0
        var high = 0
        for (entry in outcome.entries) {
            when {
                entry.score < 0.34 -> low += 1
                entry.score <= 0.67 -> mid += 1
                else -> high += 1
            }
        }
        return mapOf("low" to low, "mid" to mid, "high" to high)
    }

    /** 榜单平均花纹段贡献；空榜记 0 */
    fun avgRepeatContrib(outcome: RankOutcome): Double {
        if (outcome.entries.isEmpty()) return 0.0
        return outcome.entries.sumOf { it.repeatContrib } / outcome.entries.size
    }

    /** 榜单得分中位数；空榜记 0，偶数条取中间两值均值 */
    fun medianScore(outcome: RankOutcome): Double {
        if (outcome.entries.isEmpty()) return 0.0
        val sorted = outcome.entries.map { it.score }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 前 K 名条目 id；K 超出条数按全部返回 */
    fun topIds(outcome: RankOutcome, k: Int): List<String> =
        outcome.entries.take(k).map { it.id }

    /** 榜首得分；空榜记 0 */
    fun top1Score(outcome: RankOutcome): Double =
        outcome.entries.firstOrNull()?.score ?: 0.0

    /** 榜单平均工时段贡献；空榜记 0 */
    fun avgWorkContrib(outcome: RankOutcome): Double {
        if (outcome.entries.isEmpty()) return 0.0
        return outcome.entries.sumOf { it.workContrib } / outcome.entries.size
    }

    /** 得分低于阈值的条目列表，供尾部淘汰参考 */
    fun entriesBelowThreshold(outcome: RankOutcome, threshold: Double): List<RankEntry> =
        outcome.entries.filter { it.score < threshold }

    /** 名次是否从 1 起连续无缺号；供断言排名编排没有跳号 */
    fun ranksContinuous(outcome: RankOutcome): Boolean {
        val ranks = outcome.entries.map { it.rank }
        return ranks == ranks.indices.map { it + 1 }
    }

    private fun emptyStats(): RankStats = RankStats(
        count = 0,
        top1Id = "",
        avgScore = 0.0,
        totalRepeatContrib = 0.0,
        totalWorkContrib = 0.0,
        repeatSplit = 0.0,
        workSplit = 0.0
    )
}
