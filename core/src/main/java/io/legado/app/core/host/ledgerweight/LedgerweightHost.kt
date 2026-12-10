package io.legado.app.core.host.ledgerweight

import kotlin.math.ceil

/**
 * 双权重排序 Host：周转贡献与损耗惩罚分项打分，按方案加权后排序并分层，纯函数。
 * 为什么先做批次内 min-max 归一化：周转次数与损耗率量纲不同，不归一化
 * 加权后数字大的一项会压过另一项；归一到 [0,1] 后权重才可比。
 * 适用条件：损耗率落在 [0,1]；非法批次返回错误码结果，绝不抛异常。
 */
class LedgerweightHost {

    /** 主入口：一批仓号按指定方案排序，返回全量条目与 TopK 切片。 */
    fun rank(
        records: List<WeightRecord>,
        scheme: WeightScheme = WeightScheme.TURNOVER_FIRST,
        topK: Int = 3
    ): WeightResult {
        // 空批次直接成码：没有样本就谈不上归一化与排序，避免除零。
        if (records.isEmpty()) {
            return WeightResult(scheme, emptyList(), emptyList(), 0, WeightErrorCode.EMPTY)
        }
        for (r in records) {
            if (!isFinite(r.turnover) || !isFinite(r.lossRate)) {
                return WeightResult(scheme, emptyList(), emptyList(), records.size, WeightErrorCode.NOT_FINITE)
            }
            if (r.lossRate < 0.0 || r.lossRate > 1.0) {
                return WeightResult(scheme, emptyList(), emptyList(), records.size, WeightErrorCode.BAD_LOSS)
            }
        }
        val profile = WeightCatalog.profileOf(scheme)
        val tMin = records.minOf { it.turnover }
        val tMax = records.maxOf { it.turnover }
        val lMin = records.minOf { it.lossRate }
        val lMax = records.maxOf { it.lossRate }
        val raw = records.map { r ->
            val nTurn = normalize(r.turnover, tMin, tMax)
            val nLoss = normalize(r.lossRate, lMin, lMax)
            val contrib = profile.turnWeight * nTurn
            val penalty = profile.lossWeight * nLoss
            WeightEntry(
                granaryId = r.granaryId,
                rank = 0,
                rawScore = contrib - penalty,
                turnoverContrib = contrib,
                lossPenalty = penalty,
                normalizedTurnover = nTurn,
                normalizedLoss = nLoss,
                contribShare = shareOf(contrib, penalty),
                tier = WeightTier.B
            )
        }
        // 排序口径：得分降序；并列时仓号升序，保证同输入多次排序结果一致。
        val sorted = raw.sortedWith(
            compareByDescending<WeightEntry> { it.rawScore }.thenBy { it.granaryId }
        )
        val ranked = sorted.mapIndexed { index, e ->
            e.copy(rank = index + 1, tier = tierOf(index + 1, sorted.size))
        }
        val k = if (topK < WeightCatalog.MIN_TOP_K) 0 else topK
        val top = ranked.take(k)
        return WeightResult(scheme, ranked, top, ranked.size, WeightErrorCode.OK)
    }

    /** 取方案权重画像：展示层与对账口径统一从目录取。 */
    fun profileOf(scheme: WeightScheme): WeightProfile {
        return WeightCatalog.profileOf(scheme)
    }

    /**
     * 单条诊断：仓号、周转、损耗逐项检查，原因全部收集后返回。
     * 为什么排序前先诊断：非法记录在批次里会污染归一化极值，
     * 先定位是哪一条、哪一项坏，修数才有着落。
     */
    fun diagnose(record: WeightRecord): WeightDiagnosis {
        val reasons = mutableListOf<String>()
        if (record.granaryId.isBlank()) reasons += "仓号空白"
        if (!isFinite(record.turnover)) reasons += "周转次数为 NaN 或无穷"
        else if (record.turnover < 0.0) reasons += "周转次数为负"
        if (!isFinite(record.lossRate)) reasons += "损耗率为 NaN 或无穷"
        else if (record.lossRate < 0.0 || record.lossRate > 1.0) reasons += "损耗率不在 [0,1]"
        return WeightDiagnosis(record.granaryId, reasons.isEmpty(), reasons)
    }

    /** 批量诊断：逐条检查并保持输入顺序，合法与否互不影响。 */
    fun diagnoseBatch(records: List<WeightRecord>): List<WeightDiagnosis> {
        return records.map { diagnose(it) }
    }

    /** 合法记录数：诊断后统计通过条目，供排序前评估批次可用规模。 */
    fun validCount(records: List<WeightRecord>): Int {
        return diagnoseBatch(records).count { it.valid }
    }

    /** 批次规模：待排序记录条数，空批次返回零。 */
    fun batchSize(records: List<WeightRecord>): Int {
        return records.size
    }

    /** 找周转贡献最高的条目：用于识别靠频次拉动排名的仓号。 */
    fun topContributor(entries: List<WeightEntry>): WeightEntry? {
        if (entries.isEmpty()) return null
        return entries.maxByOrNull { it.turnoverContrib }
    }

    /** 得分中位数：样本偶数时取中间两项均值，反映批次居中水平。 */
    fun medianScore(entries: List<WeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val scores = entries.map { it.rawScore }.sorted()
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 得分极差：最高减最低，衡量批次内分化程度；空批次记零。 */
    fun scoreSpread(entries: List<WeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val scores = entries.map { it.rawScore }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /**
     * min-max 归一化：区间为零时返回 0，不把差异当成 0/0。
     * 为什么零区间取 0：所有样本在该项上相同，本项不产生区分度，贡献记零即可。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 0.0
        return (value - min) / (max - min)
    }

    /**
     * 贡献占比：周转贡献占两项正数之和的比例；两项都为零时记 0.5 中性。
     * 为什么用正数之和：惩罚与贡献方向相反，直接相减会让占比越界。
     */
    private fun shareOf(contrib: Double, penalty: Double): Double {
        val denom = contrib + penalty
        if (denom <= 0.0) return 0.5
        return contrib / denom
    }

    /**
     * 名次分层：前三分之一 A，后三分之一 C，其余 B；样本少时 A/C 至少各一名。
     * 为什么按名次三分而不是按分数阈值：分数分布可能偏斜，名次分段更稳。
     */
    private fun tierOf(rank: Int, total: Int): WeightTier {
        val third = ceil(total / 3.0).toInt()
        if (rank <= third) return WeightTier.A
        if (rank > total - third) return WeightTier.C
        return WeightTier.B
    }

    /** 有限性判断：NaN 与正负无穷都拦在打分之前。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }
}
