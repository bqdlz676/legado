package io.legado.app.core.a2.tagtree2

/**
 * 标签树画像只读快照：规模、层级与三项边界计数、平均子节点数。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param nodeCount 入树节点总数
 * @param levelCount 树深（根节点记第 1 层）；空树为 0
 * @param cyclicCount 成环断链节点数
 * @param negSumCount 汇总为负被钳 0 的节点数
 * @param invalidCount 名为空白的节点数
 * @param avgChildren 平均直接子节点数 = 子节点总数 / 节点总数；空树为 0
 */
data class TagTreeStats(
    val nodeCount: Int,
    val levelCount: Int,
    val cyclicCount: Int,
    val negSumCount: Int,
    val invalidCount: Int,
    val avgChildren: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: TagTreeStats = TagTreeStats(0, 0, 0, 0, 0, 0.0)

        /**
         * 标签树画像装配器：从挂接结果与汇总结果各取一口径，拼成一张对账快照。
         *
         * 计数来源刻意分开：cyclic/invalid 来自挂接层，negSum 来自汇总层；本层不重判
         * 规则，只做归拢，避免同一标记在两层各算一遍出现口径漂移。
         */

        /**
         * 由挂接结果 [link] 与汇总结果 [rollup] 生成画像。
         *
         * 树深与直接子节点总数在挂接树上现场遍历；汇总结果只提供 negSum 计数。
         */
        fun build(link: LinkResult, rollup: RollupResult): TagTreeStats {
            if (link.nodeCount == 0) return TagTreeStats.Empty

            var maxLevel = 0
            var directChildren = 0

            fun walk(node: TagNode, level: Int) {
                if (level > maxLevel) maxLevel = level
                directChildren += node.children.size
                node.children.forEach { walk(it, level + 1) }
            }
            link.roots.forEach { walk(it, 1) }

            val avg = if (link.nodeCount == 0) 0.0 else directChildren.toDouble() / link.nodeCount
            return TagTreeStats(
                nodeCount = link.nodeCount,
                levelCount = maxLevel,
                cyclicCount = link.cyclicCount,
                negSumCount = rollup.negSumCount,
                invalidCount = link.invalidCount,
                avgChildren = avg,
            )
        }
    }
}

