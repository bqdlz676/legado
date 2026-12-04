package io.legado.app.core.a2.tagtree2

/**
 * 汇总后的子树节点快照：本节点为根的子树计数与权重。
 *
 * @param id 对应原节点标识，便于上层对账回源
 * @param subtreeCount 子树内节点总数（含本节点）
 * @param subtreeWeight 子树权重合计；出现负值时钳 0 并标 [negSum]
 * @param negSum 汇总权重为负：脏权重或对冲超扣所致，钳 0 不把负值传给父链
 * @param children 汇总后的同级子节点，次序与原树一致
 */
data class RollupNode(
    val id: String,
    val subtreeCount: Int,
    val subtreeWeight: Double,
    val negSum: Boolean,
    val children: List<RollupNode> = emptyList(),
)

/**
 * 汇总结果：根清单 + 子树总数 + 负值节点计数 + 全树权重合计。
 *
 * @param roots 汇总后的根节点清单
 * @param nodeCount 参与汇总的节点总数
 * @param negSumCount 汇总为负被钳 0 的节点数
 * @param totalWeight 全树钳制后的权重合计
 */
data class RollupResult(
    val roots: List<RollupNode>,
    val nodeCount: Int,
    val negSumCount: Int,
    val totalWeight: Double,
)

/**
 * 向上汇总器：子节点计数与权重累加到父节点。
 *
 * 为什么汇总只读原树快照：汇总过程不回写原节点，同一份原树可以按不同口径
 * 重复汇总（比如换权重系数），互不污染；钳制只发生在汇总帧内。
 */
object Rollup {

    /**
     * 对 [roots] 整棵树做自底向上汇总。
     *
     * 口径：
     * 1. 子树计数 = 1 + 各子节点子树计数之和；
     * 2. 原始权重 = 自身权重 + 各子节点钳制后子树权重之和；
     * 3. 原始权重 < 0 → 标 negSum，钳为 0，负值不再向上传导；
     * 4. 空子树计数为 0、权重为 0，不标 negSum。
     */
    fun rollup(roots: List<TagNode>): RollupResult {
        var negSumCount = 0L
        var nodeCount = 0L

        fun walk(node: TagNode): RollupNode {
            nodeCount++
            val childRollups = node.children.map(::walk)
            val childCount = childRollups.sumOf { it.subtreeCount }
            val childWeight = childRollups.sumOf { it.subtreeWeight }
            val rawWeight = node.weight + childWeight
            val negSum = rawWeight < 0.0
            if (negSum) negSumCount++
            return RollupNode(
                id = node.id,
                subtreeCount = 1 + childCount,
                subtreeWeight = if (negSum) 0.0 else rawWeight,
                negSum = negSum,
                children = childRollups,
            )
        }

        val rolled = roots.map(::walk)
        return RollupResult(
            roots = rolled,
            nodeCount = nodeCount.toInt(),
            negSumCount = negSumCount.toInt(),
            totalWeight = rolled.sumOf { it.subtreeWeight },
        )
    }
}
