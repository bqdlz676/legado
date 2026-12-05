package io.legado.app.core.a2.dag2

import java.util.TreeSet

/**
 * 有向无环节内核：Kahn 入度归零队列拓扑排序、同入度稳定序、环检测并回环路径。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。全程迭代实现，无递归。
 *
 * 稳定序口径：入度归零的候选节点按节点号升序出队（[TreeSet]），同入度不被邻接表
 * 插入次序打乱；邻接表本身按去重后边序保留。
 */
object DagTopo2 {

    /**
     * 拓扑排序 + 环检测。
     *
     * @param nodeCount 节点总数，编号 0..nodeCount-1；≤0 回执空基线，标 [DagMark2.ASSUMED]
     * @param edges 有向边列表；平行重复边钳重为一条，标 [DagMark2.CLAMPED]
     * @return [TopoResult2]：无环时 [TopoResult2.cycle] 与 [TopoResult2.remaining] 为空；
     *         有环时 [TopoResult2.order] 为可排出部分，[TopoResult2.cycle] 给出一条环路径
     *
     * 非法口径：任一边端点越界 [0, nodeCount) 回执空结果，标 [DagMark2.INVALID]；自环
     * 不属非法，直接计入环检测。
     */
    fun topoSort(nodeCount: Int, edges: List<DagEdge2>): TopoResult2 {
        if (nodeCount <= 0) {
            return TopoResult2(emptyList(), emptyList(), emptyList(), DagMark2.ASSUMED)
        }
        for (e in edges) {
            if (e.from < 0 || e.from >= nodeCount || e.to < 0 || e.to >= nodeCount) {
                return TopoResult2(emptyList(), emptyList(), emptyList(), DagMark2.INVALID)
            }
        }

        // 平行重复边钳重：LinkedHashSet 保留首次出现次序，重复边不计入入度。
        val dedup = LinkedHashSet<DagEdge2>()
        var clamped = false
        for (e in edges) {
            if (!dedup.add(e)) clamped = true
        }
        val edgeList = dedup.toList()

        val indeg = IntArray(nodeCount)
        val adj = Array(nodeCount) { ArrayList<Int>() }
        for (e in edgeList) {
            adj[e.from].add(e.to)
            indeg[e.to]++
        }

        // 入度归零队列：候选按号升序，保证稳定序。
        val zero = TreeSet<Int>()
        for (i in 0 until nodeCount) {
            if (indeg[i] == 0) zero.add(i)
        }
        val ordered = BooleanArray(nodeCount)
        val order = ArrayList<Int>()
        while (zero.isNotEmpty()) {
            val u = zero.first()
            zero.remove(u)
            ordered[u] = true
            order.add(u)
            for (v in adj[u]) {
                indeg[v]--
                if (indeg[v] == 0) zero.add(v)
            }
        }

        val remaining = (0 until nodeCount).filter { !ordered[it] }
        val cycle = if (remaining.isEmpty()) emptyList() else extractCycle(remaining, adj)
        val mark = when {
            clamped -> DagMark2.CLAMPED
            else -> DagMark2.PLAIN
        }
        return TopoResult2(order, cycle, remaining, mark)
    }

    /**
     * 环路径提取：在残留节点集内从首个残留节点沿残留出边行走，遇到路径内已出现的
     * 节点即截出首尾相接的环；走投无路（防御口径）回空表。
     */
    private fun extractCycle(remaining: List<Int>, adj: Array<ArrayList<Int>>): List<Int> {
        val rest = remaining.toSet()
        val start = remaining.first()
        val path = ArrayList<Int>()
        val indexInPath = HashMap<Int, Int>()
        var cursor: Int? = start
        while (cursor != null) {
            val u = cursor
            indexInPath[u]?.let { idx ->
                // 回到路径内节点：截出环段并回接环首。
                return path.drop(idx) + u
            }
            path.add(u)
            indexInPath[u] = path.lastIndex
            cursor = adj[u].firstOrNull { it in rest }
        }
        return emptyList()
    }
}
