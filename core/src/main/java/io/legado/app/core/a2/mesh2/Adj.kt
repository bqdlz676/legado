package io.legado.app.core.a2.mesh2

/** 邻接模式：四邻（上下左右）或八邻（再加四对角）。 */
enum class NeighborMode {
    /** 正交四邻，内部点度为 4。 */
    FOUR,

    /** 正交 + 对角八邻，内部点度为 8。 */
    EIGHT,
}

/**
 * 邻接关系结果。
 *
 * @param edges 去重后的无向边，端点按 (小 id, 大 id) 存储；invalid 时为空表
 * @param adjacency 每节点的邻居 id 表，顺序按行列扫描
 * @param borderCount 邻居数少于内部满度的节点数（边界点）
 * @param border 存在边界点时为 true
 * @param dup 构建过程中出现过自环或重复边、经去重后为 true
 * @param invalid 行列 <1 时为 true
 */
data class AdjResult(
    val edges: List<Pair<Int, Int>>,
    val adjacency: List<List<Int>>,
    val borderCount: Int,
    val border: Boolean,
    val dup: Boolean,
    val invalid: Boolean,
)

/** 显式边表去重结果。 */
data class DedupedEdges(
    val edges: List<Pair<Int, Int>>,
    val dup: Boolean,
)

/**
 * 规则网格邻接关系构建器。
 *
 * 为什么边存无向归一形式：四邻与八邻扫描都会重复走到同一条边（A→B 与 B→A），
 * 不归一存表会把边数翻倍，上层按边做权重平均时邻域被重复计权。
 */
object MeshAdjacency {

    /**
     * 为 [rows]×[cols] 网格按 [mode] 生成邻接关系。
     */
    fun build(rows: Int, cols: Int, mode: NeighborMode): AdjResult {
        if (rows < 1 || cols < 1) {
            return AdjResult(emptyList(), emptyList(), 0, border = false, dup = false, invalid = true)
        }

        val offsets = offsetsOf(mode)
        val interiorDegree = offsets.size
        val adjacency = List(rows * cols) { ArrayList<Int>() }
        val uniqueEdges = LinkedHashSet<Pair<Int, Int>>()

        for (i in 0 until rows) {
            for (j in 0 until cols) {
                val id = i * cols + j
                for ((di, dj) in offsets) {
                    val ni = i + di
                    val nj = j + dj
                    if (ni < 0 || ni >= rows || nj < 0 || nj >= cols) continue
                    val neighbor = ni * cols + nj
                    adjacency[id].add(neighbor)
                    if (neighbor > id) uniqueEdges.add(normalize(id, neighbor))
                }
            }
        }

        var borderCount = 0
        for (id in adjacency.indices) {
            if (adjacency[id].size < interiorDegree) borderCount++
        }

        return AdjResult(
            edges = uniqueEdges.toList(),
            adjacency = adjacency.map { it.toList() },
            borderCount = borderCount,
            border = borderCount > 0,
            dup = false,
            invalid = false,
        )
    }

    /**
     * 对显式边表去重：自环（a==b）剔除，重复无向边只留一条；有剔除标 dup。
     *
     * 为什么单独成件：上层导入外部拓扑时可能自带脏边，规则网格构建路径走不到
     * 这份兜底，单独留一个纯函数入口供外部边表复用同一口径。
     */
    fun dedupeEdges(edges: List<Pair<Int, Int>>): DedupedEdges {
        val kept = LinkedHashSet<Pair<Int, Int>>()
        var removed = 0
        for ((a, b) in edges) {
            if (a == b) { removed++; continue }
            val key = normalize(a, b)
            if (!kept.add(key)) removed++
        }
        return DedupedEdges(kept.toList(), dup = removed > 0)
    }

    private fun offsetsOf(mode: NeighborMode): List<Pair<Int, Int>> {
        val ortho = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        return when (mode) {
            NeighborMode.FOUR -> ortho
            NeighborMode.EIGHT -> ortho + listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        }
    }

    /** 无向边归一：小端点在前，保证 A-B 与 B-A 命中同一条去重键。 */
    private fun normalize(a: Int, b: Int): Pair<Int, Int> =
        if (a <= b) a to b else b to a
}
