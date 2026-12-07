package io.legado.app.core.host.moldpress

/**
 * 批次原始输入：只数与品相得分，尚未折算权重。
 * 单独成类是为了让“原始数据”和“折算结果”不混在一层，换方案时从这里重算。
 */
data class MoldpressInput(
    val itemId: String,
    val pieceCount: Int,
    val qualityScore: Double
)

/**
 * 批次排序汇总：复合分降序、TopK 截取与批次级贡献分解。
 *
 * 口径：
 * - 只对 isValid 条目排序；坏条目留在 count 内但不进 ranked/topK。
 * - TopK 的 K 非法（≤0）返回空列表；K 超过条目数时返回全部有效条目。
 * - 空批次返回全零对象，列表字段为空列表而非 null。
 */
data class MoldpressStats(
    val schemeLabel: String,
    val count: Int,
    val validCount: Int,
    val ranked: List<MoldpressModel>,
    val topK: List<MoldpressModel>,
    val bestComposite: Double,
    val avgComposite: Double,
    val avgPieceRatio: Double,
    val avgQualityRatio: Double,
    val totalPieceCount: Int,
    val totalPieceContrib: Double,
    val totalQualityContrib: Double
) {

    /** 批次级只数段占比：总贡献为 0 时记 0。 */
    val batchPieceShare: Double
        get() {
            val total = totalPieceContrib + totalQualityContrib
            return if (total > 0.0) totalPieceContrib / total else 0.0
        }

    /** 批次级品相段占比：与 [batchPieceShare] 互补。 */
    val batchQualityShare: Double
        get() {
            val total = totalPieceContrib + totalQualityContrib
            return if (total > 0.0) totalQualityContrib / total else 0.0
        }

    companion object {
        /** 空批次兜底。 */
        fun empty(schemeLabel: String): MoldpressStats = MoldpressStats(
            schemeLabel = schemeLabel,
            count = 0,
            validCount = 0,
            ranked = emptyList(),
            topK = emptyList(),
            bestComposite = 0.0,
            avgComposite = 0.0,
            avgPieceRatio = 0.0,
            avgQualityRatio = 0.0,
            totalPieceCount = 0,
            totalPieceContrib = 0.0,
            totalQualityContrib = 0.0
        )
    }
}

/**
 * 排序汇总器：纯函数，不持有可变状态。
 */
class MoldpressStatsAggregator {

    /**
     * 主入口：对已折算模型排序并截取 TopK。
     *
     * @param models 折算后的条目
     * @param topK 截取条数；≤0 视为不取榜
     */
    fun summarize(models: List<MoldpressModel>, topK: Int): MoldpressStats {
        if (models.isEmpty()) return MoldpressStats.empty("")
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) {
            return MoldpressStats(
                schemeLabel = models.firstOrNull()?.schemeLabel ?: "",
                count = models.size,
                validCount = 0,
                ranked = emptyList(),
                topK = emptyList(),
                bestComposite = 0.0,
                avgComposite = 0.0,
                avgPieceRatio = 0.0,
                avgQualityRatio = 0.0,
                totalPieceCount = 0,
                totalPieceContrib = 0.0,
                totalQualityContrib = 0.0
            )
        }

        val ranked = valid.sortedByDescending { it.composite }
        val k = topK.coerceAtLeast(0)
        val top = ranked.take(k)
        val best = ranked.first().composite
        val avgComposite = valid.sumOf { it.composite } / valid.size
        val avgPieceRatio = valid.sumOf { it.pieceRatio } / valid.size
        val avgQualityRatio = valid.sumOf { it.qualityRatio } / valid.size
        val totalPieces = valid.sumOf { it.pieceCount }
        val totalPieceContrib = valid.sumOf { it.pieceContrib }
        val totalQualityContrib = valid.sumOf { it.qualityContrib }

        return MoldpressStats(
            schemeLabel = ranked.first().schemeLabel,
            count = models.size,
            validCount = valid.size,
            ranked = ranked,
            topK = top,
            bestComposite = best,
            avgComposite = avgComposite,
            avgPieceRatio = avgPieceRatio,
            avgQualityRatio = avgQualityRatio,
            totalPieceCount = totalPieces,
            totalPieceContrib = totalPieceContrib,
            totalQualityContrib = totalQualityContrib
        )
    }

    /** 原始输入批量折算：Host 逐条算，再交汇总器排序；方案切换时从本方法重算。 */
    fun evaluateAll(
        host: MoldpressHost,
        inputs: List<MoldpressInput>,
        scheme: WeightScheme
    ): List<MoldpressModel> = inputs.map {
        host.evaluate(it.itemId, it.pieceCount, it.qualityScore, scheme)
    }

    /** 一步到位：原始输入 → 排序汇总。 */
    fun rank(
        host: MoldpressHost,
        inputs: List<MoldpressInput>,
        scheme: WeightScheme,
        topK: Int
    ): MoldpressStats = summarize(evaluateAll(host, inputs, scheme), topK)

    /** 榜单第 K 名：K 从 1 开始；越界返回 null 由调用方判空（本层不造兜底模型）。 */
    fun pickAt(stats: MoldpressStats, rank: Int): MoldpressModel? =
        stats.ranked.getOrNull(rank - 1)

    /** 批次内复合分跨度：衡量条目间差距；全坏批次返回 0。 */
    fun compositeSpread(stats: MoldpressStats): Double {
        if (stats.ranked.isEmpty()) return 0.0
        return stats.ranked.first().composite - stats.ranked.last().composite
    }

    /** 榜单条目 id 列表：按名次排列，供界面只展示名次与名称。 */
    fun topIds(stats: MoldpressStats): List<String> =
        stats.topK.map { it.itemId }

    /** 平均只数：只计有效条目；无有效条目返回 0。 */
    fun averagePieceCount(stats: MoldpressStats): Double =
        if (stats.validCount == 0) 0.0 else stats.totalPieceCount.toDouble() / stats.validCount

    /** 按复合分阈值过滤：保留不低于 threshold 的有效条目；阈值裁到 0..1。 */
    fun filterByCompositeThreshold(stats: MoldpressStats, threshold: Double): List<MoldpressModel> {
        val clipped = threshold.coerceIn(0.0, 1.0)
        return stats.ranked.filter { it.composite >= clipped }
    }

    /**
     * 两套方案榜首对照：同一批原始输入分别排序，返回各自榜首 id。
     * 适用条件：需要判断品相优先方案是否会改写榜首；输入为空时两端返回空串。
     */
    fun schemeComparison(
        host: MoldpressHost,
        inputs: List<MoldpressInput>
    ): Pair<String, String> {
        val balanced = rank(host, inputs, WeightScheme.BALANCED, 1)
        val qualityFirst = rank(host, inputs, WeightScheme.QUALITY_FIRST, 1)
        return balanced.topK.firstOrNull()?.itemId.orEmpty() to
            qualityFirst.topK.firstOrNull()?.itemId.orEmpty()
    }
}
