package io.legado.app.core.host.syrupboilweight

/**
 * 双权重排序主持：归一化出糖与耗柴，按选定方案打分并输出 TopK。
 *
 * 打分口径：出糖越高越好，耗柴越低越好；两段先各自归一到 0–1，
 * 耗柴段取反（省柴得分 = 1 − 归一耗柴），再加权求和。
 * 为什么先归一再加权：出糖率与耗柴斤量量纲不同，直接相加会被大数值那段压过，
 * 归一后两段才在同一尺度上按权重取舍。
 * 适用条件：入参列表可为空；非法批次剔除进 droppedIds，不抛异常、不除零。
 */
object SyrupboilWeightHost {

    /** 得分低于此阈值视为零分：贡献分解无意义，置零并标记未分解。 */
    private const val SCORE_EPSILON = 1e-12

    /**
     * 排序入口。
     * 流程：剔除非法批次 → 求队列最大值做归一基准 → 逐批打分与分解 →
     * 按得分降序、批次号升序排稳 → 截取 TopK。
     */
    fun rank(
        batches: List<SyrupboilWeightBatch>,
        scheme: SyrupboilScheme,
        topK: Int
    ): SyrupboilWeightResult {
        if (batches.isEmpty()) return SyrupboilWeightResult.empty(scheme)

        val valid = ArrayList<SyrupboilWeightBatch>()
        val dropped = ArrayList<String>()
        for (batch in batches) {
            if (isValidBatch(batch)) {
                valid.add(batch)
            } else {
                dropped.add(batch.batchId)
            }
        }
        if (valid.isEmpty()) {
            return SyrupboilWeightResult(emptyList(), emptyList(), dropped, scheme)
        }

        val maxYield = valid.maxOf { it.sugarYield }
        val maxCost = valid.maxOf { it.firewoodCost }

        val ranks = valid.map { batch ->
            scoreBatch(batch, scheme, maxYield, maxCost)
        }.sortedWith(
            compareByDescending<SyrupboilWeightRank> { it.score }
                .thenBy { it.batch.batchId }
        )

        val k = coerceK(topK, ranks.size)
        val top = if (k >= ranks.size) ranks else ranks.subList(0, k)
        return SyrupboilWeightResult(
            ranks = ranks,
            topK = top,
            droppedIds = dropped,
            scheme = scheme
        )
    }

    /**
     * 批次合法性：出糖率与耗柴都必须有限且非负。
     * 为什么耗柴也拦负值：记秤笔误出现负柴，会在取反段被当成省柴最优，
     * 虚高名次，必须剔除而不是放行。
     */
    private fun isValidBatch(batch: SyrupboilWeightBatch): Boolean {
        return batch.sugarYield.isFinite() &&
            batch.firewoodCost.isFinite() &&
            batch.sugarYield >= 0.0 &&
            batch.firewoodCost >= 0.0 &&
            batch.batchId.isNotBlank()
    }

    /**
     * 单批打分与贡献分解。
     * 归一基准为队列最大值：最大值那段归一为 1，其余按比例落位；
     * 基准为零（全零出糖或全零耗柴）时对应段统一取 0 或 1，避免除零。
     */
    private fun scoreBatch(
        batch: SyrupboilWeightBatch,
        scheme: SyrupboilScheme,
        maxYield: Double,
        maxCost: Double
    ): SyrupboilWeightRank {
        val normYield = if (maxYield > 0.0) batch.sugarYield / maxYield else 0.0
        val normCost = if (maxCost > 0.0) batch.firewoodCost / maxCost else 0.0
        val costPreference = 1.0 - normCost

        val yieldPart = scheme.yieldWeight * normYield
        val firewoodPart = scheme.firewoodWeight * costPreference
        val score = yieldPart + firewoodPart

        val decomposed = score > SCORE_EPSILON
        val yieldShare = if (decomposed) yieldPart / score else 0.0
        val firewoodShare = if (decomposed) firewoodPart / score else 0.0

        return SyrupboilWeightRank(
            batch = batch,
            score = score,
            yieldShare = yieldShare,
            firewoodShare = firewoodShare,
            scheme = scheme,
            decomposed = decomposed
        )
    }

    /**
     * TopK 截断值：K 小于 1 取零，大于队列长度取全长。
     * 为什么钳在闭区间：外部传参可能乱给，排序层自己收口，不把越界 K 传给截取。
     */
    private fun coerceK(topK: Int, size: Int): Int {
        if (topK <= 0) return 0
        return if (topK >= size) size else topK
    }

    /**
     * 某批次在结果中的名次（从 1 起）；不在表内返回 0。
     * 适用条件：供台账查名次，名次按已排好的 ranks 顺序取。
     */
    fun rankOf(result: SyrupboilWeightResult, batchId: String): Int {
        result.ranks.forEachIndexed { index, rank ->
            if (rank.batch.batchId == batchId) return index + 1
        }
        return 0
    }

    /**
     * 单批出糖归一值：以队列最大出糖为基准。
     * 为什么暴露归一值：台账要解释名次时，单看得分看不出是哪一段拉上去的，
     * 归一值配合贡献分解才能说清。基准为零时返回零，不除零。
     */
    fun normalizedYield(batch: SyrupboilWeightBatch, maxYield: Double): Double {
        if (maxYield <= 0.0) return 0.0
        return batch.sugarYield / maxYield
    }

    /**
     * 单批省柴偏好值：1 − 归一耗柴。
     * 耗柴越低偏好越高；队列全零耗柴时归一为零，偏好统一取一，
     * 表示大家都不费柴，耗柴段不拉开差距。
     */
    fun firewoodPreference(batch: SyrupboilWeightBatch, maxCost: Double): Double {
        if (maxCost <= 0.0) return 1.0
        return 1.0 - batch.firewoodCost / maxCost
    }

    /**
     * 糖柴效率：出糖率 / 耗柴，看每斤柴换多少糖率。
     * 用途：双权重之外的单指标对照，省柴视角下的高效批次；
     * 耗柴为零时返回零，避免除零，不把零柴记成无限高效。
     */
    fun sugarPerFirewood(batch: SyrupboilWeightBatch): Double {
        if (batch.firewoodCost <= 0.0) return 0.0
        return batch.sugarYield / batch.firewoodCost
    }

    /**
     * 方案权重是否自洽：两段权重均非负。
     * 为什么校验：权重方案是枚举写死的，留此校验供后续新增方案时把关，
     * 防止出现负权重把名次方向拧反。
     */
    fun schemeWeightsValid(scheme: SyrupboilScheme): Boolean {
        return scheme.yieldWeight >= 0.0 && scheme.firewoodWeight >= 0.0
    }

    /**
     * 得分明细分解：返回出糖段得分、耗柴段得分与总分。
     * 适用条件：与 rank 同一归一基准；外部对照方案时可复算两段占比。
     */
    fun breakdown(
        batch: SyrupboilWeightBatch,
        scheme: SyrupboilScheme,
        maxYield: Double,
        maxCost: Double
    ): Triple<Double, Double, Double> {
        val yieldPart = scheme.yieldWeight * normalizedYield(batch, maxYield)
        val firewoodPart = scheme.firewoodWeight * firewoodPreference(batch, maxCost)
        return Triple(yieldPart, firewoodPart, yieldPart + firewoodPart)
    }
}
