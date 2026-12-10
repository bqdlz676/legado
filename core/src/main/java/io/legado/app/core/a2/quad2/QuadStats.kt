package io.legado.app.core.a2.quad2

/**
 * 四叉树画像只读快照。
 *
 * @param nodeCount 累计入树的节点总数（含根与内部节点）
 * @param leafCount 叶子节点数
 * @param avgDepth 全部节点的平均深度；无节点为 0，不除零
 * @param depthCappedCount 深度封顶留叶的点次数
 * @param onSplitCount 落分裂线归右/下的点次数
 * @param emptyQueryCount 命中集为空的查询次数
 * @param invalidCount 非法矩形（宽/高为负）查询次数
 */
data class QuadStats(
    val nodeCount: Long,
    val leafCount: Long,
    val avgDepth: Double,
    val depthCappedCount: Long,
    val onSplitCount: Long,
    val emptyQueryCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零、平均深度 0。 */
        val Empty: QuadStats = QuadStats(0, 0, 0.0, 0, 0, 0, 0)
    }
}

/**
 * 四叉树画像累加器：构建事件与查询事件分别入账，取快照冻结一帧。
 *
 * 为什么节点统计在入账时遍历一次树：构建结果不可变，节点/叶子/深度只算一遍即可，
 * 不必每次快照重新递归；查询事件不回写树结构，只累计画像计数。
 */
class QuadStatsRecorder {

    private var nodeCount = 0L
    private var leafCount = 0L
    private var depthSum = 0L
    private var depthCappedCount = 0L
    private var onSplitCount = 0L
    private var emptyQueryCount = 0L
    private var invalidCount = 0L

    /** 上报一次构建：累计分裂线、封顶事件，并遍历树统计节点画像。 */
    fun recordBuild(build: TreeBuild) {
        depthCappedCount += build.depthCappedCount
        onSplitCount += build.onSplitCount
        val depths = mutableListOf<Int>()
        traverse(build.root, depths)
        nodeCount += depths.size.toLong()
        depthSum += depths.sum().toLong()
        leafCount += countLeaves(build.root)
    }

    /** 上报一次查询：累计空集与非法矩形事件。 */
    fun recordQuery(result: QueryResult) {
        if (result.emptyQuery && !result.invalid) emptyQueryCount++
        if (result.invalid) invalidCount++
    }

    /** 取当前计数只读快照；平均深度按节点数摊，无节点返 0。 */
    fun snapshot(): QuadStats {
        val avg = if (nodeCount == 0L) 0.0 else depthSum.toDouble() / nodeCount
        return QuadStats(
            nodeCount = nodeCount,
            leafCount = leafCount,
            avgDepth = avg,
            depthCappedCount = depthCappedCount,
            onSplitCount = onSplitCount,
            emptyQueryCount = emptyQueryCount,
            invalidCount = invalidCount,
        )
    }

    /** 收集各节点深度，供平均深度对账。 */
    private fun traverse(node: QNode?, depths: MutableList<Int>) {
        if (node == null) return
        depths.add(node.depth)
        node.children?.forEach { traverse(it, depths) }
    }

    /** 递归数叶子：无子节点即叶子。 */
    private fun countLeaves(node: QNode?): Long {
        if (node == null) return 0L
        if (node.isLeaf) return 1L
        return node.children?.sumOf { countLeaves(it) } ?: 0L
    }
}
