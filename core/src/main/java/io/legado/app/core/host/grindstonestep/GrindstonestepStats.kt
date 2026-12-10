package io.legado.app.core.host.grindstonestep

// 落阶批次统计主机：非法条目计入 invalidCount，不参与阶序均值与分布。
object GrindstonestepStats {

    // 过渡走向拆分：deepToLight 为由深转浅次数，lightToDeep 为由浅转深次数。
    data class TransitionSplit(val deepToLight: Int, val lightToDeep: Int)

    // 汇总结果：空批次各量记零值与空串，不返 null。
    data class StepSummary(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val countByLabel: Map<String, Int>,
        val darkestLabel: String,
        val lightestLabel: String,
        val avgOrder: Double,
        val mostFrequentLabel: String,
        val transitionCount: Int,
        val deepToLight: Int,
        val lightToDeep: Int,
        val shareByLabel: Map<String, Double>
    )

    // 相邻过渡拆分：逐条比对顺序表中相邻两条合法落阶，按走向分桶。
    // 为什么只看相邻：长卷墨色从深到浅是连续走笔，相邻阶跳动最能反映用墨节奏。
    private fun splitTransitions(valid: List<StepOutcome>): TransitionSplit {
        var deepToLight = 0
        var lightToDeep = 0
        for (i in 1 until valid.size) {
            val prev = valid[i - 1].step
            val curr = valid[i].step
            if (prev == null || curr == null || prev.order == curr.order) continue
            if (curr.order > prev.order) deepToLight += 1 else lightToDeep += 1
        }
        return TransitionSplit(deepToLight, lightToDeep)
    }

    // 阶别占比：各阶条数除以合法总数；空批次占比表为空。
    private fun shareOf(counts: Map<String, Int>, validCount: Int): Map<String, Double> {
        if (validCount == 0) return emptyMap()
        return counts.mapValues { it.value.toDouble() / validCount }
    }

    // 汇总入口：过滤合法条目后求分布、深浅端点、平均阶序与过渡拆分。
    fun summarize(outcomes: List<StepOutcome>): StepSummary {
        val valid = outcomes.filter { it.ok && it.step != null }
        val total = outcomes.size
        val invalid = total - valid.size
        if (valid.isEmpty()) {
            return StepSummary(0, 0, invalid, emptyMap(), "未定阶", "未定阶", 0.0, "未定阶", 0, 0, 0, emptyMap())
        }
        val steps = valid.mapNotNull { it.step }
        val counts = steps.groupingBy { it.label }.eachCount()
        val darkest = steps.minByOrNull { it.order }?.label ?: "未定阶"
        val lightest = steps.maxByOrNull { it.order }?.label ?: "未定阶"
        val avgOrder = steps.map { it.order }.average()
        val mostFrequent = counts.maxByOrNull { it.value }?.key ?: "未定阶"
        val split = splitTransitions(valid)
        return StepSummary(
            total,
            valid.size,
            invalid,
            counts,
            darkest,
            lightest,
            avgOrder,
            mostFrequent,
            split.deepToLight + split.lightToDeep,
            split.deepToLight,
            split.lightToDeep,
            shareOf(counts, valid.size)
        )
    }

    // 单阶条数：按 label 查；未出现记 0。供清单行内标注本卷该阶次数。
    fun countOf(outcomes: List<StepOutcome>, label: String): Int {
        return summarize(outcomes).countByLabel[label] ?: 0
    }

    // 深浅跨度：最深阶与最浅阶序号之差；空批次或单阶记 0。
    fun orderSpread(outcomes: List<StepOutcome>): Int {
        val orders = outcomes.filter { it.ok && it.step != null }.mapNotNull { it.step }.map { it.order }
        if (orders.isEmpty()) return 0
        return (orders.maxOrNull() ?: 0) - (orders.minOrNull() ?: 0)
    }

    // 过渡走向拆分入口：供报表区分由浓转淡与蘸墨回深的次数。
    fun transitionSplit(outcomes: List<StepOutcome>): TransitionSplit {
        val valid = outcomes.filter { it.ok && it.step != null }
        return splitTransitions(valid)
    }

    // 合法率：合法条目占比；空批次记 0，避免除零。
    fun validRatio(outcomes: List<StepOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return summarize(outcomes).validCount.toDouble() / outcomes.size
    }

    // 是否全卷同阶：合法条目只有一种阶别时记真；供判断是否为单色墨稿。
    fun isSingleStep(outcomes: List<StepOutcome>): Boolean {
        val summary = summarize(outcomes)
        return summary.validCount > 0 && summary.countByLabel.size == 1
    }

    // 由深转浅是否为主走向：深转浅次数不少于浅转深时记真；空批次记假。
    fun deepToLightDominant(outcomes: List<StepOutcome>): Boolean {
        val split = transitionSplit(outcomes)
        return split.deepToLight >= split.lightToDeep && split.deepToLight + split.lightToDeep > 0
    }

    // 最高频阶占比：最常出现阶别条数除以合法总数；空批次记 0。
    fun topLabelShare(outcomes: List<StepOutcome>): Double {
        val summary = summarize(outcomes)
        if (summary.validCount == 0) return 0.0
        val topCount = summary.countByLabel[summary.mostFrequentLabel] ?: 0
        return topCount.toDouble() / summary.validCount
    }

    // 中位阶序：合法条目序号排序后取中位；空批次记 0。
    fun medianOrder(outcomes: List<StepOutcome>): Double {
        val orders = outcomes.filter { it.ok && it.step != null }.mapNotNull { it.step }.map { it.order }.sorted()
        if (orders.isEmpty()) return 0.0
        val mid = orders.size / 2
        return if (orders.size % 2 == 1) orders[mid].toDouble() else (orders[mid - 1] + orders[mid]) / 2.0
    }

    // 两批次深浅对比：平均阶序小者更深；返回 1 / 0 / -1，与排序口径一致。
    fun compareByDepth(left: List<StepOutcome>, right: List<StepOutcome>): Int {
        val l = summarize(left).avgOrder
        val r = summarize(right).avgOrder
        return when {
            l < r -> 1
            l > r -> -1
            else -> 0
        }
    }
}
