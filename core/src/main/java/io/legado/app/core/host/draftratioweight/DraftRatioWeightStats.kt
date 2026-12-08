package io.legado.app.core.host.draftratioweight

/**
 * 双权重排序汇总（Stats 层）。
 *
 * 纯函数聚合，不持有排序结果的可变副本；重复汇总同一批输入结论一致。
 */
class DraftRatioWeightStats {

    /** 排序汇总结果：名次头名、两段平均贡献与剔除计数并列。 */
    data class RankSummary(
        val totalCount: Int,
        val validCount: Int,
        val rejectedCount: Int,
        val averageScore: Double,
        val averageOutShare: Double,
        val averageBreakShare: Double,
        val topBatchId: String,
        val schemeLabel: String
    )

    private val host = DraftRatioWeightHost()

    /**
     * 汇总指定方案下的排序结果。
     *
     * 口径：均值只按有效批次计算；空批头名记空串，避免返回 null。
     */
    fun summarize(batches: List<YarnBatch>, scheme: Scheme): RankSummary {
        val ranked = host.rankAll(batches, scheme)
        val valid = ranked.size
        val rejected = batches.size - valid

        val averageScore = if (valid > 0) ranked.map { it.score }.average() else 0.0
        val averageOut = if (valid > 0) ranked.map { it.outShare }.average() else 0.0
        val averageBreak = if (valid > 0) ranked.map { it.breakShare }.average() else 0.0
        val topId = ranked.firstOrNull()?.batchId.orEmpty()

        return RankSummary(
            totalCount = batches.size,
            validCount = valid,
            rejectedCount = rejected,
            averageScore = averageScore,
            averageOutShare = averageOut,
            averageBreakShare = averageBreak,
            topBatchId = topId,
            schemeLabel = scheme.label
        )
    }

    /**
     * 无效批次原因分布。
     * 返回顺序与首次出现一致；全部合法时返回空表。
     */
    fun rejectBreakdown(batches: List<YarnBatch>): Map<String, Int> {
        val breakdown = LinkedHashMap<String, Int>()
        for (batch in batches) {
            if (!host.isValid(batch)) {
                val code = host.rejectCode(batch)
                breakdown[code] = breakdown.getOrDefault(code, 0) + 1
            }
        }
        return breakdown
    }

    /**
     * 对比两套权重方案的头名顺序。
     * 返回两张方案各自的头名批号；用于观察权重切换是否改变首选批次。
     */
    fun schemeSwitchTop(batches: List<YarnBatch>): Map<String, String> {
        val balancedTop = host.rankAll(batches, Scheme.BALANCED).firstOrNull()?.batchId.orEmpty()
        val breakFirstTop = host.rankAll(batches, Scheme.BREAK_FIRST).firstOrNull()?.batchId.orEmpty()
        return linkedMapOf(
            Scheme.BALANCED.label to balancedTop,
            Scheme.BREAK_FIRST.label to breakFirstTop
        )
    }

    /**
     * 取某一方案下贡献最偏向出纱段的批次（outShare 最高）。
     * 空批返回 null：调用方需自行判空，本函数不伪造占位批号。
     */
    fun mostOutputDriven(batches: List<YarnBatch>, scheme: Scheme): RankedBatch? {
        return host.rankAll(batches, scheme).maxByOrNull { it.outShare }
    }

    /**
     * 取某一方案下避断贡献最高的批次（breakShare 最高）。
     * 与出纱最偏批次对照，可看出排序由哪一段主导。
     */
    fun mostBreakAvoided(batches: List<YarnBatch>, scheme: Scheme): RankedBatch? {
        return host.rankAll(batches, scheme).maxByOrNull { it.breakShare }
    }

    /**
     * 得分离散度：最高分减最低分。
     * 有效批少于 2 条时记 0；离散度小说明批次表现接近，排序敏感度低。
     */
    fun scoreSpread(batches: List<YarnBatch>, scheme: Scheme): Double {
        val ranked = host.rankAll(batches, scheme)
        if (ranked.size < 2) return 0.0
        return ranked.first().score - ranked.last().score
    }

    /**
     * 两套方案头名是否一致。
     * 一致说明首选批次对权重不敏感；不一致说明权重切换会改变决策。
     */
    fun schemeTopAgree(batches: List<YarnBatch>): Boolean {
        val tops = statsSwitchTop(batches)
        val values = tops.values.toList()
        return values.size == 2 && values[0] == values[1]
    }

    /**
     * 输出指定方案下的批号名次序列。
     * 便于与历史名次表逐位对账；空批返回空表。
     */
    fun rankedIds(batches: List<YarnBatch>, scheme: Scheme): List<String> {
        return host.rankAll(batches, scheme).map { it.batchId }
    }

    /**
     * 列出被剔除的原始批次。
     * 保持入参顺序，供人工回查；合法批次不进入该清单。
     */
    fun rejectedBatches(batches: List<YarnBatch>): List<YarnBatch> {
        return batches.filter { !host.isValid(it) }
    }

