package io.legado.app.core.host.sieveweight

/**
 * 双权重 Stats：批次均值、两套方案平均分与权重敏感面统计。
 * 空列表返回全零确定对象；统计只做聚合，不改动 Host 的打分口径。
 */
class SieveWeightStats {

    /** 百分数归一：非有限值按 0，再截断到 0..100；与 Host.normalize 同口径，夹紧前先守有限。 */
    private fun normalizePct(pct: Double): Double {
        val safe = if (pct.isNaN() || pct.isInfinite()) 0.0 else pct
        return safe.coerceIn(0.0, 100.0)
    }

    /** 平均净度：归一后取算术平均；非有限记录按 0 计入，不把 NaN 带进均值。 */
    fun averagePurity(records: List<BatchRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.map { normalizePct(it.purityPct) }.average()
    }

    /** 平均损失率：口径同平均净度，损失越低越好，汇总只呈现数值不做方向翻转。 */
    fun averageLoss(records: List<BatchRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.map { normalizePct(it.lossRatePct) }.average()
    }

    /** 方案平均分：在给定方案下逐条打分后取均值；空批记 0。 */
    fun averageScore(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        if (records.isEmpty()) return 0.0
        return records.map { host.score(it, scheme).total }.average()
    }

    /** 汇总主入口：一次产出净度、损失与两套方案平均分，供报表一行呈现。 */
    fun summarize(host: SieveWeightHost, records: List<BatchRecord>): WeightSummary {
        return WeightSummary(
            count = records.size,
            avgPurity = averagePurity(records),
            avgLoss = averageLoss(records),
            avgScoreBalanced = averageScore(host, records, WeightScheme.BALANCED),
            avgScorePurityFirst = averageScore(host, records, WeightScheme.PURITY_FIRST)
        )
    }

    /** 权重敏感条数：净度优先方案下总分抬升的记录数；占比高说明批次间净度分化大。 */
    fun puritySensitiveCount(host: SieveWeightHost, records: List<BatchRecord>): Int {
        return records.count { host.schemeGap(it) > 0.0 }
    }

    /** 方案敏感率：敏感条数占全批比例；空批记 0。 */
    fun puritySensitiveRatio(host: SieveWeightHost, records: List<BatchRecord>): Double {
        if (records.isEmpty()) return 0.0
        return puritySensitiveCount(host, records).toDouble() / records.size.toDouble()
    }

    /** 榜首记录：给定方案下总分最高者；并列按 id 升序，与 Host 排行口径一致。 */
    fun topRecord(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): RankEntry? {
        return host.rankAll(records, scheme).firstOrNull()
    }

    /** 贡献结构占比：净度段绝对值占两段绝对值之和的比例，用于判断分数由哪段撑起。 */
    fun purityShare(breakdown: ScoreBreakdown): Double {
        val totalAbs = kotlin.math.abs(breakdown.purityContrib) + kotlin.math.abs(breakdown.lossContrib)
        if (totalAbs == 0.0) return 0.0
        return kotlin.math.abs(breakdown.purityContrib) / totalAbs
    }

    /** 合格条数：通过双门槛的批次数量；判定口径与 Host.qualify 一致。 */
    fun qualifiedCount(host: SieveWeightHost, records: List<BatchRecord>): Int {
        return host.qualifyAll(records).count { it.qualified }
    }

    /** 合格率：合格条数占全批比例；空批记 0。 */
    fun qualifiedRatio(host: SieveWeightHost, records: List<BatchRecord>): Double {
        if (records.isEmpty()) return 0.0
        return qualifiedCount(host, records).toDouble() / records.size.toDouble()
    }

    /** 平均净度贡献：给定方案下净度段算术平均，反映批次净度整体撑分水平。 */
    fun avgPurityContrib(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        if (records.isEmpty()) return 0.0
        return records.map { host.score(it, scheme).purityContrib }.average()
    }

    /** 平均损失贡献：给定方案下损失段算术平均，恒为非正；数值越接近 0 损耗越小。 */
    fun avgLossContrib(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        if (records.isEmpty()) return 0.0
        return records.map { host.score(it, scheme).lossContrib }.average()
    }

    /** 榜首一致性：两套方案榜首是否为同一批次；空批返回 false。 */
    fun schemeLeaderAgrees(host: SieveWeightHost, records: List<BatchRecord>): Boolean {
        val left = host.leaderId(records, WeightScheme.BALANCED) ?: return false
        val right = host.leaderId(records, WeightScheme.PURITY_FIRST) ?: return false
        return left == right
    }

    /** 分数跨度：给定方案下最高分减最低分；跨度大说明批次分化明显。 */
    fun scoreSpread(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        if (records.isEmpty()) return 0.0
        val scores = records.map { host.score(it, scheme).total }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 分数分档：高分 [0.5,1]、中分 [0,0.5)、低分 [-1,0)；返回三档计数便于柱状图。 */
    fun scoreBrackets(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Triple<Int, Int, Int> {
        var high = 0
        var mid = 0
        var low = 0
        for (r in records) {
            val total = host.score(r, scheme).total
            when {
                total >= 0.5 -> high++
                total >= 0.0 -> mid++
                else -> low++
            }
        }
        return Triple(high, mid, low)
    }

    /** 末位记录：给定方案下总分最低者；并列按 id 升序，与 Host 排序口径一致。 */
    fun worstRecord(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): RankEntry? {
        return host.rankAll(records, scheme).lastOrNull()
    }

    /** 平均方案差值：净度优先减均衡的均值；为正说明整批更吃净度权重。 */
    fun avgSchemeGap(host: SieveWeightHost, records: List<BatchRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.map { host.schemeGap(it) }.average()
    }

    /** 双方案榜首：分别返回两套方案的榜首 id，供一致性对照。 */
    fun leadersBoth(host: SieveWeightHost, records: List<BatchRecord>): Pair<String?, String?> {
        return host.leaderId(records, WeightScheme.BALANCED) to
            host.leaderId(records, WeightScheme.PURITY_FIRST)
    }

    /** 合格编号直取：转发 Host.qualifiedIds，报表层不必再拼判定逻辑。 */
    fun qualifiedIds(host: SieveWeightHost, records: List<BatchRecord>): List<String> {
        return host.qualifiedIds(records)
    }

    /** 损失最重记录：损失率最高者；并列取净度较低者，空批返回 null。 */
    fun worstLossRecord(records: List<BatchRecord>): BatchRecord? {
        return records.maxByOrNull { it.lossRatePct }
    }

    /** 平均净度贡献占比：逐条 purityShare 后取均值，反映整批分数由净度撑起的程度。 */
    fun avgPurityShare(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        if (records.isEmpty()) return 0.0
        return records.map { purityShare(host.score(it, scheme)) }.average()
    }

    /** 方案总分均值：给定方案下总分算术平均；与 avgScore 口径一致，单列便于对照。 */
    fun avgTotal(host: SieveWeightHost, records: List<BatchRecord>, scheme: WeightScheme): Double {
        return averageScore(host, records, scheme)
    }
}
