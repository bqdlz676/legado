package io.legado.app.core.host.whitenessweight

// 宿主件：只维护排序状态与事件投递；非法批次走 Failed 与错误码，不抛异常。
// 归一化在批次内部做，跨批次不比较绝对分，避免不同窑期口径混用。

/** 双权重排序宿主：出灰率越高越好，耗煤越低越好，两套方案可切。 */
class WhitenessWeightHost {

    private var state: WhitenessWeightState = WhitenessWeightState.Idle

    private var rankedCount: Int = 0
    private var failedCount: Int = 0
    private var schemeBalancedCount: Int = 0
    private var schemeYieldFirstCount: Int = 0
    private var emptyRecordCount: Int = 0
    private var invalidRecordCount: Int = 0
    private var invalidKCount: Int = 0
    private var topKEmittedCount: Int = 0

    /** 当前状态只读暴露。 */
    fun state(): WhitenessWeightState = state

    /** 事件入口：分发到排序或复位。 */
    fun dispatch(event: WhitenessWeightEvent): WhitenessWeightState = when (event) {
        is WhitenessWeightEvent.Rank -> rank(event.records, event.k, event.scheme)
        WhitenessWeightEvent.Reset -> reset()
    }

    /** 排序入口：先查空批次、再查 K、再逐条查记录度量，最后打分切片。 */
    private fun rank(
        records: List<WhitenessWeightRecord>,
        k: Int,
        scheme: WeightScheme
    ): WhitenessWeightState {
        if (records.isEmpty()) {
            state = WhitenessWeightState.Failed(WhitenessWeightCode.EmptyRecords)
            failedCount += 1
            emptyRecordCount += 1
            return state
        }
        if (k < WhitenessWeightConst.MIN_K) {
            state = WhitenessWeightState.Failed(WhitenessWeightCode.InvalidK)
            failedCount += 1
            invalidKCount += 1
            return state
        }
        if (hasInvalidRecord(records)) {
            state = WhitenessWeightState.Failed(WhitenessWeightCode.InvalidRecord)
            failedCount += 1
            invalidRecordCount += 1
            return state
        }

        val entries = scoreAll(records, scheme)
        val summary = summarize(records)
        // K 超过批次大小时截到批次大小，不补空名次；保证 TopK 长度确定。
        val limit = minOf(k, records.size)
        val top = entries.take(limit)
        state = WhitenessWeightState.Ranked(scheme, limit, summary, top)
        rankedCount += 1
        topKEmittedCount += limit
        if (scheme == WeightScheme.BALANCED) schemeBalancedCount += 1
        else schemeYieldFirstCount += 1
        return state
    }

    /** 逐条查度量：非有限值与负值都视为缺失，归一化无法在缺失值上成立。 */
    private fun hasInvalidRecord(records: List<WhitenessWeightRecord>): Boolean {
        for (record in records) {
            if (!record.yieldRate.isFinite() || !record.coalTons.isFinite()) return true
            if (record.yieldRate < 0.0 || record.coalTons < 0.0) return true
        }
        return false
    }

