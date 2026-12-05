package io.legado.app.core.a2.scc2

/**
 * 强连通分量内核：Tarjan 迭代版（显式调用栈帧，无递归）、分量编号稳定、单点分量标注。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。
 *
 * 稳定编号口径：分量按根节点首次被弹栈的次序分配编号 0..k-1；分量内部节点按号升序，
 * 不依赖邻接表插入次序。迭代栈帧记录 `(节点, 下一条待扫出边下标)`，避开递归深度上限。
 */
object SccTarjan2 {

    /**
     * 求全部强连通分量。
     *
     * @param nodeCount 节点总数，编号 0..nodeCount-1；≤0 回执空基线，标 [SccMark2.ASSUMED]
     * @param edges 有向边列表；平行重复边钳重为一条，标 [SccMark2.CLAMPED]
     * @return [SccResult2]：分量列表 + 节点分量映射 + 单点分量计数
     *
     * 非法口径：任一边端点越界 [0, nodeCount) 回执空划分，标 [SccMark2.INVALID]。
     */
    fun solve(nodeCount: Int, edges: List<SccEdge2>): SccResult2 {
        if (nodeCount <= 0) {
            return SccResult2(emptyList(), emptyMap(), 0, SccMark2.ASSUMED)
        }
        for (e in edges) {
            if (e.from < 0 || e.from >= nodeCount || e.to < 0 || e.to >= nodeCount) {
                return SccResult2(emptyList(), emptyMap(), 0, SccMark2.INVALID)
            }
        }

        // 平行重复边钳重：LinkedHashSet 保留首次出现次序。
        val dedup = LinkedHashSet<SccEdge2>()
        var clamped = false
        for (e in edges) {
            if (!dedup.add(e)) clamped = true
        }

        val adj = Array(nodeCount) { ArrayList<Int>() }
        for (e in dedup) adj[e.from].add(e.to)

        val dfn = IntArray(nodeCount) { -1 }
        val low = IntArray(nodeCount)
        val onStack = BooleanArray(nodeCount)
        val stack = ArrayList<Int>()
        val components = ArrayList<List<Int>>()
        var timer = 0

        for (root in 0 until nodeCount) {
            if (dfn[root] != -1) continue
            // 显式栈帧：(节点, 下一条待扫出边下标)。
            val frames = ArrayList<IntArray>()
            dfn[root] = timer
            low[root] = timer
            timer++
            stack.add(root)
            onStack[root] = true
            frames.add(intArrayOf(root, 0))

            while (frames.isNotEmpty()) {
                val frame = frames.last()
                val v = frame[0]
                val pi = frame[1]
                if (pi < adj[v].size) {
                    val w = adj[v][pi]
                    frame[1] = pi + 1
                    if (dfn[w] == -1) {
                        dfn[w] = timer
                        low[w] = timer
                        timer++
                        stack.add(w)
                        onStack[w] = true
                        frames.add(intArrayOf(w, 0))
                    } else if (onStack[w]) {
                        low[v] = minOf(low[v], dfn[w])
                    }
                } else {
                    frames.removeAt(frames.lastIndex)
                    if (low[v] == dfn[v]) {
                        val comp = ArrayList<Int>()
                        while (true) {
                            val x = stack.removeAt(stack.lastIndex)
                            onStack[x] = false
                            comp.add(x)
                            if (x == v) break
                        }
                        comp.sort()
                        components.add(comp)
                    }
                    if (frames.isNotEmpty()) {
                        val p = frames.last()[0]
                        low[p] = minOf(low[p], low[v])
                    }
                }
            }
        }

        val componentOf = HashMap<Int, Int>(nodeCount)
        components.forEachIndexed { idx, comp ->
            comp.forEach { componentOf[it] = idx }
        }
        val singletonCount = components.count { it.size == 1 }
        val mark = if (clamped) SccMark2.CLAMPED else SccMark2.PLAIN
        return SccResult2(components, componentOf, singletonCount, mark)
    }
}
