package io.legado.app.core.host.aromakeepweight

/**
 * 双权重排序批次汇总宿主。
 * 占比均值只在有效批次上计算；无效批次计入 invalidCount，不摊薄两段份额。
 */
class AromakeepweightStats {

    /** 汇总一批打分结果；空列表返回全零统计。 */
    fun summarize(scored: List<AromakeepweightScored>): AromakeepweightStatsSnapshot {
        val total = scored.size
        val valid = scored.filter { it.valid }
        val invalid = total - valid.size

        val top = valid.minByOrNull { it.rank }?.batchId ?: ""
        val avgAromaShare = if (valid.isEmpty()) {
            0.0
        } else {
            valid.sumOf { it.aromaShare } / valid.size
        }
        val avgCharcoalShare = if (valid.isEmpty()) {
            0.0
        } else {
            valid.sumOf { it.charcoalShare } / valid.size
        }
        val schemeUsed = valid.firstOrNull()?.schemeKey ?: AromakeepweightConst.SCHEME_BALANCED

        return AromakeepweightStatsSnapshot(
            total = total,
            validCount = valid.size,
            invalidCount = invalid,
            topBatchId = top,
            avgAromaShare = avgAromaShare,
            avgCharcoalShare = avgCharcoalShare,
            schemeUsed = schemeUsed
        )
    }

    /** 某名次批次编号；无记录返回空串。 */
    fun batchAtRank(scored: List<AromakeepweightScored>, rank: Int): String =
        scored.firstOrNull { it.valid && it.rank == rank }?.batchId ?: ""

    /** 有效批次平均分；空列表记 0。 */
    fun avgScore(scored: List<AromakeepweightScored>): Double {
        val valid = scored.filter { it.valid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.score } / valid.size
    }

    /** 两段占比平均差距：越大说明批次胜负越集中在某一段。 */
    fun avgShareGap(scored: List<AromakeepweightScored>): Double {
        val valid = scored.filter { it.valid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { kotlin.math.abs(it.aromaShare - it.charcoalShare) } / valid.size
    }

    /** 香气段领先的批次数：香气占比高于耗炭占比即记一段。 */
    fun aromaLeadingCount(scored: List<AromakeepweightScored>): Int =
        scored.count { it.valid && it.aromaShare > it.charcoalShare }

    /** 名次表：批次编号 → 名次；无效批次不入表。 */
    fun rankMap(scored: List<AromakeepweightScored>): Map<String, Int> =
        scored.filter { it.valid }.associate { it.batchId to it.rank }

    /** 首名编号；无有效批次返回空串。 */
    fun topBatch(scored: List<AromakeepweightScored>): String =
        scored.filter { it.valid }.minByOrNull { it.rank }?.batchId ?: ""

    /** 两套方案排名一致的批次数：按编号对齐名次比较，名次都存在才计入。 */
    fun rankAgreement(
        first: List<AromakeepweightScored>,
        second: List<AromakeepweightScored>
    ): Int {
        val left = rankMap(first)
        val right = rankMap(second)
        return left.count { (id, rank) -> right[id] != null && right[id] == rank }
    }

    /** 有效批次条数；无效记录不计入。 */
    fun validCount(scored: List<AromakeepweightScored>): Int =
        scored.count { it.valid }

    /** 无效批次占比；空列表记 0。 */
    fun invalidRatio(scored: List<AromakeepweightScored>): Double {
        if (scored.isEmpty()) return 0.0
        return scored.count { !it.valid }.toDouble() / scored.size
    }

    /** 首名批次总分；无有效批次记 0。 */
    fun firstRankScore(scored: List<AromakeepweightScored>): Double =
        scored.filter { it.valid }.minByOrNull { it.rank }?.score ?: 0.0

    /** 有效批次占比；空列表记 0，防除零。 */
    fun validRatio(scored: List<AromakeepweightScored>): Double {
        if (scored.isEmpty()) return 0.0
        return scored.count { it.valid }.toDouble() / scored.size
    }
}
