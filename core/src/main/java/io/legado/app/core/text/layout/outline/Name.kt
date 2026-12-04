package io.legado.app.core.text.layout.outline

/**
 * 同名消歧索引：按 title 建表，同名节点各自附路径——同名靠路径区分，不靠名字。
 *
 * 为什么同名条目必须带路径：一本大书各卷都有「序」「跋」，只比标题无法判断点进哪一卷；
 * 路径链（卷→篇→章）才是同名节点的唯一区分依据。
 */
object OutlineName {

    /**
     * 索引条目：一个节点在同名组里的定位信息。
     *
     * @property pathIds 根到本节点的 id 链；唯一标题为空表（无需路径区分）。
     * @property flags UNIQUE / DUPLICATE_TITLE / SAME_PARENT_DUP。
     */
    data class Entry(
        val nodeId: String,
        val title: String,
        val parentId: String?,
        val pathIds: List<String>,
        val flags: Set<OutlineFlag>,
    )

    /**
     * 消歧索引结果。
     *
     * @property groups title → 条目列表；唯一标题组内只有一条。
     * @property duplicateGroups 同名（多于一个）标题组数。
     * @property uniqueCount 唯一标题条目数。
     * @property sameParentDupCount 同父同名条目数；属数据错，必报。
     * @property flags 本趟出现过的痕迹（OVER_CAP）。
     */
    data class Result(
        val groups: Map<String, List<Entry>>,
        val duplicateGroups: Int,
        val uniqueCount: Int,
        val sameParentDupCount: Int,
        val flags: Set<OutlineFlag>,
    )

    /**
     * 建同名索引。
     *
     * @param cap 条目数上限（默认 50000）；超出标 [OutlineFlag.OVER_CAP]，但仍建完，不截断索引。
     */
    fun nameIndex(tree: OutlineBuild.Result, cap: Int = 50000): Result {
        val all = tree.byId.values.toList()
        val overCap = all.size > cap
        val grouped = all.groupBy { it.title }

        val groups = LinkedHashMap<String, List<Entry>>()
        var duplicateGroups = 0
        var uniqueCount = 0
        var sameParentDupCount = 0
        val allFlags = mutableSetOf<OutlineFlag>()
        if (overCap) allFlags.add(OutlineFlag.OVER_CAP)

        for ((title, nodes) in grouped) {
            if (nodes.size == 1) {
                val node = nodes.first()
                groups[title] = listOf(
                    Entry(node.nodeId, title, node.parentId, emptyList(), setOf(OutlineFlag.UNIQUE)),
                )
                uniqueCount++
                continue
            }

            duplicateGroups++
            // 同父同名：同一 parentId 下出现 ≥2 个同名节点即数据错；相关节点逐条标记。
            val sameParentIds = nodes
                .groupBy { it.parentId }
                .filterValues { it.size >= 2 }
                .values.flatten()
                .map { it.nodeId }
                .toSet()
            if (sameParentIds.isNotEmpty()) sameParentDupCount += sameParentIds.size

            val entries = nodes.map { node ->
                val pathIds = OutlinePath.path(tree, node.nodeId)?.ids.orEmpty()
                val flags = mutableSetOf(OutlineFlag.DUPLICATE_TITLE)
                if (node.nodeId in sameParentIds) flags.add(OutlineFlag.SAME_PARENT_DUP)
                Entry(node.nodeId, title, node.parentId, pathIds, flags.toSet())
            }
            groups[title] = entries
        }

        return Result(groups, duplicateGroups, uniqueCount, sameParentDupCount, allFlags.toSet())
    }
}
