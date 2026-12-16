package io.legado.app.core.text.layout.outline

/**
 * 层级树只读统计快照：节点规模、层级分布、各标记位次数、同名组数与平均分支数。
 *
 * 为什么是只读快照：统计只服务目录展开与验收对账，不回写树；可变表会诱导上层把
 * 统计结果当缓存写回建树结果，造成两处口径漂移。
 */
data class OutlineStats(
    val nodeCount: Int,
    val maxDepth: Int,
    val rootCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val noChapterCount: Int,
    val orphanNodeCount: Int,
    val cycleBrokenCount: Int,
    val emptyCount: Int,
    val missCount: Int,
    val tooDeepCount: Int,
    val rootPathCount: Int,
    val duplicateTitleCount: Int,
    val uniqueCount: Int,
    val sameParentDupCount: Int,
    val overCapCount: Int,
    val duplicateGroups: Int,
    val avgBranches: Double,
) {
    companion object {

        /**
         * 汇总建树、消歧与寻路痕迹。
         *
         * @param pathResults 本趟解析过的路径结果；TOO_DEEP / ROOT_PATH 从这里计数。
         * @param missCount 寻路返回 null（nodeId 不存在）的次数；null 结果无法自带标记，
         *   由调用方累计后传入。
         */
        fun summarize(
            build: OutlineBuild.Result,
            name: OutlineName.Result,
            pathResults: List<OutlinePath.Result> = emptyList(),
            missCount: Int = 0,
        ): OutlineStats {
            val nodes = build.byId.values.toList()
            fun countFlag(flag: OutlineFlag) = nodes.count { flag in it.flags }

            val internalNodes = nodes.filter { it.children.isNotEmpty() }
            val totalChildren = internalNodes.sumOf { it.children.size }
            // 平均分支数：有子节点的父节点平均直接子节点数；无父节点时为 0，不除零。
            val avgBranches = if (internalNodes.isEmpty()) {
                0.0
            } else {
                totalChildren.toDouble() / internalNodes.size
            }

            return OutlineStats(
                nodeCount = nodes.size,
                maxDepth = nodes.maxOfOrNull { it.depth } ?: 0,
                rootCount = build.roots.size,
                invalidCount = build.rejected.size,
                assumedCount = countFlag(OutlineFlag.ASSUMED),
                noChapterCount = countFlag(OutlineFlag.NO_CHAPTER),
                orphanNodeCount = countFlag(OutlineFlag.ORPHAN_NODE),
                cycleBrokenCount = countFlag(OutlineFlag.CYCLE_BROKEN),
                emptyCount = if (OutlineFlag.EMPTY in build.flags) 1 else 0,
                missCount = missCount,
                tooDeepCount = pathResults.count { OutlineFlag.TOO_DEEP in it.flags },
                rootPathCount = pathResults.count { OutlineFlag.ROOT_PATH in it.flags },
                duplicateTitleCount = name.groups.values.flatten()
                    .count { OutlineFlag.DUPLICATE_TITLE in it.flags },
                uniqueCount = name.uniqueCount,
                sameParentDupCount = name.sameParentDupCount,
                overCapCount = if (OutlineFlag.OVER_CAP in name.flags) 1 else 0,
                duplicateGroups = name.duplicateGroups,
                avgBranches = avgBranches,
            )
        }
    }
}
