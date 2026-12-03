package io.legado.app.core.text.layout.tree

/**
 * 一次展开决策：折叠格里能放下的前 N 个子节点与放不下的残余。
 *
 * @property parentOrdinal 被点开的折叠父格序号。
 * @property shown 本次放下的子节点序号（前 N 个）。
 * @property hidden 本次放不下、仍折叠的子节点序号。
 * @property partial 还有残余未展开；全部放下为 false。
 */
data class ExpandDecision(
    val parentOrdinal: Int,
    val shown: List<Int>,
    val hidden: List<Int>,
    val partial: Boolean,
)

/**
 * 折叠格 → 代表的子节点集合；点击展开时按子节点数 × 每格像素判断放不放得下。
 *
 * 为什么展开集合只存序号：折叠格与子节点在同一张扁平表上，序号即可回查条目；
 * 不复制节点，避免两套树不同步。
 */
class ExpandMap private constructor(
    private val groups: Map<Int, List<Int>>,
    private val cellPx: Int,
) {
    private val decisions = mutableListOf<ExpandDecision>()

    /** 折叠格代表的子节点序号；非折叠格返回空表。 */
    fun foldedChildrenOf(parentOrdinal: Int): List<Int> = groups[parentOrdinal].orEmpty()

    /** 已归集出子节点集合的折叠父格数。 */
    val foldedCellCount: Int get() = groups.size

    /** 历次展开决策里标 partial 的次数。 */
    val partialCount: Int get() = decisions.count { it.partial }

    /**
     * 点开折叠格：剩余高度够就全展，不够只放前 N 个并标 partial。
     * 容量 = 剩余高度 / 每格像素；每格像素 ≥1，容量不为负。
     */
    fun expand(parentOrdinal: Int, remainingHeight: Int): ExpandDecision {
        val children = foldedChildrenOf(parentOrdinal)
        val perCell = cellPx.coerceAtLeast(1)
        val capacity = (remainingHeight / perCell).coerceAtLeast(0)
        val partial = children.size > capacity
        val shown = children.take(capacity)
        val hidden = children.drop(shown.size)
        val decision = ExpandDecision(parentOrdinal, shown, hidden, partial)
        decisions.add(decision)
        return decision
    }

    companion object {
        /** 由压缩方案归集折叠节到其父格；空方案给空映射。 */
        fun build(plan: CompressResult): ExpandMap {
            val byParent = mutableMapOf<Int, MutableList<Int>>()
            plan.cells.forEach { cell ->
                if (cell.folded) {
                    val parent = cell.entry.parentOrdinal ?: return@forEach
                    byParent.getOrPut(parent) { mutableListOf() }.add(cell.entry.ordinal)
                }
            }
            return ExpandMap(byParent.mapValues { it.value.toList() }, plan.cellPx)
        }
    }
}
