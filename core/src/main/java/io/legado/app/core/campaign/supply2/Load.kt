package io.legado.app.core.campaign.supply2

/**
 * 载重分配结果快照。
 *
 * @param allocations 各节点分到的载重；与需求表等长
 * @param capped 各节点是否超载（按需求比分得的载重超过自身需求，已压到需求上限）
 * @param equalSplit 是否走总需为 0 的均分兜底
 */
data class LoadOutcome(
    val allocations: List<Double>,
    val capped: List<Boolean>,
    val equalSplit: Boolean,
)

/**
 * 载重分配器：按需求比加权重分总载重。
 *
 * 口径与兜底：
 * - 总需求 >0：各节点份额 = 总载重 × 需求 / 总需求；份额超过自身需求时压到需求值，
 *   标 capped；压下的余量本层不再二次摊派（归后续调度层决定回流）。
 * - 总需求为 0：退均分，总载重按节点数平分；节点表为空返全空结果。
 * - 负需求按 0 计，避免负权把份额顶成负载重。
 */
object Load {

    /**
     * 分配载重。
     *
     * @param demands 各节点需求表
     * @param capacity 可分配总载重；负数按 0 计
     */
    fun allocate(demands: List<Double>, capacity: Double): LoadOutcome {
        val n = demands.size
        if (n == 0) return LoadOutcome(emptyList(), emptyList(), equalSplit = false)
        val total = demands.fold(0.0) { acc, d -> acc + if (d > 0.0) d else 0.0 }
        val cap = if (capacity > 0.0) capacity else 0.0
        if (total == 0.0) {
            val each = cap / n
            return LoadOutcome(List(n) { each }, List(n) { false }, equalSplit = true)
        }
        val alloc = ArrayList<Double>(n)
        val capped = ArrayList<Boolean>(n)
        for (d in demands) {
            val need = if (d > 0.0) d else 0.0
            val fair = cap * need / total
            val over = fair > need
            alloc.add(if (over) need else fair)
            capped.add(over)
        }
        return LoadOutcome(alloc, capped, equalSplit = false)
    }
}
