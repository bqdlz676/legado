package io.legado.app.core.host.rinseweight

/**
 * 洗次排序批次统计宿主。
 * 口径：统计对象为已排序结果条目；空结果返回零值或中性占位，禁止除零、禁止抛异常。
 */

/**
 * 排序批次聚合结果。
 * @param entryCount 参与统计的条目数
 * @param avgScore 条目平均综合得分
 * @param top1Score 榜首得分；空结果为 0
 * @param avgWaterShare 容水段平均占比
 * @param avgGlazeShare 耗釉段平均占比
 * @param glazeFavorCount 耗釉段占比高于容水段的条目数
 * @param waterFavorCount 容水段占比高于耗釉段的条目数
 * @param schemeLabel 本次方案中文注记
 */
data class RinseWeightSummary(
    val entryCount: Int,
    val avgScore: Double,
    val top1Score: Double,
    val avgWaterShare: Double,
    val avgGlazeShare: Double,
    val glazeFavorCount: Int,
    val waterFavorCount: Int,
    val schemeLabel: String
)

object RinseWeightStats {

    /**
     * 单方案聚合主入口。
     * 为什么聚合只读已排序条目：Stats 不再重排或打分，只盘点得分与两段占比分布，排序口径归 Host。
     */
    fun summarize(result: RinseRankResult): RinseWeightSummary {
        val entries = result.entries
        if (entries.isEmpty()) {
            return RinseWeightSummary(
                entryCount = 0,
                avgScore = 0.0,
                top1Score = 0.0,
                avgWaterShare = 0.5,
                avgGlazeShare = 0.5,
                glazeFavorCount = 0,
                waterFavorCount = 0,
                schemeLabel = schemeLabel(result.scheme)
            )
        }
        val avgScore = entries.sumOf { it.score } / entries.size
        val top1 = entries.first().score
        val avgWater = entries.sumOf { it.waterShare } / entries.size
        val avgGlaze = entries.sumOf { it.glazeShare } / entries.size
        val glazeFavor = entries.count { it.glazeShare > it.waterShare }
        val waterFavor = entries.count { it.waterShare > it.glazeShare }
        return RinseWeightSummary(
            entryCount = entries.size,
            avgScore = avgScore,
            top1Score = top1,
            avgWaterShare = avgWater,
            avgGlazeShare = avgGlaze,
            glazeFavorCount = glazeFavor,
            waterFavorCount = waterFavor,
            schemeLabel = schemeLabel(result.scheme)
        )
    }

    /** 方案中文注记，与 Host 判语口径一致，便于报告回查。 */
    private fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡方案"
        WeightScheme.GLAZE_SAVING -> "省釉优先方案"
    }

    /**
     * 两套方案榜首差：省釉方案榜首得分减均衡方案榜首得分。
     * 任一侧为空结果时差为 0，避免空态参与比较出误导性结论。
     */
    fun top1SchemeGap(balanced: RinseRankResult, saving: RinseRankResult): Double {
        if (balanced.entries.isEmpty() || saving.entries.isEmpty()) return 0.0
        return saving.entries.first().score - balanced.entries.first().score
    }

    /** 榜首标识；空结果返回空串占位，避免调用方拿到 null。 */
    fun top1Id(result: RinseRankResult): String =
        result.entries.firstOrNull()?.id ?: ""

    /**
     * 批次内得分离散度（极差）：最高得分减最低得分；空结果为 0。
     * 为什么用极差而非方差：只看榜首与榜尾拉开多少，单条记录即可算，不依赖样本量假设。
     */
    fun scoreSpread(result: RinseRankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        val high = result.entries.maxOf { it.score }
        val low = result.entries.minOf { it.score }
        return high - low
    }

    /**
     * 批次主导段：耗釉段占优返回 true，容水段占优返回 false；
     * 平局或空结果回退 false，避免空态误判为省釉倾向。
     */
    fun glazeDominated(result: RinseRankResult): Boolean {
        if (result.entries.isEmpty()) return false
        val glazeFavor = result.entries.count { it.glazeShare > it.waterShare }
        val waterFavor = result.entries.count { it.waterShare > it.glazeShare }
        return glazeFavor > waterFavor
    }

    /** TopK 覆盖率：返回条目的分占比均值，反映前列条目两段贡献是否均衡。 */
    fun topKBalance(result: RinseRankResult): Double {
        if (result.entries.isEmpty()) return NEUTRAL_FALLBACK
        val shares = result.entries.flatMap { listOf(it.waterShare, it.glazeShare) }
        return shares.average()
    }

    /** 当前方案权重系数留痕；报告回查时对照排序由哪套权重驱动。 */
    fun coefficientSnapshot(scheme: WeightScheme): Map<String, Double> {
        val (water, glaze) = WeightCoefficients.of(scheme)
        return mapOf("waterWeight" to water, "glazeWeight" to glaze)
    }

    /** 条目得分中位数；空结果回退 0，偶数条取中间两值均值。 */
    fun medianScore(result: RinseRankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        val sorted = result.entries.map { it.score }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 结果所用方案的中文短名；报告表头直接取用，避免重复翻译枚举。 */
    fun schemeName(result: RinseRankResult): String = schemeLabel(result.scheme)
}
