package io.legado.app.core.a2.tagtree2

/**
 * 标签树节点（装配完成后的只读快照）。
 *
 * 为什么树落成不可变快照：父子关系在装配阶段一次性连好，上层遍历期间不允许
 * 增删挂接；半挂接状态会让向上汇总与层级统计读到前后不一致的子树。
 *
 * @param id 节点稳定标识，同批记录内唯一
 * @param name 节点名；空白判 invalid（脏名留在树内供计数，不进展示层）
 * @param weight 节点自身权重，汇总时沿父链向上累加
 * @param children 同级顺序子节点，保持记录出现的先后次序
 * @param cyclic 父子链向上回溯回到自身：成环即断链，本节点作为根挂接，遍历不死循环
 * @param invalid 节点名为空白
 */
data class TagNode(
    val id: String,
    val name: String,
    val weight: Double,
    val children: List<TagNode> = emptyList(),
    val cyclic: Boolean = false,
    val invalid: Boolean = false,
)

/**
 * 装配前的节点记录：外部喂给标签树的原始一行。
 *
 * @param id 节点标识；空串不参与挂接（标识缺失无法回溯父链，属脏记录）
 * @param name 节点名，空白由装配层判 invalid
 * @param parentId 父节点标识；null 表示本节点为根
 * @param weight 节点自身权重
 */
data class NodeRecord(
    val id: String,
    val name: String,
    val parentId: String?,
    val weight: Double = 0.0,
)

/**
 * 装配结果：根节点清单 + 三项边界计数。
 *
 * @param roots 断链后的根节点清单，同级按记录次序
 * @param nodeCount 实际挂接入树的节点数
 * @param cyclicCount 成环断链的节点数
 * @param invalidCount 名为空白的节点数
 */
data class LinkResult(
    val roots: List<TagNode>,
    val nodeCount: Int,
    val cyclicCount: Int,
    val invalidCount: Int,
)

/**
 * 标签树装配器：把记录清单连成父子树，负责成环断链与脏名标记。
 *
 * 本层只做挂接与标记，不做权重汇总（归 Rollup）、不做画像统计（归 TagTreeStats）；
 * 拆层是为了挂接规则改动时不牵动汇总口径。
 */
object NodeLinker {

    /**
     * 把 [records] 装配成只读标签树。
     *
     * 口径：
     * 1. 同 id 重复记录只保留首条，后出现的重复标识不覆盖先出现的次序；
     * 2. 父标识指向不存在的记录时，本节点按根处理（悬空父链不当成环）；
     * 3. 向上回溯能回到自身，或上游已在另一环里 → 标 cyclic，断链作根；
     * 4. 节点名为空白 → 标 invalid，仍挂在原父节点下，不剔出树；
     * 5. 子节点顺序 = 记录清单中的出现次序。
     */
    fun link(records: List<NodeRecord>): LinkResult {
        val byId = LinkedHashMap<String, NodeRecord>()
        for (rec in records) {
            if (rec.id.isEmpty()) continue
            if (!byId.containsKey(rec.id)) byId[rec.id] = rec
        }

        val cyclicIds = HashSet<String>()
        val invalidIds = HashSet<String>()
        val parentOf = HashMap<String, String?>()

        for ((id, rec) in byId) {
            if (rec.name.isBlank()) invalidIds.add(id)
            // 父标识指向不存在的记录（悬空父链）时按根处理，与 KDoc 口径 2 对齐：
            // 若把悬空 id 原样写进 parentOf，子节点会挂到永不进 roots 的幽灵键下而整体失踪。
            val parentKnown = rec.parentId != null && byId.containsKey(rec.parentId)
            if (reachesSelf(id, byId)) {
                cyclicIds.add(id)
                parentOf[id] = null
            } else if (!parentKnown) {
                parentOf[id] = null
            } else {
                parentOf[id] = rec.parentId
            }
        }

        val childOrder = LinkedHashMap<String?, MutableList<String>>()
        for ((id, rec) in byId) {
            val pid = parentOf[id]
            childOrder.getOrPut(pid) { mutableListOf() }.add(id)
        }

        val built = HashMap<String, TagNode>()
        val roots = childOrder[null].orEmpty().map { build(it, byId, childOrder, cyclicIds, invalidIds, built) }

        return LinkResult(
            roots = roots,
            nodeCount = byId.size,
            cyclicCount = cyclicIds.size,
            invalidCount = invalidIds.size,
        )
    }

    /**
     * 向上回溯父链：回到自身或撞进已识别的环都判成环。
     *
     * 为什么上游在环里也要断：挂进别人的环同样会让遍历绕圈，断链口径必须一致；
     * seen 集合防的是环内二次回访，不靠深度上限兜底。
     */
    private fun reachesSelf(id: String, byId: Map<String, NodeRecord>): Boolean {
        val seen = HashSet<String>()
        var cur = byId[id]?.parentId
        while (cur != null) {
            if (cur == id) return true
            if (!seen.add(cur)) return true
            cur = byId[cur]?.parentId
        }
        return false
    }

    private fun build(
        id: String,
        byId: Map<String, NodeRecord>,
        childOrder: Map<String?, List<String>>,
        cyclicIds: Set<String>,
        invalidIds: Set<String>,
        built: MutableMap<String, TagNode>,
    ): TagNode {
        built[id]?.let { return it }
        val rec = byId.getValue(id)
        val children = childOrder[id].orEmpty().map {
            build(it, byId, childOrder, cyclicIds, invalidIds, built)
        }
        val node = TagNode(
            id = id,
            name = rec.name,
            weight = rec.weight,
            children = children,
            cyclic = cyclicIds.contains(id),
            invalid = invalidIds.contains(id),
        )
        built[id] = node
        return node
    }
}
