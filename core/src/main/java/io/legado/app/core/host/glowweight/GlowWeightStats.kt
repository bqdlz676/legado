package io.legado.app.core.host.glowweight

/**
 * 双权重排序汇总 Stats：对比两套方案的排序结果与得分分布。
 * 只消费 Host 的 ScoreEntry，不另立加权口径。
 */
data class WeightSummary(
    val lampCount: Int,
    val schemeLabel: String,
    val avgScore: Double,
    val avgLightShare: Double,
    val avgPaperShare: Double,
    val topLabel: String?
)

/**
 * 排序汇总器：纯函数，幂等复算结果一致。
 */
class GlowWeightStats {

    private val host = GlowWeightHost()

    /** 单方案汇总：均分、两段贡献占比均值、榜首标识。 */
    fun summarize(lamps: List<GlowLamp>, scheme: WeightScheme): WeightSummary {
        val entries = host.rank(lamps, scheme)
        val avgScore = avgOf(entries.map { it.score })
        val avgLight = avgOf(entries.map { it.lightShare })
        val avgPaper = avgOf(entries.map { it.paperShare })
        val top = entries.firstOrNull()?.lamp?.label

        return WeightSummary(
            lampCount = entries.size,
            schemeLabel = scheme.label,
            avgScore = avgScore,
            avgLightShare = avgLight,
            avgPaperShare = avgPaper,
            topLabel = top
        )
    }

    /**
     * 两套方案榜首是否一致。
     * 一致说明排序结论对权重不敏感；不一致说明权重倾向会改变首选灯盏。
     * 空表两侧都无榜首，按一致处理。
     */
    fun topStable(lamps: List<GlowLamp>): Boolean {
        val balanced = host.rank(lamps, WeightScheme.BALANCED).firstOrNull()?.lamp?.label
        val saving = host.rank(lamps, WeightScheme.PAPER_SAVING).firstOrNull()?.lamp?.label
        return balanced == saving
    }

    /**
     * 方案间名次翻转条数：同一灯盏在两方案中的名次差。
     * 翻转多说明省纸倾向会明显改写排队顺序，供工艺取舍参考。
     */
    fun flippedCount(lamps: List<GlowLamp>): Int {
        if (lamps.isEmpty()) {
            return 0
        }
        val balanced = host.rank(lamps, WeightScheme.BALANCED).associateBy { it.lamp.label }
        val saving = host.rank(lamps, WeightScheme.PAPER_SAVING).associateBy { it.lamp.label }
        return lamps.count { lamp ->
            val a = balanced[lamp.label]?.rank ?: 0
            val b = saving[lamp.label]?.rank ?: 0
            a != b
        }
    }

    /**
     * 某条目贡献占比是否自洽：两段占比均非负且和约为 1。
     * 验收用：逐条排除占比算穿、算负的情况。
     */
    fun sharesCoherent(entry: ScoreEntry): Boolean {
        val sum = entry.shareSum()
        return entry.lightShare >= 0.0 &&
            entry.paperShare >= 0.0 &&
            sum in 0.99..1.01
    }

    /** 平均分工具：空集合回落零，分母先判零。 */
    private fun avgOf(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum() / values.size
    }

    /** 得分分段分布：优选 / 中段 / 待改各多少盏，供选型分层。 */
    fun bandDistribution(lamps: List<GlowLamp>, scheme: WeightScheme): Map<ScoreBand, Int> {
        return host.rank(lamps, scheme).groupingBy { host.bandOf(it) }.eachCount()
    }

    /**
     * 两方案 TopK 重合数：榜单头部在不同权重下的稳定程度。
     * K 大于灯盏数时按全量比较；K ≤ 0 重合零。
     */
    fun topKOverlap(lamps: List<GlowLamp>, k: Int): Int {
        if (k <= 0 || lamps.isEmpty()) {
            return 0
        }
        val a = host.topK(lamps, WeightScheme.BALANCED, k).map { it.lamp.label }.toSet()
        val b = host.topK(lamps, WeightScheme.PAPER_SAVING, k).map { it.lamp.label }.toSet()
        return a.intersect(b).size
    }

    /** 某方案平均名次：名次从 1 起，空表回落零。 */
    fun averageRank(lamps: List<GlowLamp>, scheme: WeightScheme): Double {
        val entries = host.rank(lamps, scheme)
        if (entries.isEmpty()) {
            return 0.0
        }
        return entries.map { it.rank }.average()
    }

    /** 候选入选率：达标灯盏占比，分母先判零。 */
    fun eligibleRatio(lamps: List<GlowLamp>): Double {
        if (lamps.isEmpty()) {
            return 0.0
        }
        return host.eligible(lamps).size.toDouble() / lamps.size
    }

    /** 视图分段是否与得分一致：逐条复核落段口径没有漂移。 */
    fun viewsBandConsistent(lamps: List<GlowLamp>, scheme: WeightScheme): Boolean {
        return host.views(lamps, scheme).all { view ->
            ScoreBand.ofScore(view.score) == view.band
        }
    }

    /** 优选段条数：得分落入 HIGH 档的灯盏数。 */
    fun highBandCount(lamps: List<GlowLamp>, scheme: WeightScheme): Int {
        return host.rank(lamps, scheme).count { host.bandOf(it) == ScoreBand.HIGH }
    }

    /** 候选灯盏数：通过透光与耗纸双阈值的条目数。 */
    fun eligibleCount(lamps: List<GlowLamp>): Int = host.eligible(lamps).size

    /**
     * 榜单首尾得分差：头部与尾部得分拉开的幅度。
     * 差为零说明整批灯盏水平接近；空表或单盏回落零，不做除法。
     */
    fun scoreSpread(lamps: List<GlowLamp>, scheme: WeightScheme): Double {
        val entries = host.rank(lamps, scheme)
        if (entries.size < 2) {
            return 0.0
        }
        return entries.first().score - entries.last().score
    }
}
