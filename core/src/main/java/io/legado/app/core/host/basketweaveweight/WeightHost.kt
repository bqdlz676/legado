package io.legado.app.core.host.basketweaveweight

/**
 * 双权重排序宿主：按成品量与篾宽细度两段归一化得分加权求和，输出名次与贡献分解。
 *
 * 两段口径：
 * 成品段得分 = 本件成品量 / 批次最大成品量；
 * 细度段得分 = 1 − (本件篾宽 − 最窄篾宽) / (最宽 − 最窄)，越窄分越高。
 * 适用条件：同一批次内横向比较；跨批次量纲不同，不能直接复用得分。
 * 兜底约束：空批次、全零成品量、篾宽全同、非有限值都返回确定结果，不抛异常。
 */
object WeightHost {

    /**
     * 主排序入口。
     * @param items 待排序条目
     * @param scheme 权重方案
     * @param topK 取前 K 名；小于等于 0 时 TopK 切片为空
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightReport {
        if (items.isEmpty()) {
            return WeightReport(scheme = scheme, items = emptyList(), topK = emptyList())
        }

        val qtyMax = items.map { it.finishedQty }.filter { it.isFinite() }.maxOrNull() ?: 0.0
        val widths = items.map { it.stripWidthMm }.filter { it.isFinite() }
        val widthMin = widths.minOrNull() ?: 0.0
        val widthMax = widths.maxOrNull() ?: 0.0
        val widthRange = widthMax - widthMin

        val ranked = items.map { item ->
            val qtyScore = qtyScoreOf(item.finishedQty, qtyMax)
            val fineScore = fineScoreOf(item.stripWidthMm, widthMin, widthRange)
            val qtyShare = qtyScore * scheme.qtyWeight
            val fineShare = fineScore * scheme.fineWeight
            val total = qtyShare + fineShare
            // 段内占比：两段贡献在自身总分里的份额；总分为零时记零，不除零。
            val qtyWithin = if (total > 0.0) qtyShare / total else 0.0
            val fineWithin = if (total > 0.0) fineShare / total else 0.0
            WeightRanked(
                id = item.id,
                qtyScore = qtyScore,
                fineScore = fineScore,
                qtyShare = qtyShare,
                fineShare = fineShare,
                totalScore = total,
                rank = 0,
                qtyWithin = qtyWithin,
                fineWithin = fineWithin
            )
        }

        // 排序：总分降序；并列时按编号升序，保证同批数据每次名次一致。
        val ordered = ranked.sortedWith(
            compareByDescending<WeightRanked> { it.totalScore }
                .thenBy { it.id }
        ).mapIndexed { index, item -> item.copy(rank = index + 1) }

        val slice = when {
            topK <= 0 -> emptyList()
            topK >= ordered.size -> ordered
            else -> ordered.take(topK)
        }

        return WeightReport(
            scheme = scheme,
            items = ordered,
            topK = slice,
            qtyMax = qtyMax,
            widthMin = widthMin,
            widthMax = widthMax
        )
    }

    /**
     * 名次变动对照：同一批条目在两份报告间的名次差（旧名次 − 新名次）。
     * 正数表示上升，负数表示下滑；条目缺失时不计入，避免编号错位。
     */
    fun rankMovement(before: WeightReport, after: WeightReport): Map<String, Int> {
        val beforeRank = before.items.associate { it.id to it.rank }
        return after.items.mapNotNull { item ->
            val old = beforeRank[item.id] ?: return@mapNotNull null
            item.id to (old - item.rank)
        }.toMap()
    }

    /**
     * 成品段得分：批次最大量为分母。
     * 若整批成品量全为零或非有限，分母不可信，成品段一律记零；
     * 此时细度段仍独立计算，不连带失真。
     */
    private fun qtyScoreOf(qty: Double, qtyMax: Double): Double {
        if (!qty.isFinite() || qtyMax <= 0.0) return 0.0
        return (qty / qtyMax).coerceIn(0.0, 1.0)
    }

    /**
     * 细度段得分：篾宽越窄分越高。
     * 篾宽全同（极差为零）时，细度无可比较，各件记中性分 0.5；
     * 非有限宽度记零分，交由上层排查脏数据。
     */
    private fun fineScoreOf(width: Double, widthMin: Double, widthRange: Double): Double {
        if (!width.isFinite()) return 0.0
        if (widthRange <= 0.0) return 0.5
        val relative = (width - widthMin) / widthRange
        return (1.0 - relative).coerceIn(0.0, 1.0)
    }

    /** 单条贡献分解复核：两段贡献之和应等于总分，供测试与对账调用。 */
    fun decompose(item: WeightRanked): Double = item.qtyShare + item.fineShare

    /** 成品段归一化对外复用入口：分母不可信时回零。 */
    fun normalizeQty(qty: Double, qtyMax: Double): Double = qtyScoreOf(qty, qtyMax)

    /** 细度段归一化对外复用入口：极差为零时回中性分 0.5。 */
    fun normalizeFine(width: Double, widthMin: Double, widthRange: Double): Double =
        fineScoreOf(width, widthMin, widthRange)

    /**
     * 并列裁决：两条总分相同时按编号升序取胜者。
     * 与排序层的兜底规则保持一致，避免两处各判各的。
     */
    fun tieBreakWinner(a: WeightItem, b: WeightItem): String =
        if (a.id <= b.id) a.id else b.id

    /** 判断条目是否在 TopK 切片内；报告为空时返回 false。 */
    fun isTopK(itemId: String, report: WeightReport): Boolean =
        report.topK.any { it.id == itemId }

    /** 榜首条目；空报告返回 null。 */
    fun topItem(report: WeightReport): WeightRanked? = report.items.firstOrNull()

    /** 榜尾条目；空报告返回 null。 */
    fun bottomItem(report: WeightReport): WeightRanked? = report.items.lastOrNull()

    /** 按编号取条目名次；编号缺失返回 null。 */
    fun rankOf(itemId: String, report: WeightReport): Int? =
        report.items.firstOrNull { it.id == itemId }?.rank

    /**
     * 批次基线是否可信：有正成品量且篾宽有极差。
     * 基线不可信时得分仅供参考，报表要标注「同批均质」。
     */
    fun hasReliableBaseline(items: List<WeightItem>): Boolean {
        val qtyMax = items.map { it.finishedQty }.filter { it.isFinite() }.maxOrNull() ?: 0.0
        val widths = items.map { it.stripWidthMm }.filter { it.isFinite() }
        val range = (widths.maxOrNull() ?: 0.0) - (widths.minOrNull() ?: 0.0)
        return qtyMax > 0.0 && range > 0.0
    }

    /** 报告条目总数；空报告记零。 */
    fun itemCount(report: WeightReport): Int = report.items.size

    /** 批次最高总分；空报告记零。 */
    fun maxScore(report: WeightReport): Double =
        report.items.maxOfOrNull { it.totalScore } ?: 0.0

    /** 批次最低总分；空报告记零。 */
    fun minScore(report: WeightReport): Double =
        report.items.minOfOrNull { it.totalScore } ?: 0.0

    /** 方案名反查入口：脏名回退均衡方案。 */
    fun schemeOf(name: String): WeightScheme = WeightScheme.fromName(name)

    /** 可用权重方案数量：固定两套，供方案切换表头校验。 */
    fun schemeCount(): Int = WeightScheme.entries.size
}
