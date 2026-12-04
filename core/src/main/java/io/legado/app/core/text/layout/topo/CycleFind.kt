package io.legado.app.core.text.layout.topo

/**
 * 环检出结果。
 *
 * @property cycles 每条强连通环的包名序列；环内包名按字典序规整，便于同环去重；
 * @property acyclic 全图无环（仅在未截断且一条环都没有时成立）；
 * @property capped 环数超可注入上限被截断——环太多本身就是拆包信号。
 */
data class CycleResult(
    val cycles: List<List<String>>,
    val acyclic: Boolean,
    val capped: Boolean,
) {
    companion object {
        /** 环数默认上限：超过即截断留痕，避免极端图把自检层拖垮。 */
        const val DEFAULT_MAX_CYCLES: Int = 32

        /**
         * DFS 三色（白 0 / 灰 1 / 黑 2）跑 Tarjan 求强连通分量；
         * 分量规模 ≥2 记为一条环。自环已在邻接表层剔除，不在此重复计。
         *
         * @param maxCycles 环数上限，可注入；超过截断并标 [CycleResult.capped]。
         */
        fun find(graph: DepGraph, maxCycles: Int = DEFAULT_MAX_CYCLES): CycleResult {
            val sccs = tarjan(graph)
            val normalized = sccs
                .filter { it.size >= 2 }
                .map { it.sorted() }
                .distinct()
                .sortedWith(compareBy({ it.first() }, { it.joinToString("/") }))

            val capped = normalized.size > maxCycles
            val kept = if (capped) normalized.take(maxCycles) else normalized
            return CycleResult(
                cycles = kept,
                acyclic = kept.isEmpty() && !capped,
                capped = capped,
            )
        }

        private fun tarjan(graph: DepGraph): List<List<String>> {
            val index = HashMap<String, Int>()
            val low = HashMap<String, Int>()
            val color = HashMap<String, Int>() // 0 白 / 1 灰 / 2 黑
            val stack = mutableListOf<String>()
            val onStack = HashSet<String>()
            var counter = 0
            val sccs = mutableListOf<List<String>>()

            fun strongconnect(v: String) {
                index[v] = counter
                low[v] = counter
                color[v] = 1
                counter++
                stack.add(v)
                onStack.add(v)

                for (w in graph.neighbors(v)) {
                    if (index[w] == null) {
                        strongconnect(w)
                        low[v] = minOf(low[v]!!, low[w]!!)
                    } else if (onStack.contains(w)) {
                        low[v] = minOf(low[v]!!, index[w]!!)
                    }
                }

                if (low[v] == index[v]) {
                    val component = mutableListOf<String>()
                    while (true) {
                        val w = stack.removeLast()
                        onStack.remove(w)
                        color[w] = 2
                        component.add(w)
                        if (w == v) break
                    }
                    sccs.add(component)
                }
            }

            for (pkg in graph.packages()) {
                if (index[pkg] == null) strongconnect(pkg)
            }
            return sccs
        }
    }
}
