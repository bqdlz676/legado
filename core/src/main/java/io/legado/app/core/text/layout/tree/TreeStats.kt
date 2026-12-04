package io.legado.app.core.text.layout.tree

/**
 * 层级树与压缩展开快照统计：节点数、各级计数、四类标记次数、折叠格数。
 *
 * @property nodeCount 扁平条目总数。
 * @property byLevel 钳制后各级别条目数（键 1 卷 / 2 章 / 3 节）。
 * @property clampedCount 级别越界被钳制的条目数。
 * @property denseCount 压缩方案进入过密态的次数（0 或 1）。
 * @property foldedCount 被折进父格的节条目数。
 * @property partialCount 展开时只放下前 N 个的决策次数。
 * @property foldedCellCount 归集出子集合的折叠父格数。
 */
data class TreeStats(
    val nodeCount: Int,
    val byLevel: Map<Int, Int>,
    val clampedCount: Int,
    val denseCount: Int,
    val foldedCount: Int,
    val partialCount: Int,
    val foldedCellCount: Int,
) {

    companion object {

        /** 汇总扁平表、压缩方案与展开映射；空树全零，不抛空指针。 */
        fun summarize(entries: List<FlatEntry>, plan: CompressResult, expand: ExpandMap): TreeStats {
            if (entries.isEmpty()) {
                return TreeStats(0, emptyMap(), 0, 0, 0, 0, 0)
            }
            val byLevel = entries.groupingBy { it.path.last() }.eachCount()
            return TreeStats(
                nodeCount = entries.size,
                byLevel = byLevel,
                clampedCount = entries.count { it.clamped },
                denseCount = if (plan.dense) 1 else 0,
                foldedCount = plan.foldedCount,
                partialCount = expand.partialCount,
                foldedCellCount = expand.foldedCellCount,
            )
        }
    }
}

