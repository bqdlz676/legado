package io.legado.app.core.host.aromakeepweight

/**
 * 双权重排序宿主。
 * 打分思路：香气段越高越好直接归一；耗炭段越低越好，先在批次 cohort 内
 * 极差归一再取反。两段各乘方案权重得到贡献值，贡献占比即该段在总分中的份额。
 * 非法批次剔除出归一化队列，但仍返回确定对象，不抛异常。
 */
class AromakeepweightHost {

    /** 两套可选权重方案；新增方案在此登记即可。 */
    fun schemes(): List<AromakeepweightScheme> = listOf(
        AromakeepweightScheme(
            key = AromakeepweightConst.SCHEME_BALANCED,
            label = "均衡",
            wAroma = 0.5,
            wChar = 0.5
        ),
        AromakeepweightScheme(
            key = AromakeepweightConst.SCHEME_AROMA_FIRST,
            label = "香气优先",
            wAroma = 0.7,
            wChar = 0.3
        )
    )

    /** 按键取方案；键名不识回退均衡方案，避免空指针。 */
    fun schemeByKey(key: String): AromakeepweightScheme =
        schemes().firstOrNull { it.key == key } ?: schemes().first()

    /**
     * 全量打分并按总分降序排名。
     * 适用条件：批次列表可为空；空列表返回空结果。
     */
    fun scoreAll(batches: List<AromakeepweightBatch>, schemeKey: String): List<AromakeepweightScored> {
        val scheme = schemeByKey(schemeKey)
        val validBatches = batches.filter { isValid(it) }

        // 耗炭极差：cohort 内最大最小之差；极差为 0 说明各批耗炭相同，
        // 取中性 0.5，既不奖励也不惩罚，避免除零与 0/0 失真。
        val charcoalMin = validBatches.minOfOrNull { it.charcoalKg } ?: 0.0
        val charcoalMax = validBatches.maxOfOrNull { it.charcoalKg } ?: 0.0
        val charcoalRange = charcoalMax - charcoalMin

        val scoredValid = validBatches.map { batch ->
            val aromaNorm = (batch.aromaRetention / AromakeepweightConst.AROMA_MAX).coerceIn(0.0, 1.0)
            val charScore = if (charcoalRange > 0.0) {
                1.0 - (batch.charcoalKg - charcoalMin) / charcoalRange
            } else {
                0.5
            }
            val aromaContrib = scheme.wAroma * aromaNorm
            val charContrib = scheme.wChar * charScore
            val total = aromaContrib + charContrib
            // 占比按总分拆分；总分为 0（两段都打 0）时均分 0.5/0.5，保证份额和为 1。
            val aromaShare = if (total > 0.0) aromaContrib / total else 0.5
            val charShare = if (total > 0.0) charContrib / total else 0.5
            AromakeepweightScored(
                batchId = batch.batchId,
                schemeKey = scheme.key,
                valid = true,
                score = total,
                aromaNorm = aromaNorm,
                charScore = charScore,
                aromaContribution = aromaContrib,
                charcoalContribution = charContrib,
                aromaShare = aromaShare,
                charcoalShare = charShare,
                rank = AromakeepweightConst.RANK_INVALID
            )
        }

        val ordered = scoredValid.sortedByDescending { it.score }
        val ranked = ordered.mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }

