package io.legado.app.core.typeset.punct

/**
 * 一条待分配的挤压提案：[index] 回指行内位置，[amount] 为期望回收宽度，
 * [priority] 越大越优先保留；同优先级按原始下标升序。
 */
data class SqueezeProposal(
    val index: Int,
    val amount: Float,
    val priority: Int,
)

/**
 * 预算分配回执：[kept] 与提案同序，[dropped] 为被削到 0 的件数，
 * [capped] 表示提案总量超出预算、发生过削减。
 */
data class BudgetResult(
    val kept: List<Float>,
    val totalAllocated: Float,
    val dropped: Int,
    val capped: Boolean,
)

/**
 * 一行内挤压总量上限：超限时按优先级从低到高削减，低优先级先压到 0，
 * 仍不够再按比例占用；单位与提案宽度同口径，本层不做 px / sp 换算。
 */
object PunctBudget {

    /** 默认挤压总量占行宽的比例上限。 */
    const val DEFAULT_MAX_RATIO: Float = 0.25f

    /** 一行可回收的总宽度预算；行宽非正时回落 0。 */
    fun budgetFor(lineWidth: Float, maxRatio: Float = DEFAULT_MAX_RATIO): Float {
        if (lineWidth <= 0f) return 0f
        val ratio = maxRatio.coerceIn(0f, 1f)
        return lineWidth * ratio
    }

    /**
     * 按优先级分配预算：高优先级先足额保留；预算耗尽后低优先级提案置 0。
     * 提案金额为负按 0 计；空提案返回空回执。
     */
    fun allocate(
        proposals: List<SqueezeProposal>,
        lineWidth: Float,
        maxRatio: Float = DEFAULT_MAX_RATIO,
    ): BudgetResult {
        val kept = FloatArray(proposals.size)
        val totalProposed = proposals.sumOf { it.amount.coerceAtLeast(0f).toDouble() }.toFloat()
        var remaining = budgetFor(lineWidth, maxRatio)
        var dropped = 0

        val order = proposals.indices.sortedWith(
            compareByDescending<Int> { proposals[it].priority }.thenBy { it },
        )

        for (i in order) {
            val wanted = proposals[i].amount.coerceAtLeast(0f)
            if (remaining <= 0f) {
                kept[i] = 0f
                if (wanted > 0f) dropped++
                continue
            }
            val granted = wanted.coerceAtMost(remaining)
            kept[i] = granted
            remaining -= granted
            if (granted < wanted) dropped++
        }

        val totalAllocated = kept.sum()
        return BudgetResult(
            kept = kept.toList(),
            totalAllocated = totalAllocated,
            dropped = dropped,
            capped = totalProposed > totalAllocated + 1e-6f,
        )
    }
}
