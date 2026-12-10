package io.legado.app.core.host.pavilionstep

/**
 * 意境阶汇总统计：一批落阶结果的阶次分布、主导阶次、平均递进权重、走向计数与边界对照。
 * 空列表与全非法列表都返回全零确定对象，不抛异常、不返回 null。
 */
data class StepDistribution(
    val counts: Map<StepRank, Int>,
    val validCount: Int,
    val invalidCount: Int
) {
    /** 某阶命中条数，未命中返回 0。 */
    fun countOf(rank: StepRank): Int = counts[rank] ?: 0

    /** 总条数：有效加无效。 */
    val totalCount: Int
        get() = validCount + invalidCount
}

/** 走向计数：升阶、降阶、同阶各多少步，按相邻结果成对计算。 */
data class StepMoveTally(
    val up: Int,
    val down: Int,
    val flat: Int,
    val pairs: Int
)

/** 边界对照行：供界面或报告逐阶展示区间口径。 */
data class StepBoundaryRow(
    val rank: StepRank,
    val rangeText: String,
    val low: Double,
    val high: Double,
    val inclusiveHigh: Boolean,
    val descriptor: String
)

/** 汇总门面：纯函数，同一份输入重复调用结果一致。 */
class StepStats {

    /**
     * 统计阶次分布。
     * 为什么非法结果不计入任何阶：非法 score 没有阶归属，硬塞进某阶会污染主导阶判定。
     * 适用条件：列表可为空；元素可为非法结果。
     */
    fun distribute(results: List<StepResult>): StepDistribution {
        val acc = HashMap<StepRank, Int>()
        var invalid = 0
        for (r in results) {
            val rank = r.rank
            if (r.isOk && rank != null) {
                acc[rank] = (acc[rank] ?: 0) + 1
            } else {
                invalid += 1
            }
        }
        return StepDistribution(acc.toMap(), results.size - invalid, invalid)
    }

    /**
     * 求主导阶次：命中最多的一阶；并列时按枚举递进顺序取靠前一阶，保证结果确定。
     * 全空或全非法返回 null，由调用方决定提示口径；这里不伪造一个阶次。
     */
    fun dominant(results: List<StepResult>): StepRank? {
        val dist = distribute(results)
        if (dist.validCount == 0) {
            return null
        }
        return StepRank.values().maxByOrNull { dist.countOf(it) }
    }

    /**
     * 平均递进权重：有效结果的权重均值，反映样本整体处于意境递进的哪一段。
     * 适用条件：无有效结果返回 0；权重与阶序一致，均值可横向比较。
     */
    fun averageWeight(results: List<StepResult>): Double {
        val valid = results.filter { it.isOk && it.rank != null }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.map { it.rank!!.weight }.average()
    }

    /**
     * 走向计数：按列表顺序相邻成对比较，统计升、降、同阶步数。
     * 为什么成对比较：意境游线是有顺序的序列，单看分布看不出进退；成对走向才反映游线节奏。
     */
    fun moveTally(results: List<StepResult>, host: StepHost): StepMoveTally {
        var up = 0
        var down = 0
        var flat = 0
        var pairs = 0
        for (i in 0 until results.size - 1) {
            val move = host.moveBetween(results[i], results[i + 1])
            pairs += 1
            when (move) {
                StepMove.UP -> up += 1
                StepMove.DOWN -> down += 1
                StepMove.FLAT -> flat += 1
            }
        }
        return StepMoveTally(up, down, flat, pairs)
    }

    /** 有效结果的阶序序列：保持原顺序，非法结果跳过；供界面画阶次曲线。 */
    fun rankSequence(results: List<StepResult>): List<StepRank> {
        return results.filter { it.isOk && it.rank != null }.map { it.rank!! }
    }

    /** 五阶边界对照表：顺序与枚举一致，等值归属口径在 rangeText 里体现。 */
    fun boundaryTable(): List<StepBoundaryRow> {
        return StepRank.values().map {
            StepBoundaryRow(it, it.rangeText, it.low, it.high, it.inclusiveHigh, it.descriptor)
        }
    }

    /**
     * 分布是否覆盖全部五阶：用于判断样本是否足以支撑阶次对比。
     * 适用条件：界面层据此决定是否展示完整阶次曲线；空样本返回 false。
     */
    fun coversAllRanks(results: List<StepResult>): Boolean {
        val dist = distribute(results)
        return StepRank.values().all { dist.countOf(it) > 0 }
    }

    /** 有效结果条数：分布口径外的便捷取值，供界面直接展示样本量。 */
    fun validCount(results: List<StepResult>): Int = distribute(results).validCount

    /** 非法结果占比：非法条数 / 总条数；空列表记 0，避免除零。 */
    fun invalidRate(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return distribute(results).invalidCount.toDouble() / results.size
    }

    /** 五阶区间跨度表：含每阶中点，供刻度轴与报告标注。 */
    fun spans(host: StepHost): List<StepSpan> {
        return StepRank.values().map {
            StepSpan(it, it.low, it.high, host.midpoint(it))
        }
    }

    /**
     * 分布是否均衡：各命中阶次的条数极差不超过 1。
     * 适用条件：样本未覆盖全五阶时返回 false，避免把稀疏样本误判成均衡；空样本亦 false。
     */
    fun isBalanced(results: List<StepResult>): Boolean {
        val dist = distribute(results)
        if (!coversAllRanks(results)) {
            return false
        }
        val counts = StepRank.values().map { dist.countOf(it) }
        return (counts.maxOrNull() ?: 0) - (counts.minOrNull() ?: 0) <= 1
    }
}
