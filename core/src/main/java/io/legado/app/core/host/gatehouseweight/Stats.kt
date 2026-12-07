package io.legado.app.core.host.gatehouseweight

/**
 * 双权重排序派生统计层。
 * 只消费 Host 的排序报告；汇总指标在空报告下回安全默认值，分母为 0 一律记 0，禁除零。
 */
class GatehouseWeightStats {

    /** 排序汇总指标。 */
    data class WeightStats(
        /** 条目数。 */
        val count: Int,
        /** 总分和。 */
        val totalScore: Double,
        /** 平均分。 */
        val meanScore: Double,
        /** 首尾分差：第一名减最后一名。 */
        val scoreSpread: Double,
        /** 面积段平均占比。 */
        val avgAreaShare: Double,
        /** 防御段平均占比。 */
        val avgDefenseShare: Double,
        /** 第一名条目 id；空报告为空串。 */
        val strongestId: String,
        /** 最后一名条目 id；空报告为空串。 */
        val weakestId: String,
    )

    /** 派生排序汇总。 */
    fun derive(report: WeightReport): WeightStats {
        val entries = report.entries
        val count = entries.size
        val totalScore = entries.sumOf { it.score }
        // 平均分：条目数为 0 时记 0，避免除零。
        val meanScore = if (count > 0) totalScore / count else 0.0
        // 首尾分差：排名已按降序，首条减末条；不足两条记 0。
        val scoreSpread = if (count >= 2) entries.first().score - entries.last().score else 0.0
        // 两段平均占比：按条目平均，空列表记 0。
        val avgAreaShare = if (count > 0) entries.map { it.areaShare }.average() else 0.0
        val avgDefenseShare = if (count > 0) entries.map { it.defenseShare }.average() else 0.0
        val strongestId = entries.firstOrNull()?.id ?: ""
        val weakestId = entries.lastOrNull()?.id ?: ""

        return WeightStats(
            count = count,
            totalScore = totalScore,
            meanScore = meanScore,
            scoreSpread = scoreSpread,
            avgAreaShare = avgAreaShare,
            avgDefenseShare = avgDefenseShare,
            strongestId = strongestId,
            weakestId = weakestId,
        )
    }

    /** 方案口径说明：把权重与用途拼成一行文案。 */
    fun schemeSummary(report: WeightReport): String {
        val s = report.scheme
        return "${s.description}（面积 ${"%.2f".format(s.areaWeight)} / " +
            "防御 ${"%.2f".format(s.defenseWeight)}）"
    }

    /** TopK id 清单：按排名顺序取出，供卡片列表直接渲染。 */
    fun topKIds(report: WeightReport): List<String> = report.topK.map { it.id }

    /**
     * 贡献平衡判断：防御段平均占比高于面积段视为偏防御导向。
     * 为什么用平均占比而不是权重：占比反映样本实际贡献结构，权重只是设计口径。
     */
    fun balanceLabel(stats: WeightStats): String = when {
        stats.count == 0 -> "空榜"
        stats.avgDefenseShare > stats.avgAreaShare -> "偏防御"
        stats.avgAreaShare > stats.avgDefenseShare -> "偏面积"
        else -> "均衡"
    }

    /** 单条目贡献分解文案：面积段与防御段各占多少，供明细行展示。 */
    fun contributionLine(entry: RankedEntry): String =
        "${entry.id} 总分 ${"%.3f".format(entry.score)}" +
            "（面积 ${"%.0f".format(entry.areaShare * 100)}% / " +
            "防御 ${"%.0f".format(entry.defenseShare * 100)}%）"

    /** 榜单集中度：首尾分差占平均分的比例；平均分为 0 时记 0，避免除零。 */
    fun concentration(stats: WeightStats): Double =
        if (stats.meanScore > 0.0) stats.scoreSpread / stats.meanScore else 0.0

    /** 按 id 查名次；id 不存在返回 0，不抛异常。 */
    fun rankOf(report: WeightReport, id: String): Int =
        report.entries.firstOrNull { it.id == id }?.rank ?: 0

    /**
     * 条目百分位：名次 / 总数，取值 0–1；总数为 0 记 0。
     * 为什么用名次而不是分数：百分位回答"排在百分之几之前"，与绝对分数解耦。
     */
    fun percentile(report: WeightReport, id: String): Double {
        val entry = report.entries.firstOrNull { it.id == id } ?: return 0.0
        val total = report.entries.size
        return if (total > 0) entry.rank.toDouble() / total.toDouble() else 0.0
    }

    /** 对照汇总：防御方案下排名上升的条目数。 */
    fun risingCount(comparison: List<SchemeComparison>): Int =
        comparison.count { it.rankDelta < 0 }

    /** 对照汇总：两套方案分数差最大的条目 id；空清单返回空串。 */
    fun mostShiftedId(comparison: List<SchemeComparison>): String =
        comparison.maxByOrNull {
            Math.abs(it.defenseFirstScore - it.balancedScore)
        }?.id ?: ""

    /** 榜单是否有同分并列：相邻名次分数相等即存在并列。 */
    fun hasTie(report: WeightReport): Boolean =
        report.entries.zipWithNext().any { (a, b) -> a.score == b.score }

    /** 分数档位文案：按总分高/中/低粗分，供列表标签着色使用。 */
    fun scoreBand(entry: RankedEntry): String = when {
        entry.score >= 0.75 -> "优选"
        entry.score >= 0.4 -> "中等"
        entry.score > 0.0 -> "偏弱"
        else -> "垫底"
    }

    /** 榜单首尾条目对照文案：第一名与最后一名的 id 与分数，供报告开头摘要。 */
    fun spreadLine(stats: WeightStats): String = when {
        stats.count == 0 -> "空榜"
        stats.count == 1 -> "仅 ${stats.strongestId}"
        else -> "${stats.strongestId} 领先 ${stats.weakestId}，分差 ${"%.3f".format(stats.scoreSpread)}"
    }
}
