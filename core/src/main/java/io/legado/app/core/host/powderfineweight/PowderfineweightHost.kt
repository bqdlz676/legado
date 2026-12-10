package io.legado.app.core.host.powderfineweight

import kotlin.math.min

/**
 * 双权重排序入口。
 * 职责：把批次的细度合格率与工时换算到同一量纲，按所选方案加权求和，
 * 输出名次表、TopK 切片、逐条贡献分解，并提供档位分层、阈值筛选与同分组等派生注记。
 * 约定：空列表、全等工时、NaN 入参都有确定出口，不抛异常。
 */
class PowderfineweightHost {

    /**
     * 主排序入口。
     * @param batches 待排序批次；@param scheme 权重方案；@param topK 截取前 K 名，K≤0 时切片为空。
     */
    fun rank(batches: List<WeightBatch>, scheme: WeightScheme, topK: Int): RankResult {
        if (batches.isEmpty()) {
            return RankResult(scheme = scheme, topK = emptyList(), allRanked = emptyList())
        }
        val safeBatches = batches.map { batch ->
            val validMinutes = batch.workMinutes.isFinite() && batch.workMinutes >= 0.0
            val safe = normalize(batch)
            safe to validMinutes
        }
        val minutes = safeBatches.map { it.first.workMinutes }
        val minMinutes = minutes.minOrNull() ?: 0.0
        val maxMinutes = minutes.maxOrNull() ?: 0.0

        val scored = safeBatches.map { (batch, validMinutes) ->
            val timeScore = if (validMinutes) timeScoreOf(batch.workMinutes, minMinutes, maxMinutes) else 0.0
            val qualContrib = scheme.qualWeight * batch.qualifiedRate
            val timeContrib = scheme.timeWeight * timeScore
            val score = qualContrib + timeContrib
            val shares = shareOf(qualContrib, timeContrib, score)
            ScoredBatch(
                batchId = batch.batchId,
                score = score,
                qualContrib = qualContrib,
                timeContrib = timeContrib,
                qualShare = shares.first,
                timeShare = shares.second,
                rank = 0
            )
        }

        // 名次排序：综合分降序；同分按批次号升序，保证结果可复现、不随输入顺序漂移。
        val sorted = scored.sortedWith(
            compareByDescending<ScoredBatch> { it.score }.thenBy { it.batchId }
        ).mapIndexed { index, batch -> batch.copy(rank = index + 1) }

        val k = if (topK > 0) min(topK, sorted.size) else 0
        return RankResult(
            scheme = scheme,
            topK = sorted.take(k),
            allRanked = sorted
        )
    }

    /**
     * 工时得分归一化：本批工时越短得分越高。
     * 口径：(max - minutes)/(max - min)；max==min 时全体记 1.0，避免除零，
     * 此时工时不区分批次，排序完全由细度决定。
     */
    private fun timeScoreOf(minutes: Double, minMinutes: Double, maxMinutes: Double): Double {
        if (maxMinutes == minMinutes) return 1.0
        return (maxMinutes - minutes) / (maxMinutes - minMinutes)
    }

    /** 贡献占比：总分非零时按两段贡献拆分；总分兜底为 0 时两段各记 0，不做 0/0。 */
    private fun shareOf(qualContrib: Double, timeContrib: Double, score: Double): Pair<Double, Double> {
        if (score <= 0.0) return Pair(0.0, 0.0)
        return Pair(qualContrib / score, timeContrib / score)
    }

    /** 入参清洗：合格率钳到 [0,1]，NaN 记 0；工时为负或 NaN 记 0，保证后续算式稳定。 */
    private fun normalize(batch: WeightBatch): WeightBatch {
        val rate = if (batch.qualifiedRate.isNaN()) 0.0 else batch.qualifiedRate.coerceIn(0.0, 1.0)
        val minutes = when {
            !batch.workMinutes.isFinite() -> 0.0
            batch.workMinutes < 0.0 -> 0.0
            else -> batch.workMinutes
        }
        return batch.copy(qualifiedRate = rate, workMinutes = minutes)
    }

