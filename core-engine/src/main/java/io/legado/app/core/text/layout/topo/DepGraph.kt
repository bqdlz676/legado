package io.legado.app.core.text.layout.topo

/**
 * 依赖邻接表：只收合法、非自环的边；重复 (from, to) 去重并保留最大 weight。
 *
 * 为什么未知包返 0 不抛：拓扑自检对着残缺 import 清单跑，缺端点是常态；
 * 抛异常会把一条查不到的记录放大成整图失败，违背兜底口径。
 *
 * @property packageCount 邻接表里出现过的包数；
 * @property edgeCount 去重后的合法边数；
 * @property empty 没有任何合法边。
 */
class DepGraph private constructor(
    private val outgoing: Map<String, List<String>>,
    private val inDegree: Map<String, Int>,
    private val outDegree: Map<String, Int>,
    private val weights: Map<Pair<String, String>, Int>,
    private val pkgSet: Set<String>,
    val packageCount: Int,
    val edgeCount: Int,
    val empty: Boolean,
) {
    /** 出度：本包依赖了多少个别的包；未知包返 0。 */
    fun outDegree(pkg: String): Int = outDegree[pkg] ?: 0

    /** 入度：多少个别的包依赖本包；未知包返 0。 */
    fun inDegree(pkg: String): Int = inDegree[pkg] ?: 0

    /** 出向邻居（字典序），供环检出遍历；未知包返空表。 */
    fun neighbors(pkg: String): List<String> = outgoing[pkg].orEmpty()

    /** 邻接表里的全部包名（含只作入端的包）。 */
    fun packages(): Set<String> = pkgSet

    /** 去重后保留的边权重；未知边返 0。 */
    fun edgeWeight(from: String, to: String): Int = weights[from to to] ?: 0

    companion object {
        /** 由原始边清单建表：invalid / selfEdge 不收入；同方向重复边取最大权重。 */
        fun build(edges: List<ImportEdge>): DepGraph {
            val best = HashMap<Pair<String, String>, Int>()
            for (edge in edges) {
                if (edge.invalid || edge.selfEdge) continue
                val key = edge.fromPkg to edge.toPkg
                best[key] = maxOf(best[key] ?: 0, edge.weight)
            }

            val outgoing = HashMap<String, MutableList<String>>()
            val inDeg = HashMap<String, Int>()
            val outDeg = HashMap<String, Int>()
            val packages = HashSet<String>()
            for ((from, to) in best.keys) {
                packages += from
                packages += to
                outgoing.getOrPut(from) { mutableListOf() }.add(to)
                inDeg[to] = (inDeg[to] ?: 0) + 1
                outDeg[from] = (outDeg[from] ?: 0) + 1
            }
            val sortedOut = outgoing.mapValues { (_, list) -> list.sorted() }

            return DepGraph(
                outgoing = sortedOut,
                inDegree = inDeg,
                outDegree = outDeg,
                weights = best,
                pkgSet = packages,
                packageCount = packages.size,
                edgeCount = best.size,
                empty = best.isEmpty(),
            )
        }
    }
}
