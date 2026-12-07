package io.legado.app.core.host.redpasteweight

/**
 * 双权重排序宿主：纯函数式编排批次校验、工时归一化与合成排序。
 * 为什么不持有可变计算状态：同一条批次重复排序必须得到同一名次表，保证幂等可回放。
 * 留痕字段仅记录最近一次输入输出，供统计读取，不参与下一次排序。
 */
class RedpasteWeightHost {

    /** 最近一次密封结果；无记录时为 null。 */
    private var lastResult: WeightResult? = null

    /** 事件留痕序列：按发生顺序追加。 */
    private val events = mutableListOf<WeightEvent>()

    /**
     * 主入口：校验 → 归一化 → 合成 → 排序截断 → 密封返回。
     * 任何越界都返回 Rejected，不抛异常；工时归一化在零工时批次上有除零保护。
     */
    fun rank(items: List<WeightItem>, topK: Int, scheme: WeightScheme): WeightResult {
        events.add(WeightEvent.BatchSet(items, scheme))
        events.add(WeightEvent.RankRequested)

        val issue = validate(items, topK)
        val result = if (issue != null) {
            WeightResult.Rejected(issue.code, issue.message)
        } else {
            val maxHours = maxHours(items)
            val ranked = items.map { entryOf(it, maxHours, scheme) }
                .sortedWith(compareByDescending<RankedEntry> { it.score }.thenBy { it.id })
                .take(topK.coerceAtMost(items.size))
                .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
            WeightResult.Ranked(ranked, scheme, ranked.size)
        }

        lastResult = result
        events.add(WeightEvent.ResultEmitted(result))
        return result
    }

    /** 读取最近一次结果；空态由调用方按密封态判断。 */
    fun lastResult(): WeightResult? = lastResult

    /** 读取事件序列的快照副本，避免外部改写内部留痕。 */
    fun eventHistory(): List<WeightEvent> = events.toList()

    /** 便捷判真：排序态才算比选落地。 */
    fun isRanked(result: WeightResult): Boolean = result is WeightResult.Ranked

    /**
     * 理论满分：两段权重之和恒为 1，均衡与省工同时取满时总分到此线。
     * 适用条件：供看板把条目总分折算成满分比例，不参与名次合成。
     */
    fun scoreCeiling(scheme: WeightScheme): Double = scheme.wBalance + scheme.wTime

    /** 取名次表头名；空表返回 null，由调用方判空，不替调用方造占位条目。 */
    fun top1(entries: List<RankedEntry>): RankedEntry? = entries.firstOrNull()

    /** 方案人话名：供描述串直接引用，避免外部再拼枚举名。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 可选方案数：供界面枚举下拉，避免把方案个数硬编码到调用方。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /**
     * 校验顺序：先查 TopK，再查空批，再查重名，最后逐条查字段。
     * 为什么 TopK 最先：名次上限不合法时整批排序无意义，无需再逐条展开。
     */
    private fun validate(items: List<WeightItem>, topK: Int): ValidationIssue? {
        if (topK < WEIGHT_TOPK_MIN) {
            return ValidationIssue(WeightErrorCode.TOPK_INVALID, "TopK 至少取一名")
        }
        if (items.isEmpty()) {
            return ValidationIssue(WeightErrorCode.ITEM_EMPTY, "比选批次为空，无条目可排")
        }
        val ids = items.map { it.id }
        if (ids.toSet().size != ids.size) {
            return ValidationIssue(WeightErrorCode.ID_DUPLICATE, "存在重复印品标识，名次无法对账")
        }
        for (item in items) {
            val fieldIssue = validateItem(item)
            if (fieldIssue != null) return fieldIssue
        }
        return null
    }

    /** 条目字段校验：均衡度先查 NaN 再查区间，工时先查 NaN 再查正负与超界。 */
    private fun validateItem(item: WeightItem): ValidationIssue? {
        if (item.balance.isNaN()) {
            return ValidationIssue(WeightErrorCode.BALANCE_NAN, "条目 ${item.id} 均衡度为 NaN")
        }
        if (item.balance < WEIGHT_BALANCE_MIN || item.balance > WEIGHT_BALANCE_MAX) {
            return ValidationIssue(WeightErrorCode.BALANCE_OUT_OF_RANGE, "条目 ${item.id} 均衡度须在 0 至 1")
        }
        if (item.hours.isNaN()) {
            return ValidationIssue(WeightErrorCode.HOURS_NAN, "条目 ${item.id} 工时为 NaN")
        }
        if (item.hours < WEIGHT_HOURS_MIN) {
            return ValidationIssue(WeightErrorCode.HOURS_NEGATIVE, "条目 ${item.id} 工时为负")
        }
        if (item.hours > WEIGHT_HOURS_MAX) {
            return ValidationIssue(WeightErrorCode.HOURS_OVERSIZE, "条目 ${item.id} 工时超返工口径上限")
        }
        return null
    }

    /** 校验问题内部载体：code 与 message 成对，解包后直接进 Rejected。 */
    private data class ValidationIssue(val code: WeightErrorCode, val message: String)

    /** 批次工时最大值；零工时批次返回 0，归一化时按全等处理，避免除零。 */
    private fun maxHours(items: List<WeightItem>): Double {
        var max = WEIGHT_HOURS_MIN
        for (item in items) {
            if (item.hours > max) max = item.hours
        }
        return max
    }

    /**
     * 单条合成：均衡段直接取权重乘均衡度；工时段取权重乘省工率（1 减归一化工时）。
     * 归一化工时 = 本条工时 / 批次最大工时；最大工时为 0 时省工率记 1，视为同档省工。
     */
    private fun entryOf(item: WeightItem, maxHours: Double, scheme: WeightScheme): RankedEntry {
        val normHours = if (maxHours > 0.0) item.hours / maxHours else 0.0
        val balancePart = scheme.wBalance * item.balance
        val timePart = scheme.wTime * (1.0 - normHours)
        val score = balancePart + timePart
        val contribution = contributionOf(balancePart, timePart, score)
        return RankedEntry(
            id = item.id,
            score = score,
            balancePart = balancePart,
            timePart = timePart,
            contribution = contribution,
            rank = 0
        )
    }

    /**
     * 段占比分解：两段贡献各除以总分；总分退化为 0 时两段各记 0，不做对半摊派。
     * 为什么不摊派：零分条目本就是两段皆弱，对半占比会虚增任一段的功劳。
     */
    private fun contributionOf(balancePart: Double, timePart: Double, score: Double): Contribution {
        if (score <= 0.0) {
            return Contribution(0.0, 0.0)
        }
        return Contribution(
            balanceShare = balancePart / score,
            timeShare = timePart / score
        )
    }

    /** 名次表人话描述：按名次列出 id、总分与两段占比，数值沿用条目对象。 */
    fun describe(entries: List<RankedEntry>): String {
        return entries.joinToString("｜") { entry ->
            "#${entry.rank} ${entry.id} 分${trim(entry.score)} " +
                "(匀${trim(entry.contribution.balanceShare)}/工${trim(entry.contribution.timeShare)})"
        }
    }

    /** 小数修剪：保留两位显示，避免描述串挂着一长串浮点尾数。 */
    private fun trim(value: Double): String {
        val scaled = Math.round(value * 100.0) / 100.0
        return scaled.toString()
    }
}
