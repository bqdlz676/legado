package io.legado.app.core.host.kojiweight

/**
 * 双权重排序宿主：按出品率与陈酿时长合成总分，输出 TopK 与逐条贡献分解。
 * 为什么无状态：排序是纯函数，同清单同方案两次结果逐字相等；方案切换只改权重常数，不动算法。
 */
class KojiWeightHost {

    /**
     * 排序主入口。空清单返空结果不抛异常；K 越界先钳到 [0, 清单长度]。
     * 为什么先归一再加权：出品率与天数量纲不同，不归一则陈酿天数会凭数值压过出品率。
     */
    fun rank(records: List<BatchRecord>, scheme: WeightScheme, k: Int): WeightResult {
        if (records.isEmpty()) {
            return WeightResult(scheme, emptyList(), emptyList(), 0, WeightErrorCode.EMPTY_INPUT)
        }
        val weightPair = weights(scheme)
        val maxAging = records.maxOf { it.agingDays.coerceAtLeast(0L) }
        val invalidCount = records.count { isInvalid(it) }
        val scored = records.map { raw ->
            val yieldNorm = normalizeYield(raw.yieldRate)
            val agingNorm = if (maxAging > 0L) {
                raw.agingDays.coerceAtLeast(0L).toDouble() / maxAging.toDouble()
            } else {
                0.0
            }
            val yieldSegment = weightPair.first * yieldNorm
            val agingSegment = weightPair.second * agingNorm
            val total = yieldSegment + agingSegment
            // 占比按两段原始得分拆分；总分零时两段各半，避免除零也避免占比悬空。
            val yieldShare = if (total > 0.0) yieldSegment / total else 0.5
            val agingShare = if (total > 0.0) agingSegment / total else 0.5
            WeightedEntry(
                batchId = raw.batchId,
                totalScore = total,
                yieldSegment = yieldSegment,
                agingSegment = agingSegment,
                yieldShare = yieldShare,
                agingShare = agingShare,
                rank = 0,
                yieldRank = 0,
                agingRank = 0,
                scorePercentile = 0.0
            )
        }
        // 综合名次：总分降序，同分按批次号升序兜底，排序结果确定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<WeightedEntry> { it.totalScore }.thenBy { it.batchId }
        )
        val yieldRankMap = rankMap(scored, byYield = true)
        val agingRankMap = rankMap(scored, byYield = false)
        val maxTotal = sorted.maxOf { it.totalScore }
        val ranked = sorted.mapIndexed { index, entry ->
            val percentile = if (maxTotal > 0.0) entry.totalScore / maxTotal else 0.0
            entry.copy(
                rank = index + 1,
                yieldRank = yieldRankMap[entry.batchId] ?: 0,
                agingRank = agingRankMap[entry.batchId] ?: 0,
                scorePercentile = percentile.coerceIn(0.0, 1.0)
            )
        }
        val safeK = k.coerceIn(0, ranked.size)
        val topK = ranked.take(safeK)
        return WeightResult(
            scheme = scheme,
            topK = topK,
            all = ranked,
            invalidCount = invalidCount,
            errorCode = WeightErrorCode.OK
        )
    }

    /**
     * 两套方案对比：同一份清单分别排一遍，比对榜单顺序与领先方案。
     * 为什么不直接比总分均值：派单复盘关心的是名次怎么动，顺序变化比分数差更直接。
     */
    fun compareSchemes(records: List<BatchRecord>, k: Int): SchemeComparison {
        val balanced = rank(records, WeightScheme.BALANCED, k)
        val yieldFirst = rank(records, WeightScheme.YIELD_FIRST, k)
        val balancedIds = balanced.all.map { it.batchId }
        val yieldFirstIds = yieldFirst.all.map { it.batchId }
        val orderChanged = balancedIds != yieldFirstIds
        val topBatch = yieldFirst.all.firstOrNull()?.batchId ?: ""
        val balancedTop = balanced.all.firstOrNull()?.totalScore ?: 0.0
        val yieldFirstTop = yieldFirst.all.firstOrNull()?.totalScore ?: 0.0
        val leader = if (yieldFirstTop > balancedTop) WeightScheme.YIELD_FIRST else WeightScheme.BALANCED
        return SchemeComparison(
            balancedOrder = balanced.all,
            yieldFirstOrder = yieldFirst.all,
            orderChanged = orderChanged,
            topBatch = topBatch,
            schemeLeader = leader
        )
    }

    /**
     * 按指定字段重排：综合总分、出品段、陈酿段三套主轴，同分仍按批次号升序兜底。
     * 为什么先取全量再切片：重排口径只改排序键，归一化与权重合成仍复用 rank 主路径。
     */
    fun rankBy(
        records: List<BatchRecord>,
        scheme: WeightScheme,
        field: SortField,
        k: Int
    ): List<WeightedEntry> {
        val base = rank(records, scheme, records.size)
        val sorted = when (field) {
            SortField.TOTAL -> base.all
            SortField.YIELD_SEGMENT -> base.all.sortedWith(
                compareByDescending<WeightedEntry> { it.yieldSegment }.thenBy { it.batchId }
            )
            SortField.AGING_SEGMENT -> base.all.sortedWith(
                compareByDescending<WeightedEntry> { it.agingSegment }.thenBy { it.batchId }
            )
        }
        val safeK = k.coerceIn(0, sorted.size)
        return sorted.take(safeK)
    }

    /**
     * 两段对比报告：同清单跑两套方案，逐批次对照分数并判断长板段。
     * 为什么长板按段内名次判：段得分受权重缩放，名次比原始分更能看出该批次靠哪一段立足。
     */
    fun segmentReport(records: List<BatchRecord>): List<SegmentReport> {
        if (records.isEmpty()) {
            return emptyList()
        }
        val balanced = rank(records, WeightScheme.BALANCED, records.size)
        val yieldFirst = rank(records, WeightScheme.YIELD_FIRST, records.size)
        val balancedMap = balanced.all.associate { it.batchId to it }
        return yieldFirst.all.map { yf ->
            val bal = balancedMap[yf.batchId] ?: yf
            val yieldLead = yf.yieldRank <= yf.agingRank
            val agingLead = yf.agingRank < yf.yieldRank
            SegmentReport(
                batchId = yf.batchId,
                balancedScore = bal.totalScore,
                yieldFirstScore = yf.totalScore,
                yieldLead = yieldLead,
                agingLead = agingLead
            )
        }
    }

    /** 段内名次表：按指定段得分降序、批次号升序兜底，返回批次号到名次的映射。 */
    private fun rankMap(entries: List<WeightedEntry>, byYield: Boolean): Map<String, Int> {
        val sorted = entries.sortedWith(
            if (byYield) {
                compareByDescending<WeightedEntry> { it.yieldSegment }.thenBy { it.batchId }
            } else {
                compareByDescending<WeightedEntry> { it.agingSegment }.thenBy { it.batchId }
            }
        )
        return sorted.mapIndexed { index, entry -> entry.batchId to index + 1 }.toMap()
    }

    /** 取方案对应权重：均衡各半，出品优先向出品率倾斜三成。 */
    private fun weights(scheme: WeightScheme): Pair<Double, Double> {
        return when (scheme) {
            WeightScheme.BALANCED -> Pair(BALANCED_W_YIELD, BALANCED_W_AGING)
            WeightScheme.YIELD_FIRST -> Pair(YIELD_FIRST_W_YIELD, YIELD_FIRST_W_AGING)
        }
    }

    /** 方案中文名：展示层直接取用，不在界面代码里再写一套方案译名映射。 */
    fun schemeName(scheme: WeightScheme): String {
        return when (scheme) {
            WeightScheme.BALANCED -> "均衡"
            WeightScheme.YIELD_FIRST -> "出品优先"
        }
    }

    /** 无效记录判定：出品率非有限（NaN / ±Inf）或陈酿天数为负；负值归一在测算侧兜底，计数在此单列。 */
    private fun isInvalid(record: BatchRecord): Boolean {
        return !record.yieldRate.isFinite() || record.agingDays < 0L
    }

    /** 出品率归一：NaN 或 ±Inf 置零，负值与超 1 值双向钳制到 [0,1]。 */
    private fun normalizeYield(yieldRate: Double): Double {
        if (!yieldRate.isFinite()) {
            return 0.0
        }
        return yieldRate.coerceIn(0.0, 1.0)
    }

    companion object {
        /** 均衡方案出品段权重。 */
        const val BALANCED_W_YIELD: Double = 0.5
        /** 均衡方案陈酿段权重。 */
        const val BALANCED_W_AGING: Double = 0.5
        /** 出品优先方案出品段权重。 */
        const val YIELD_FIRST_W_YIELD: Double = 0.7
        /** 出品优先方案陈酿段权重。 */
        const val YIELD_FIRST_W_AGING: Double = 0.3
    }
}
