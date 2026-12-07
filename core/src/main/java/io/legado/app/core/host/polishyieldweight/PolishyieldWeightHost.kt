package io.legado.app.core.host.polishyieldweight

/**
 * 双权重排序宿主：校验批次 → 按方案折算两段得分 → 总分降序、id 升序破并列 → 截 TopK。
 * 为什么并列按 id 升序：分数相同时次序必须确定，重复排序结果一致（幂等），不能依赖插入顺序或哈希。
 */
class PolishyieldWeightHost {

    private var rankCalls: Int = 0
    private var failedCalls: Int = 0
    private var totalBatches: Int = 0
    private var bestScore: Double = 0.0
    private var worstScore: Double = 0.0
    private var lastAvgScore: Double = 0.0
    private var lastBestId: String = ""
    private var lastWorstId: String = ""
    private var lastScheme: String = ""
    private var lastOutcome: PolishyieldWeightOutcome = emptyOutcome()

    /** 入口：对一批次按指定方案排序；空列表走 Empty，非法入参走 Failed，均不抛异常。 */
    fun rank(
        batches: List<PolishyieldBatch>,
        scheme: PolishyieldScheme,
        topK: Int
    ): PolishyieldWeightState {
        if (batches.isEmpty()) {
            return PolishyieldWeightState.Empty
        }
        if (topK < 0) {
            rankCalls += 1
            failedCalls += 1
            return PolishyieldWeightState.Failed(
                PolishyieldWeightErr.ERR_TOPK.code,
                PolishyieldWeightErr.ERR_TOPK.label
            )
        }
        for (batch in batches) {
            val err = validateBatch(batch)
            if (err != PolishyieldWeightErr.OK) {
                rankCalls += 1
                failedCalls += 1
                return PolishyieldWeightState.Failed(err.code, err.label)
            }
        }

        val scored = batches.map { batch -> scoreOne(batch, scheme) }
        val ranked = scored.sortedWith(
            compareByDescending<PolishyieldScore> { it.score }
                .thenBy { normalizeId(it.id) }
        ).mapIndexed { index, score -> score.copy(rank = index + 1) }

        val k = if (topK > ranked.size) ranked.size else topK
        val top = ranked.take(k)
        val avgScore = averageOf(ranked) { it.score }
        val avgYield = averageOf(ranked) { it.yieldRate }
        val avgBroken = averageOf(ranked) { it.brokenRate }
        val outcome = PolishyieldWeightOutcome(
            errCode = PolishyieldWeightErr.OK.code,
            errLabel = PolishyieldWeightErr.OK.label,
            schemeLabel = scheme.label,
            bestId = ranked.first().id,
            worstId = ranked.last().id,
            avgScore = avgScore,
            avgYield = avgYield,
            avgBroken = avgBroken,
            topK = top,
            ranked = ranked
        )
        rankCalls += 1
        totalBatches += batches.size
        bestScore = ranked.first().score
        worstScore = ranked.last().score
        lastAvgScore = avgScore
        lastBestId = ranked.first().id
        lastWorstId = ranked.last().id
        lastScheme = scheme.label
        lastOutcome = outcome
        return if (k < ranked.size) {
            PolishyieldWeightState.Degraded(outcome)
        } else {
            PolishyieldWeightState.Ready(outcome)
        }
    }

    /** 单批校验：先 NaN 后区间；出米率与碎米率分别给码，便于定位异常批次。 */
    private fun validateBatch(batch: PolishyieldBatch): PolishyieldWeightErr {
        if (batch.yieldRate.isNaN() || batch.brokenRate.isNaN()) {
            return PolishyieldWeightErr.ERR_NAN
        }
        if (batch.yieldRate < RATE_MIN || batch.yieldRate > RATE_MAX) {
            return PolishyieldWeightErr.ERR_YIELD
        }
        if (batch.brokenRate < RATE_MIN || batch.brokenRate > RATE_MAX) {
            return PolishyieldWeightErr.ERR_BROKEN
        }
        return PolishyieldWeightErr.OK
    }