        // 非法批次原样补回，名次置 -1，便于台账追溯录入问题。
        val invalid = batches.filterNot { isValid(it) }.map { batch ->
            AromakeepweightScored(
                batchId = batch.batchId,
                schemeKey = scheme.key,
                valid = false,
                score = 0.0,
                aromaNorm = 0.0,
                charScore = 0.0,
                aromaContribution = 0.0,
                charcoalContribution = 0.0,
                aromaShare = 0.0,
                charcoalShare = 0.0,
                rank = AromakeepweightConst.RANK_INVALID
            )
        }
        return ranked + invalid
    }

    /** 取前 K 名；K 非正时回退空列表，K 超过有效人数时返回全部有效批次。 */
    fun topK(batches: List<AromakeepweightBatch>, schemeKey: String, k: Int): List<AromakeepweightScored> {
        if (k <= 0) return emptyList()
        return scoreAll(batches, schemeKey).filter { it.valid }.take(k)
    }

    /** 两段占比之差：香气段领先耗炭段多少；用于判断批次靠哪一段取胜。 */
    fun shareGap(item: AromakeepweightScored): Double =
        kotlin.math.abs(item.aromaShare - item.charcoalShare)

    /** 方案权重和是否归一：两段权重和应贴近 1，否则占比口径失真。 */
    fun schemeWeightSumValid(scheme: AromakeepweightScheme): Boolean {
        val sum = scheme.wAroma + scheme.wChar
        return kotlin.math.abs(sum - 1.0) <= AromakeepweightConst.WEIGHT_SUM_TOLERANCE
    }

    /** 两条记录按总分比较：a 高于 b 返回正，持平返回 0，低于返回负。 */
    fun compareByScore(a: AromakeepweightScored, b: AromakeepweightScored): Int =
        when {
            a.score > b.score -> 1
            a.score < b.score -> -1
            else -> 0
        }

    /** 按批次编号取名次；查不到返回无效名次占位。 */
    fun rankOf(batchId: String, scored: List<AromakeepweightScored>): Int =
        scored.firstOrNull { it.batchId == batchId }?.rank ?: AromakeepweightConst.RANK_INVALID

    /** 有效批次按名次升序的编号表，供 TopK 展示与对账。 */
    fun orderedBatchIds(scored: List<AromakeepweightScored>): List<String> =
        scored.filter { it.valid }.sortedBy { it.rank }.map { it.batchId }

    /**
     * 两套方案首名是否一致：一致说明排序结论稳健，不一致提示权重偏好影响结论。
     * 适用条件：分别用两套方案各跑一次 scoreAll 后传入对比。
     */
    fun topBatchAgree(first: List<AromakeepweightScored>, second: List<AromakeepweightScored>): Boolean {
        val topA = orderedBatchIds(first).firstOrNull() ?: return false
        val topB = orderedBatchIds(second).firstOrNull() ?: return false
        return topA == topB
    }

    /** 逐条贡献分解注记：编号、总分、香气段份额、耗炭段份额。 */
    fun decomposeText(item: AromakeepweightScored): String {
        if (!item.valid) return "${item.batchId}：无效记录"
        return "${item.batchId}｜总分 ${"%.3f".format(item.score)}｜" +
            "香气段 ${"%.1f".format(item.aromaShare * 100)}%｜" +
            "耗炭段 ${"%.1f".format(item.charcoalShare * 100)}%"
    }

    /**
     * 单条非法原因说明：先查非有限数，再查香气区间，最后查耗炭区间。
     * 返回空串表示合法；适用条件：录入侧需要逐条提示错在哪一项。
     */
    fun invalidReason(batch: AromakeepweightBatch): String {
        if (!batch.aromaRetention.isFinite() || !batch.charcoalKg.isFinite()) {
            return "含 NaN 或 Infinity"
        }
        if (batch.aromaRetention < AromakeepweightConst.AROMA_MIN ||
            batch.aromaRetention > AromakeepweightConst.AROMA_MAX
        ) {
            return "香气留存超出 0–100 区间"
        }
        if (batch.charcoalKg < AromakeepweightConst.CHARCOAL_MIN ||
            batch.charcoalKg > AromakeepweightConst.CHARCOAL_MAX
        ) {
            return "耗炭量超出合法区间"
        }
        return ""
    }

    /** 方案键取中文标签；不识回退均衡方案标签。 */
    fun schemeLabel(key: String): String = schemeByKey(key).label

    /** cohort 耗炭极值；空队列返回 0..0，供归一化复盘使用。 */
    fun charcoalExtremes(batches: List<AromakeepweightBatch>): Pair<Double, Double> {
        val valid = batches.filter { isValid(it) }
        val min = valid.minOfOrNull { it.charcoalKg } ?: 0.0
        val max = valid.maxOfOrNull { it.charcoalKg } ?: 0.0
        return min to max
    }

    /**
     * 单条合法性：数值有限，香气落在 0..100，耗炭落在 0..上限。
     * 为什么在这里集中判：归一化与打分都假设输入合法，提前剔除保证 cohort 干净。
     */
    private fun isValid(batch: AromakeepweightBatch): Boolean {
        if (!batch.aromaRetention.isFinite() || !batch.charcoalKg.isFinite()) return false
        if (batch.aromaRetention < AromakeepweightConst.AROMA_MIN ||
            batch.aromaRetention > AromakeepweightConst.AROMA_MAX
        ) {
            return false
        }
        if (batch.charcoalKg < AromakeepweightConst.CHARCOAL_MIN ||
            batch.charcoalKg > AromakeepweightConst.CHARCOAL_MAX
        ) {
            return false
        }
        return true
    }
}
