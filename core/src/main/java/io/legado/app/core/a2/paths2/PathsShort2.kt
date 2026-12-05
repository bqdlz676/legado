package io.legado.app.core.a2.paths2

/**
 * 最短路径内核：BFS 无权最短路、Dijkstra 带权最短路、不可达标注、父指针路径回溯。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。全程迭代实现，无递归。
 *
 * 路径回溯口径：松弛 / 入队时记录父指针，出结果后由目标沿父指针回退到源点再反转，
 * 给出源 → 目标节点序；不可达不写父指针，回执空表与 null 距离。
 */
object PathsShort2 {

    /** 不可达距离基线：只在本包内参与比较，不对外暴露。 */
    private const val INF: Int = Int.MAX_VALUE

    /**
     * BFS 无权最短路（边权忽略）。
     *
     * @param nodeCount 节点总数；≤0 回执空基线，标 [PathsMark2.ASSUMED]
     * @param edges 有向边列表；同一 (from, to) 重复出现钳重为一条，标 [PathsMark2.CLAMPED]
     * @param source 源节点编号
     * @param target 目标节点编号
     */
    fun bfs(nodeCount: Int, edges: List<PathEdge2>, source: Int, target: Int): PathResult2 {
        validate(nodeCount, source, target, edges, allowNegative = true)?.let { return it }
        val built = buildAdjacency(nodeCount, edges)
        val parent = IntArray(nodeCount) { -1 }
        val visited = BooleanArray(nodeCount)
        val queue = ArrayDeque<Int>()
        visited[source] = true
        queue.add(source)
        while (queue.isNotEmpty()) {
            val u = queue.removeFirst()
            if (u == target) break
            for (v in built.unweighted[u]) {
                if (!visited[v]) {
                    visited[v] = true
                    parent[v] = u
                    queue.add(v)
                }
            }
        }
        if (!visited[target]) {
            return PathResult2(null, emptyList(), false, markFor(built.clamped))
        }
        val path = backtrack(parent, source, target)
        return PathResult2(path.size - 1, path, true, markFor(built.clamped))
    }

    /**
     * Dijkstra 带权最短路（非负权）。
     *
     * @param nodeCount 节点总数；≤0 回执空基线，标 [PathsMark2.ASSUMED]
     * @param edges 有向边列表；同一 (from, to) 重复出现保留权值最小一条，标 [PathsMark2.CLAMPED]
     * @param source 源节点编号
     * @param target 目标节点编号
     *
     * 非法口径：负权回执空结果标 [PathsMark2.INVALID]；端点越界同口径。
     */
    fun dijkstra(
        nodeCount: Int,
        edges: List<PathEdge2>,
        source: Int,
        target: Int,
    ): PathResult2 {
        validate(nodeCount, source, target, edges, allowNegative = false)?.let { return it }
        val built = buildAdjacency(nodeCount, edges)

        val dist = IntArray(nodeCount) { INF }
        val parent = IntArray(nodeCount) { -1 }
        val settled = BooleanArray(nodeCount)
        dist[source] = 0

        repeat(nodeCount) {
            var u = -1
            var best = INF
            for (i in 0 until nodeCount) {
                if (!settled[i] && dist[i] < best) {
                    best = dist[i]
                    u = i
                }
            }
            if (u == -1) return@repeat
            settled[u] = true
            for ((v, w) in built.weighted[u]) {
                if (dist[u] + w < dist[v]) {
                    dist[v] = dist[u] + w
                    parent[v] = u
                }
            }
        }

        if (dist[target] == INF) {
            return PathResult2(null, emptyList(), false, markFor(built.clamped))
        }
        val path = backtrack(parent, source, target)
        return PathResult2(dist[target], path, true, markFor(built.clamped))
    }

    /** 入参合法性收口；合法返回 null，非法 / 推定返回直接回执。 */
    private fun validate(
        nodeCount: Int,
        source: Int,
        target: Int,
        edges: List<PathEdge2>,
        allowNegative: Boolean,
    ): PathResult2? {
        if (nodeCount <= 0) {
            return PathResult2(null, emptyList(), false, PathsMark2.ASSUMED)
        }
        if (source < 0 || source >= nodeCount || target < 0 || target >= nodeCount) {
            return PathResult2(null, emptyList(), false, PathsMark2.INVALID)
        }
        for (e in edges) {
            if (e.from < 0 || e.from >= nodeCount || e.to < 0 || e.to >= nodeCount) {
                return PathResult2(null, emptyList(), false, PathsMark2.INVALID)
            }
            if (!allowNegative && e.weight < 0) {
                return PathResult2(null, emptyList(), false, PathsMark2.INVALID)
            }
        }
        return null
    }

    /** 邻接表装配：按 (from, to) 去重钳重，平行边保留最小权；同时出无权 / 带权两套表。 */
    private fun buildAdjacency(nodeCount: Int, edges: List<PathEdge2>): Built {
        val best = HashMap<Pair<Int, Int>, Int>()
        var clamped = false
        for (e in edges) {
            val key = e.from to e.to
            val prev = best[key]
            if (prev == null) {
                best[key] = e.weight
            } else {
                clamped = true
                if (e.weight < prev) best[key] = e.weight
            }
        }
        val unweighted = Array(nodeCount) { ArrayList<Int>() }
        val weighted = Array(nodeCount) { ArrayList<Pair<Int, Int>>() }
        for ((key, w) in best) {
            unweighted[key.first].add(key.second)
            weighted[key.first].add(key.second to w)
        }
        return Built(unweighted, weighted, clamped)
    }

    /** 父指针回溯：目标 → 源回退再反转；源目相同回执单节点序。 */
    private fun backtrack(parent: IntArray, source: Int, target: Int): List<Int> {
        val reversed = ArrayList<Int>()
        var cur = target
        while (cur != -1) {
            reversed.add(cur)
            if (cur == source) break
            cur = parent[cur]
        }
        reversed.reverse()
        return reversed
    }

    private fun markFor(clamped: Boolean): PathsMark2 =
        if (clamped) PathsMark2.CLAMPED else PathsMark2.PLAIN

    /** 装配结果内部持有件，不对外暴露。 */
    private class Built(
        val unweighted: Array<ArrayList<Int>>,
        val weighted: Array<ArrayList<Pair<Int, Int>>>,
        val clamped: Boolean,
    )
}