    /** 供汇总层复用：取某批次在结果表中的记录，找不到回 null 由调用方判空。 */
    fun findByBatchId(result: RankResult, batchId: String): ScoredBatch? {
        return result.allRanked.firstOrNull { it.batchId == batchId }
    }

    /**
     * 综合分档位分层：分界值见 WeightTierBounds。
     * 档位只做展示分层，不回写打分；score 为负（兜底态）归入 D 档。
     */
    fun tierOf(score: Double): RankTier {
        return when {
            score >= WeightTierBounds.TIER_A_MIN -> RankTier.A
            score >= WeightTierBounds.TIER_B_MIN -> RankTier.B
            score >= WeightTierBounds.TIER_C_MIN -> RankTier.C
            else -> RankTier.D
        }
    }

    /** 阈值筛选：返回综合分不低于 threshold 的批次，按原名次顺序排列；空表回空。 */
    fun filterByThreshold(result: RankResult, threshold: Double): List<ScoredBatch> {
        return result.allRanked.filter { it.score >= threshold }
    }

    /**
     * 同分组：把综合分相等的批次归到一组，键为分值（保留两位小数口径由调用方展示）。
     * 用于复核破平规则是否把应当并列的批次分开；空表回空映射。
     */
    fun tieGroups(result: RankResult): Map<Double, List<String>> {
        val groups = mutableMapOf<Double, MutableList<String>>()
        result.allRanked.forEach { row ->
            groups.getOrPut(row.score) { mutableListOf() }.add(row.batchId)
        }
        return groups
    }

    /** 方案权重回写：返回（细度权重, 工时权重），供注记表标明本次排序口径。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> {
        return Pair(scheme.qualWeight, scheme.timeWeight)
    }

    /** 名次榜首批次；空结果回 null，由调用方判空。 */
    fun bestBatch(result: RankResult): ScoredBatch? {
        return result.allRanked.firstOrNull()
    }

    /** 批次平均合格率：入参先做清洗再求均值，空列表记 0，避免 NaN 污染台账。 */
    fun averageQualifiedRate(batches: List<WeightBatch>): Double {
        if (batches.isEmpty()) return 0.0
        val safe = batches.map { normalize(it) }
        return safe.sumOf { it.qualifiedRate } / safe.size
    }

    /** 批次平均工时（分钟）：负值与 NaN 按 0 清洗后求均值，空列表记 0。 */
    fun averageWorkMinutes(batches: List<WeightBatch>): Double {
        if (batches.isEmpty()) return 0.0
        val safe = batches.map { normalize(it) }
        return safe.sumOf { it.workMinutes } / safe.size
    }

    /** 批次最低合格率：清洗后取最小，空列表记 0，用于定位复碾首选批次。 */
    fun minQualifiedRate(batches: List<WeightBatch>): Double {
        if (batches.isEmpty()) return 0.0
        return batches.map { normalize(it) }.minOfOrNull { it.qualifiedRate } ?: 0.0
    }

    /** 批次最长工时：清洗后取最大，空列表记 0，用于定位拖产能的批次。 */
    fun maxWorkMinutes(batches: List<WeightBatch>): Double {
        if (batches.isEmpty()) return 0.0
        return batches.map { normalize(it) }.maxOfOrNull { it.workMinutes } ?: 0.0
    }

    /** 方案中文称谓：随注记回写固定口径，避免台账自造权重别名。 */
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡方案（细度/工时各半）"
        WeightScheme.FINE_PRIORITY -> "细度优先方案（细度七成）"
    }

    /**
     * 单条贡献分解注记：把两段贡献与占比拼成一句可读文本。
     * 用于台账列展示，不参与打分；总分兜底为 0 时标注两段均未贡献。
     */
    fun breakdownText(row: ScoredBatch): String {
        if (row.score <= 0.0) return "${row.batchId}：综合分兜底为 0，两段均未贡献"
        val qualPct = (row.qualShare * 100).toInt()
        val timePct = (row.timeShare * 100).toInt()
        return "${row.batchId}：细度 ${qualPct}% / 工时 ${timePct}%"
    }
}
