package io.legado.app.core.novelty.curio.taxonomy

import io.legado.app.core.text.order.LabelOrder

/**
 * 分类树只读查询（纯函数，不改入参映射）。
 *
 * 职责边界：本件不插入、不去重、不持状态；层级结构的写入维护在 [TaxonomyTree]。
 * 排序口径集中在 [Order]：同层先按 rank 升序，rank 持平按标签字典序，再持平按 id，
 * 保证任何平局都有确定性收口，不依赖哈希迭代顺序。
 */
object TaxonomyQuery {

    /**
     * 取某节点的直接子节点，按确定性次序排列。
     *
     * @param nodes 全库节点映射（id → 节点）；只读，不改写。
     * @param parentId 父节点 id；传 `null` 取根节点。
     */
    fun childrenOf(nodes: Map<String, TaxonNode>, parentId: String?): List<TaxonNode> =
        nodes.values.filter { it.parentId == parentId }.sortedWith(Order)

    /** 根节点表（父 id 为 `null`），次序同 [childrenOf]。 */
    fun roots(nodes: Map<String, TaxonNode>): List<TaxonNode> = childrenOf(nodes, null)

    /**
     * 祖先链：从父节点逐级上溯到根，返回 id 表（不含自身）；节点不存在返空表。
     *
     * 为什么显式成表：上层画面包屑 / 回源定位都需要完整链路，不允许只返最近父节点。
     */
    fun ancestorsOf(nodes: Map<String, TaxonNode>, id: String): List<String> {
        val chain = mutableListOf<String>()
        var cursor = nodes[id]?.parentId
        // 环保护：理论上插入闸已防环，此处再兜一圈，游标回到已访问节点即停。
        val visited = mutableSetOf<String>()
        while (cursor != null) {
            if (!visited.add(cursor)) break
            chain.add(cursor)
            cursor = nodes[cursor]?.parentId
        }
        return chain
    }

    /**
     * 后代总数：直接子节点 + 各级子孙，不含自身；节点不存在返 0。
     *
     * 递归按 children 表展开；环保护同 [ancestorsOf]，防脏数据把递归拖死。
     */
    fun descendantsCount(nodes: Map<String, TaxonNode>, id: String): Int {
        val node = nodes[id] ?: return 0
        var count = 0
        val pending = ArrayDeque(node.children)
        val visited = mutableSetOf<String>()
        while (pending.isNotEmpty()) {
            val childId = pending.removeFirst()
            if (!visited.add(childId)) continue
            count++
            nodes[childId]?.children?.let { pending.addAll(it) }
        }
        return count
    }

    /** 全库节点确定性快照：先 rank 后标签再 id，供落表 / 回源核对。 */
    fun all(nodes: Map<String, TaxonNode>): List<TaxonNode> =
        nodes.values.sortedWith(Order)

    /** 同层排序比较器：rank 升序 → 标签字典序 → id 字典序；三把尺子依次收口。 */
    val Order: Comparator<TaxonNode> = compareBy<TaxonNode>({ it.rank })
        .thenComparator { a, b -> LabelOrder.compare(a.label, b.label) }
        .thenBy { it.id }
}