    /**
     * 批次内归一化打分：
     * 出灰率正向：ny = (y - minY) / (maxY - minY)，越大越好；
     * 耗煤反向：nc = (maxC - c) / (maxC - minC)，越低越好。
     * 若某一段全员同值（极差为零），该段归一为 1.0 平权，避免除零，
     * 同时不让同值段把总分压成零。
     */
    private fun scoreAll(
        records: List<WhitenessWeightRecord>,
        scheme: WeightScheme
    ): List<WhitenessWeightEntry> {
        val minY = records.minOf { it.yieldRate }
        val maxY = records.maxOf { it.yieldRate }
        val minC = records.minOf { it.coalTons }
        val maxC = records.maxOf { it.coalTons }
        val spanY = maxY - minY
        val spanC = maxC - minC

        val scored = records.map { record ->
            val normalizedYield = if (spanY <= WhitenessWeightConst.SCORE_EPSILON) {
                1.0
            } else {
                (record.yieldRate - minY) / spanY
            }
            val normalizedCoal = if (spanC <= WhitenessWeightConst.SCORE_EPSILON) {
                1.0
            } else {
                (maxC - record.coalTons) / spanC
            }
            val rawScore = scheme.yieldWeight * normalizedYield +
                scheme.coalWeight * normalizedCoal
            // 贡献分解：出灰段占比与耗煤段占比按各自加权贡献拆分；
            // 原始分接近零时两段平权各半，避免 0/0 与占比漂移。
            val yieldShare = if (rawScore > WhitenessWeightConst.SCORE_EPSILON) {
                scheme.yieldWeight * normalizedYield / rawScore
            } else {
                0.5
            }
            val coalShare = 1.0 - yieldShare
            WhitenessWeightEntry(
                rank = 0,
                id = record.id,
                yieldRate = record.yieldRate,
                coalTons = record.coalTons,
                normalizedYield = normalizedYield,
                normalizedCoal = normalizedCoal,
                score = rawScore,
                score100 = rawScore * WhitenessWeightConst.PERCENTILE_SCALE,
                scoreBand = classifyBand(rawScore),
                yieldShare = yieldShare,
                coalShare = coalShare
            )
        }

        // 排序：总分降序；同分按 id 升序兜底，保证同输入两次排序结果完全一致（幂等）。
        val sorted = scored.sortedWith(
            compareByDescending<WhitenessWeightEntry> { it.score }
                .thenBy { it.id }
        )
        return sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    /**
     * 批次汇总：样本规模、两段平均与最优值。平均用于对照条目高低，
     * 最优值作为归一化参照；耗煤最优取最小值（越低越好）。
     */
    private fun summarize(records: List<WhitenessWeightRecord>): WhitenessWeightSummary {
        val size = records.size
        var yieldSum = 0.0
        var coalSum = 0.0
        var bestYield = records.first().yieldRate
        var bestCoal = records.first().coalTons
        for (record in records) {
            yieldSum += record.yieldRate
            coalSum += record.coalTons
            if (record.yieldRate > bestYield) bestYield = record.yieldRate
            if (record.coalTons < bestCoal) bestCoal = record.coalTons
        }
        val averageYield = yieldSum / size
        val averageCoal = coalSum / size
        // 产耗比：平均出灰对平均耗煤的比值，分母加阈值兜底，避免零煤除零。
        val yieldCoalRatio = averageYield / (averageCoal + WhitenessWeightConst.SCORE_EPSILON)
        return WhitenessWeightSummary(
            batchSize = size,
            averageYield = averageYield,
            averageCoal = averageCoal,
            bestYield = bestYield,
            bestCoal = bestCoal,
            yieldCoalRatio = yieldCoalRatio
        )
    }

    /** 分数分档：上三段为优，中三段为中，其余为差；边界值归入下一档，避免压线跳档。 */
    private fun classifyBand(score: Double): ScoreBand = when {
        score >= WhitenessWeightConst.BAND_GOOD -> ScoreBand.GOOD
        score >= WhitenessWeightConst.BAND_MID -> ScoreBand.MID
        else -> ScoreBand.POOR
    }

    /** 复位：状态回 Idle，计数清零；重复复位保持空态。 */
    private fun reset(): WhitenessWeightState {
        state = WhitenessWeightState.Idle
        rankedCount = 0
        failedCount = 0
        schemeBalancedCount = 0
        schemeYieldFirstCount = 0
        emptyRecordCount = 0
        invalidRecordCount = 0
        invalidKCount = 0
        topKEmittedCount = 0
        return state
    }

    /** 产出当前统计快照。 */
    fun snapshot(): WhitenessWeightStats = WhitenessWeightStats(
        rankedCount = rankedCount,
        failedCount = failedCount,
        schemeBalancedCount = schemeBalancedCount,
        schemeYieldFirstCount = schemeYieldFirstCount,
        emptyRecordCount = emptyRecordCount,
        invalidRecordCount = invalidRecordCount,
        invalidKCount = invalidKCount,
        topKEmittedCount = topKEmittedCount
    )
}
