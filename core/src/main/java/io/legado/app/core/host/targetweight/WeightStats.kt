package io.legado.app.core.host.targetweight

/**
 * 排序结果统计层（weight 包）。
 * 只聚合 [RankingResult]，不重排；空结果返回零值，不抛、不 null。
 */
class WeightStats {

    /**
     * 排序汇总结果。
     * @param championId 榜首射手 id；空册记空串
     * @param runnerUpGap 榜首与次席总分差；不足两人记 0.0
     * @param totalTensionShare 入榜条目张力分量合计
     * @param totalRingShare 入榜条目环数分量合计
     * @param zeroScoreCount 总分记 0 的条目数
     * @param listedCount 入榜条目数
     */
    data class WeightSummary(
        val championId: String,
        val runnerUpGap: Double,
        val totalTensionShare: Double,
        val totalRingShare: Double,
        val zeroScoreCount: Int,
        val listedCount: Int
    )

    /**
     * 环数档分布条目。
     * @param band 档位注记
     * @param count 落入该档的条目数
     */
    data class RingBand(val band: String, val count: Int)

    /**
     * 汇总一批排序结果。分量合计用于核对「张力贡献 + 环数贡献 = 总分」的分解闭合。
     */
    fun summarize(result: RankingResult): WeightSummary {
        val entries = result.entries
        val champion = entries.firstOrNull()
        val gap = if (entries.size >= 2) champion!!.totalScore - entries[1].totalScore else 0.0
        val tensionSum = entries.sumOf { it.tensionShare }
        val ringSum = entries.sumOf { it.ringShare }
        val zeroCount = entries.count { it.totalScore == 0.0 }
        return WeightSummary(
            championId = champion?.shooter?.id ?: "",
            runnerUpGap = round4(gap),
            totalTensionShare = round4(tensionSum),
            totalRingShare = round4(ringSum),
            zeroScoreCount = zeroCount,
            listedCount = entries.size
        )
    }

    /**
     * 榜首条目；空册返回 null 由调用方判，本层不造假榜首。
     */
    fun champion(result: RankingResult): WeightEntry? {
        return result.entries.firstOrNull()
    }

    /**
     * 分量闭合校验：每条目两项分量之和应等于总分，容差内视为闭合。
     * 返回不闭合条目数，0 表示分解账对得上。
     */
    fun closedEntries(result: RankingResult, epsilon: Double = 1e-6): Int {
        return result.entries.count { entry ->
            Math.abs(entry.tensionShare + entry.ringShare - entry.totalScore) > epsilon
        }
    }

    /**
     * 入榜平均总分。空册记 0.0，避免除零。
     */
    fun averageScore(result: RankingResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return round4(result.entries.sumOf { it.totalScore } / result.entries.size)
    }

    /**
     * 前 N 名平均分。N ≤0 按全榜计；超过入榜人数截到入榜人数。
     * 榜首集团与后续群体的差距，靠前 N 均值对照全榜均值看出。
     */
    fun topNAverage(result: RankingResult, n: Int): Double {
        val size = result.entries.size
        if (size == 0) return 0.0
        val take = if (n <= 0) size else Math.min(n, size)
        val top = result.entries.take(take)
        return round4(top.sumOf { it.totalScore } / take)
    }

    /**
     * 环数三档分布：低环 0–3、中环 4–6、高环 7–10。
     * 档位固定写死，便于跨册对比射艺结构；越界环数已在执行层夹回区间。
     */
    fun ringBandDistribution(result: RankingResult): List<RingBand> {
        val entries = result.entries
        val low = entries.count { it.shooter.ringScore in 0..3 }
        val mid = entries.count { it.shooter.ringScore in 4..6 }
        val high = entries.count { it.shooter.ringScore in 7..10 }
        return listOf(
            RingBand("低环 0-3", low),
            RingBand("中环 4-6", mid),
            RingBand("高环 7-10", high)
        )
    }

