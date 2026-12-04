package io.legado.app.core.a2.quad2

/**
 * 矩形范围查询结果。
 *
 * @param hits 落在矩形内的点集（保持入树次序）
 * @param visitedNodes 遍历过程中进入过的节点数（含不相交被剪枝的节点）
 * @param emptyQuery 命中集为空（含非法矩形兜底）
 * @param invalid 矩形宽或高为负，已归零面积并返回空集
 */
data class QueryResult(
    val hits: List<QPoint>,
    val visitedNodes: Long,
    val emptyQuery: Boolean,
    val invalid: Boolean,
)

/**
 * 四叉树矩形查询器。
 *
 * 为什么先判矩形相交再下钻：不相交的子树整支剪掉，是范围查询的主要省时来源；
 * 叶子节点才做点级包含判定，内部节点只做矩形粗筛。
 */
object QuadQuery {

    /** 轴对齐矩形是否相交（含边界相切）。 */
    private fun overlaps(a: QBounds, b: QBounds): Boolean =
        !(a.xMax < b.xMin || b.xMax < a.xMin || a.yMax < b.yMin || b.yMax < a.yMin)

    /**
     * 在 [root] 中查询落在 [rect] 内的点。
     *
     * 矩形宽或高为负时不进入遍历，直接返空集并同时标 invalid 与 emptyQuery。
     */
    fun query(root: QNode?, rect: QBounds): QueryResult {
        val invalid = rect.width < 0.0 || rect.height < 0.0
        if (invalid) {
            return QueryResult(emptyList(), visitedNodes = 0L, emptyQuery = true, invalid = true)
        }
        val hits = mutableListOf<QPoint>()
        val visited = walk(root, rect, hits)
        return QueryResult(
            hits = hits,
            visitedNodes = visited,
            emptyQuery = hits.isEmpty(),
            invalid = false,
        )
    }

    /** 递归遍历：进入节点先计数，不相交即剪枝；叶子做点级收录。 */
    private fun walk(node: QNode?, rect: QBounds, hits: MutableList<QPoint>): Long {
        if (node == null) return 0L
        var visited = 1L
        if (!overlaps(node.bounds, rect)) return visited
        if (node.isLeaf) {
            node.points.filterTo(hits) { rect.contains(it.x, it.y) }
            return visited
        }
        node.children?.forEach { child -> visited += walk(child, rect, hits) }
        return visited
    }
}
