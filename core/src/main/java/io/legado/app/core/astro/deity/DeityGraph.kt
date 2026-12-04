package io.legado.app.core.astro.deity

/**
 * 神祇关系邻接查询：在索引期建好的边清单上做纯函数检索，不改边、不补关系。
 *
 * 边方向口径：`主从` 行记为 `从属者 → 其主`，即 [DeityRelation.toId] 是 [DeityRelation.fromId]
 * 的父 / 主；`配偶` 对称；`亲族` 入谱系遍历但不单列父 / 子 / 配偶；`other` 类不被下列取法捞出。
 */
class DeityGraph(edges: List<DeityRelation>) {
    private val outgoing: Map<String, List<DeityRelation>> =
        edges.groupBy { it.fromId }
    private val incoming: Map<String, List<DeityRelation>> =
        edges.groupBy { it.toId }

    /** 某神祇的父 / 主清单（主从边指向者）；无关系返空表。 */
    fun parentsOf(id: String): List<String> =
        outgoing[id].orEmpty()
            .filter { it.category == RelationCategory.PARENT }
            .map { it.toId }

    /** 某神祇的从属 / 子嗣清单（主从边自其指出者）；无关系返空表。 */
    fun childrenOf(id: String): List<String> =
        incoming[id].orEmpty()
            .filter { it.category == RelationCategory.PARENT }
            .map { it.fromId }

    /** 某神祇的配偶清单（配偶边双向对称）；无关系返空表。 */
    fun spouseOf(id: String): List<String> {
        val byOut = outgoing[id].orEmpty()
            .filter { it.category == RelationCategory.SPOUSE }
            .map { it.toId }
        val byIn = incoming[id].orEmpty()
            .filter { it.category == RelationCategory.SPOUSE }
            .map { it.fromId }
        return byOut + byIn
    }

    /**
     * 有界谱系亲族：沿父 / 子 / 配偶 / 亲族边向上向下扩层，深度封顶 [MAX_KIN_DEPTH]。
     *
     * 环安全：访问过的 id 立即入 visited 不再入队。神谱互称从属、配偶互挂可能成环，
     * 纯递归沿边回探会反复压栈直至栈溢；BFS + visited 让每条边只被展开一次，
     * 深度再有界兜底，既不栈溢也不死循环。返回清单不含自身，按层序、再按边首现序。
     */
    fun kinOf(id: String, depth: Int = MAX_KIN_DEPTH): List<String> {
        val cap = depth.coerceIn(0, MAX_KIN_DEPTH)
        if (cap == 0) return emptyList()

        val visited = LinkedHashSet<String>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(id to 0)
        visited.add(id)
        val result = ArrayList<String>()

        while (queue.isNotEmpty()) {
            val (current, level) = queue.removeFirst()
            if (level >= cap) continue
            for (next in neighborIds(current)) {
                if (visited.add(next)) {
                    result.add(next)
                    queue.add(next to level + 1)
                }
            }
        }
        return result
    }

    /** 一族边邻居：父 / 子 / 配偶 / 亲族四类合一；other 类敌对、同坛不入围亲族。 */
    private fun neighborIds(id: String): List<String> {
        val family = setOf(RelationCategory.PARENT, RelationCategory.SPOUSE, RelationCategory.KIN)
        val out = outgoing[id].orEmpty().filter { it.category in family }.map { it.toId }
        val inIds = incoming[id].orEmpty().filter { it.category in family }.map { it.fromId }
        return out + inIds
    }

    companion object {
        /** 谱系扩层深度上限：两代以内亲族；超过不再外扩，避免邻接表全量铺开。 */
        const val MAX_KIN_DEPTH: Int = 2
    }
}