    /**
     * 两套方案各自的前 K 名批号表。
     * 返回方案标签到批号序列的映射，便于并排观察权重切换对名次的影响。
     */
    fun topByScheme(batches: List<YarnBatch>, k: Int): Map<String, List<String>> {
        val balanced = host.topK(batches, k, Scheme.BALANCED).map { it.batchId }
        val breakFirst = host.topK(batches, k, Scheme.BREAK_FIRST).map { it.batchId }
        return linkedMapOf(
            Scheme.BALANCED.label to balanced,
            Scheme.BREAK_FIRST.label to breakFirst
        )
    }

    /**
     * 被剔除批次的批号清单。
     * 保持入参顺序；合法批号不进入清单，供回查表直接取用。
     */
    fun rejectedIds(batches: List<YarnBatch>): List<String> =
        rejectedBatches(batches).map { it.batchId.ifBlank { "(无批号)" } }

    /**
     * 两套方案下的平均分对照。
     * 分数高低只在同方案内比较；跨方案平均分仅作结构参照，不排优劣。
     */
    fun averageScoreByScheme(batches: List<YarnBatch>): Map<String, Double> {
        val balanced = summarize(batches, Scheme.BALANCED).averageScore
        val breakFirst = summarize(batches, Scheme.BREAK_FIRST).averageScore
        return linkedMapOf(
            Scheme.BALANCED.label to balanced,
            Scheme.BREAK_FIRST.label to breakFirst
        )
    }

    /**
     * 出纱段贡献分档：偏出纱 / 均衡 / 偏避断三类。
     * 分界取 0.5：outShare 高于 0.6 记偏出纱，低于 0.4 记偏避断，中间为均衡。
     */
    fun outShareBuckets(batches: List<YarnBatch>, scheme: Scheme): Map<String, Int> {
        val buckets = LinkedHashMap<String, Int>()
        buckets["偏出纱"] = 0
        buckets["均衡"] = 0
        buckets["偏避断"] = 0
        for (item in host.rankAll(batches, scheme)) {
            val bucket = when {
                item.outShare > 0.6 -> "偏出纱"
                item.outShare < 0.4 -> "偏避断"
                else -> "均衡"
            }
            buckets[bucket] = buckets.getOrDefault(bucket, 0) + 1
        }
        return buckets
    }

    /**
     * 得分最低的批次。
     * 空批返回 null；末名与首名对照可看出批内头尾差距。
     */
    fun lowestBatch(batches: List<YarnBatch>, scheme: Scheme): RankedBatch? {
        return host.rankAll(batches, scheme).lastOrNull()
    }

    /**
     * 得分中位数：有效批数为偶数时取中间两项均值。
     * 中位数不受头尾极端值拉扯，适合描述一批纱批的中间水平。
     */
    fun medianScore(batches: List<YarnBatch>, scheme: Scheme): Double {
        val scores = host.rankAll(batches, scheme).map { it.score }
        if (scores.isEmpty()) return 0.0
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /**
     * 批号是否全部可溯源。
     * 存在空批号返回 false；录入质检可据此拦截空批号批次。
     */
    fun allTraceable(batches: List<YarnBatch>): Boolean =
        batches.all { host.hasTraceableId(it) }

    /** 两套方案的中文标签清单；枚举标签集中导出，界面不另写文案，避免标签与方案漂移。 */
    fun schemeLabels(): List<String> = Scheme.values().map { it.label }

    /**
     * 输出合法批次的原始记录清单。
     * 保持入参顺序，供下游在干净数据上继续工艺计算。
     */
    fun validBatches(batches: List<YarnBatch>): List<YarnBatch> =
        batches.filter { host.isValid(it) }

    /** 合法批次条数：与汇总 validCount 口径一致，单独暴露便于看板取用。 */
    fun validCount(batches: List<YarnBatch>): Int = validBatches(batches).size

    /** 非法批次条数：总条数减合法条数，不重复遍历校验逻辑。 */
    fun rejectedCount(batches: List<YarnBatch>): Int = batches.size - validCount(batches)

    /**
     * 取排序结果中的名次边界对：首名与末名批号。
     * 空批返回双空串；有结果时首末名次对便于快速核对头尾。
     */
    fun headAndTail(batches: List<YarnBatch>, scheme: Scheme): Pair<String, String> {
        val ranked = host.rankAll(batches, scheme)
        val head = ranked.firstOrNull()?.batchId.orEmpty()
        val tail = ranked.lastOrNull()?.batchId.orEmpty()
        return head to tail
    }

    private fun statsSwitchTop(batches: List<YarnBatch>): Map<String, String> {
        val balancedTop = host.rankAll(batches, Scheme.BALANCED).firstOrNull()?.batchId.orEmpty()
        val breakFirstTop = host.rankAll(batches, Scheme.BREAK_FIRST).firstOrNull()?.batchId.orEmpty()
        return linkedMapOf(
            Scheme.BALANCED.label to balancedTop,
            Scheme.BREAK_FIRST.label to breakFirstTop
        )
    }
}