    /**
     * 折算单条：出米段得分 = 出米权重 × 出米率；碎米段扣分 = 碎米权重 × 碎米率；
     * 总分 = 出米段 − 碎米段。两段占比以两段绝对值之和为分母，分母为零时占比退零，防除零。
     */
    private fun scoreOne(batch: PolishyieldBatch, scheme: PolishyieldScheme): PolishyieldScore {
        val yieldPart = scheme.yieldWeight * batch.yieldRate
        val brokenPart = scheme.brokenWeight * batch.brokenRate
        val score = yieldPart - brokenPart
        val denom = yieldPart + brokenPart
        val yieldShare = if (denom > 0.0) yieldPart / denom else 0.0
        val brokenShare = if (denom > 0.0) brokenPart / denom else 0.0
        return PolishyieldScore(
            id = batch.id,
            yieldRate = batch.yieldRate,
            brokenRate = batch.brokenRate,
            yieldPart = yieldPart,
            brokenPart = brokenPart,
            score = score,
            yieldShare = yieldShare,
            brokenShare = brokenShare,
            rank = 0,
            bandLabel = bandOf(score).label
        )
    }

    /** 分数档位：按总分阈值落四档；阈值只做展示分层，不影响名次先后。 */
    private fun bandOf(score: Double): PolishyieldBand {
        return when {
            score >= BAND_EXCELLENT_MIN -> PolishyieldBand.EXCELLENT
            score >= BAND_GOOD_MIN -> PolishyieldBand.GOOD
            score >= BAND_FAIR_MIN -> PolishyieldBand.FAIR
            else -> PolishyieldBand.POOR
        }
    }

    /** id 归一化：去空白、转小写后再破并列，避免大小写与首尾空格造成不确定次序。 */
    private fun normalizeId(id: String): String = id.trim().lowercase()

    /** 均值辅助：空表退零值防除零；取数列由调用方指定，复用于分数/出米率/碎米率。 */
    private fun averageOf(
        list: List<PolishyieldScore>,
        selector: (PolishyieldScore) -> Double
    ): Double {
        if (list.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (item in list) {
            sum += selector(item)
        }
        return sum / list.size
    }

    /** 最近一次排序结果；未排序时返回确定空结果，对外不出现 null。 */
    fun latest(): PolishyieldWeightOutcome = lastOutcome

    /** 累计排序调用次数。 */
    fun callCount(): Int = rankCalls

    /** 生成统计快照；分数极值取最近一次全量排序的首尾名次。 */
    fun stats(): PolishyieldWeightStats = PolishyieldWeightStats(
        samples = rankCalls,
        failedSamples = failedCalls,
        totalBatches = totalBatches,
        bestScore = bestScore,
        worstScore = worstScore,
        avgScore = lastAvgScore,
        bestId = lastBestId,
        worstId = lastWorstId,
        schemeLabel = lastScheme
    )

    /** 复位：计数与极值清零，最近结果退回确定空结果；重复调用结果一致。 */
    fun reset() {
        rankCalls = 0
        failedCalls = 0
        totalBatches = 0
        bestScore = 0.0
        worstScore = 0.0
        lastAvgScore = 0.0
        lastBestId = ""
        lastWorstId = ""
        lastScheme = ""
        lastOutcome = emptyOutcome()
    }

    private fun emptyOutcome(): PolishyieldWeightOutcome = PolishyieldWeightOutcome(
        errCode = PolishyieldWeightErr.OK.code,
        errLabel = PolishyieldWeightErr.OK.label,
        schemeLabel = "",
        bestId = "",
        worstId = "",
        avgScore = 0.0,
        avgYield = 0.0,
        avgBroken = 0.0,
        topK = emptyList(),
        ranked = emptyList()
    )
}