    /**
     * 张力分量占比。入榜张力分量除以两项分量合计；合计为 0 时记 0.0，
     * 用于判断这一榜是靠弓力还是靠准头撑起。
     */
    fun tensionShareRatio(result: RankingResult): Double {
        val tension = result.entries.sumOf { it.tensionShare }
        val ring = result.entries.sumOf { it.ringShare }
        val total = tension + ring
        if (total <= 0.0) return 0.0
        return round4(tension / total)
    }

    /**
     * 双方案名次移动表。名次差为正表示环数方案下名次前移（数字变小），
     * 为负表示后移；缺项名次记 -1 时不参与差值计算。
     */
    fun rankMovement(rows: List<SchemeFaceoffRow>): List<Pair<String, Int>> {
        return rows.filter { it.tensionRank > 0 && it.ringRank > 0 }.map { row ->
            row.shooterId to (row.tensionRank - row.ringRank)
        }
    }

    /**
     * 入榜平均环数。环数是原始登记项，不归一，直接取整数均值；空册记 0.0。
     */
    fun averageRing(result: RankingResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return round4(result.entries.sumOf { it.shooter.ringScore }.toDouble() / result.entries.size)
    }

    /**
     * 零张力条目数。张力归一为 0 说明弓力登记缺失或为零，
     * 单列出来便于回查弓力录入，而不是混在零总分里。
     */
    fun zeroTensionCount(result: RankingResult): Int {
        return result.entries.count { it.tensionShare == 0.0 }
    }

    /**
     * 榜首姓名注记。空册记空串，台账榜单行直接取用。
     */
    fun championName(result: RankingResult): String {
        return champion(result)?.shooter?.name ?: ""
    }

    /**
     * 总分三档分布：高位 ≥0.7、中位 0.4–0.7、低位 <0.4。
     * 档位写死，用于看一榜得分是否集中；归一总分天然落在 0.0–1.0。
     */
    fun scoreBands(result: RankingResult): Map<String, Int> {
        val high = result.entries.count { it.totalScore >= 0.7 }
        val mid = result.entries.count { it.totalScore in 0.4..0.7 }
        val low = result.entries.count { it.totalScore < 0.4 }
        return mapOf("高位≥0.7" to high, "中位0.4-0.7" to mid, "低位<0.4" to low)
    }

    /**
     * 总分不低于阈值的条目数。阈值由台账给定，用于圈定高位集团。
     */
    fun entriesAbove(result: RankingResult, threshold: Double): Int {
        return result.entries.count { it.totalScore >= threshold }
    }

    /**
     * 入榜条目里张力最高者。取原始张力比较，不看归一总分；
     * 空册返回 null，由调用方判空。
     */
    fun strongestBow(result: RankingResult): WeightEntry? {
        return result.entries.maxByOrNull { it.shooter.tensionKgf }
    }

    /**
     * 入榜平均登记张力。原始张力不归一，便于回看册内弓力实际量级；空册记 0.0。
     */
    fun averageTension(result: RankingResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return round4(result.entries.sumOf { it.shooter.tensionKgf } / result.entries.size)
    }

    /**
     * 入榜最低总分。空册记 0.0；与榜首分差对照可看榜尾与头部的间距。
     */
    fun lowestScore(result: RankingResult): Double {
        return result.entries.minByOrNull { it.totalScore }?.totalScore ?: 0.0
    }

    /**
     * 入榜张力分量合计占比的反向项：环数分量占比。
     * 与 [tensionShareRatio] 互补，两项相加应为 1.0（分量合计非零时）。
     */
    fun ringShareRatio(result: RankingResult): Double {
        val tension = result.entries.sumOf { it.tensionShare }
        val ring = result.entries.sumOf { it.ringShare }
        val total = tension + ring
        if (total <= 0.0) return 0.0
        return round4(ring / total)
    }

    /** 四位修约，与执行层精度一致 */
    private fun round4(value: Double): Double {
        return Math.round(value * 10000.0) / 10000.0
    }
}
