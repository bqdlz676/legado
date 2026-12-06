package io.legado.app.core.text.layout.outline

/**
 * 卷—篇—章层级树建树：按 parentId 挂接，孤儿提升根、成环断环提升根，同父保持输入顺序。
 *
 * 为什么先全量落登记表再解析父子：目录解析侧子条目可能先于父条目到达；若边到边挂，
 * 父尚未登记会被误判孤儿，整枝被错误提升。两阶段（登记 → 解析链）避免这类假孤儿。
 */
object OutlineBuild {

    /**
     * 建树结果。
     *
     * @property roots 提升后的全部根节点，按输入顺序。
     * @property byId 节点 id → 节点，供寻路与消歧直取。
     * @property rejected 被判 invalid 跳过、未进树的输入条目。
     * @property flags 本趟建树出现过的全部标记位（含 EMPTY）。
     */
    data class Result(
        val roots: List<OutlineNode>,
        val byId: Map<String, OutlineNode>,
        val rejected: List<OutlineInput>,
        val flags: Set<OutlineFlag>,
    )

    /** 登记表内的可变中间态；装配成不可变 [OutlineNode] 后不再暴露。 */
    private class MutableNode(
        val input: OutlineInput,
        var parentId: String?,
        val depth: Int,
        val flags: MutableSet<OutlineFlag>,
    )

    /**
     * 由输入条目建树。
     *
     * 口径：title 空白判 [OutlineFlag.INVALID] 跳过；depth <0 归 0 标 ASSUMED；
     * chapterIndex <0 标 NO_CHAPTER；parentId 指向不存在节点标 ORPHAN_NODE 提升根；
     * 父子成环标 CYCLE_BROKEN 断环提升根；空输入标 EMPTY。
     */
    fun build(entries: List<OutlineInput>): Result {
        if (entries.isEmpty()) {
            return Result(emptyList(), emptyMap(), emptyList(), setOf(OutlineFlag.EMPTY))
        }

        // ① 空标题不进树：目录展开时无标题可显示，留 rejected 供统计与回溯。
        val kept = mutableListOf<OutlineInput>()
        val rejected = mutableListOf<OutlineInput>()
        for (entry in entries) {
            if (entry.title.isBlank()) rejected.add(entry) else kept.add(entry)
        }

        val registry = LinkedHashMap<String, MutableNode>()
        for (entry in kept) {
            val flags = mutableSetOf<OutlineFlag>()
            // 深度为负不可信，归 0 兜底；原值不保留，靠 ASSUMED 标记回溯此为推算值。
            val depth = if (entry.depth < 0) {
                flags.add(OutlineFlag.ASSUMED)
                0
            } else {
                entry.depth
            }
            if (entry.chapterIndex < 0) flags.add(OutlineFlag.NO_CHAPTER)
            registry[entry.nodeId] = MutableNode(entry, entry.parentId, depth, flags)
        }

        // 第二阶段：解析父链。先做孤儿判定，再做成环检测，最后挂接。
        for (entry in kept) {
            val node = registry.getValue(entry.nodeId)
            val pid = entry.parentId
            if (pid.isNullOrBlank()) {
                node.parentId = null
                continue
            }
            if (registry[pid] == null) {
                // 父不存在：提升为根，整枝（含其后代）随本节点保留，不许整枝丢失。
                node.flags.add(OutlineFlag.ORPHAN_NODE)
                node.parentId = null
                continue
            }
            // 父节点已在上一轮断环提升为根：本节点同属成环边，一并断边提升，避免回挂。
            if (OutlineFlag.CYCLE_BROKEN in registry[pid]!!.flags) {
                node.flags.add(OutlineFlag.CYCLE_BROKEN)
                node.parentId = null
                continue
            }
            if (reachesSelf(registry, entry.nodeId, pid)) {
                // 沿父链上溯回到自身即成环；断开这条边，成环双方都标 CYCLE_BROKEN 并提升为根。
                node.flags.add(OutlineFlag.CYCLE_BROKEN)
                node.parentId = null
                registry[pid]?.let { parentNode ->
                    parentNode.flags.add(OutlineFlag.CYCLE_BROKEN)
                    parentNode.parentId = null
                }
                continue
            }
            node.parentId = pid
        }

        // 同父下保持输入顺序：按父分组时用 LinkedHashMap，组内追加顺序即到达顺序。
        val childrenByParent = LinkedHashMap<String?, MutableList<String>>()
        for (entry in kept) {
            val pid = registry.getValue(entry.nodeId).parentId
            childrenByParent.getOrPut(pid) { mutableListOf() }.add(entry.nodeId)
        }

        val roots = childrenByParent[null].orEmpty().map { assemble(it, registry, childrenByParent) }
        val byId = roots.flatMap { flatten(it) }.associateBy { it.nodeId }

        val allFlags = mutableSetOf<OutlineFlag>()
        byId.values.forEach { allFlags.addAll(it.flags) }
        if (rejected.isNotEmpty()) allFlags.add(OutlineFlag.INVALID)
        return Result(roots, byId, rejected, allFlags)
    }

    /** 沿父链上溯：从 [startPid] 出发能否回到 [selfId]；再次遇到已访问节点也按环处理。 */
    private fun reachesSelf(
        registry: Map<String, MutableNode>,
        selfId: String,
        startPid: String,
    ): Boolean {
        val seen = mutableSetOf<String>()
        var cur: MutableNode? = registry[startPid]
        while (cur != null) {
            if (cur.input.nodeId == selfId) return true
            if (!seen.add(cur.input.nodeId)) return true
            cur = cur.parentId?.let { registry[it] }
        }
        return false
    }

    /** 递归装配不可变子树；环已在解析阶段断开，递归不会回绕。 */
    private fun assemble(
        id: String,
        registry: Map<String, MutableNode>,
        childrenByParent: Map<String?, List<String>>,
    ): OutlineNode {
        val node = registry.getValue(id)
        val children = childrenByParent[id].orEmpty().map {
            assemble(it, registry, childrenByParent)
        }
        return OutlineNode(
            nodeId = node.input.nodeId,
            parentId = node.parentId,
            depth = node.depth,
            title = node.input.title,
            chapterIndex = node.input.chapterIndex,
            flags = node.flags.toSet(),
            children = children,
        )
    }

    /** 前序扁平化，供 byId 建表；叶子递归出空表。 */
    private fun flatten(node: OutlineNode): List<OutlineNode> =
        listOf(node) + node.children.flatMap { flatten(it) }
}
