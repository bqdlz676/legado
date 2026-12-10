package io.legado.app.core.a2.mesh2

/**
 * 网格画像只读快照。
 *
 * @param pointCount 节点总数
 * @param edgeCount 去重后无向边总数
 * @param borderCount 边界节点数
 * @param dupCount 出现自环/重复边并被去重的次数
 * @param invalidCount 非法网格/邻接次数
 * @param avgDegree 平均度 = 2×边数/节点数；无节点为 0
 * @param totalArea 网格覆盖面积 = (rows−1)·dx·(cols−1)·dy；单行/单列退化为 0
 */
data class MeshStats(
    val pointCount: Long,
    val edgeCount: Long,
    val borderCount: Long,
    val dupCount: Long,
    val invalidCount: Long,
    val avgDegree: Double,
    val totalArea: Double,
) {

    companion object {
        /** 空基线：计数归零、均值与面积记 0，避免下游对 null 快照拆字段。 */
        val Empty: MeshStats = MeshStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 网格与邻接事件累加器：[recordGrid] 记节点与面积，[recordAdj] 记边与度。
 * 本件只做统计，铺点口径归 [GridFactory]，邻接口径归 [MeshAdjacency]。
 */
class MeshStatsRecorder {

    private var pointCount = 0L
    private var edgeCount = 0L
    private var borderCount = 0L
    private var dupCount = 0L
    private var invalidCount = 0L
    private var totalArea = 0.0

    /** 上报一次网格生成；invalid 网格只累计 invalid，不占节点与面积。 */
    fun recordGrid(grid: GridResult) {
        if (grid.invalid) {
            invalidCount++
            return
        }
        pointCount += grid.points.size.toLong()
        val spanX = (grid.rows - 1).coerceAtLeast(0) * grid.dx
        val spanY = (grid.cols - 1).coerceAtLeast(0) * grid.dy
        totalArea = spanX * spanY
    }

    /** 上报一次邻接构建；invalid 邻接只累计 invalid；去重事件计入 dup。 */
    fun recordAdj(adj: AdjResult) {
        if (adj.invalid) {
            invalidCount++
            return
        }
        edgeCount += adj.edges.size.toLong()
        borderCount += adj.borderCount.toLong()
        if (adj.dup) dupCount++
    }

    /** 取只读快照；无节点时平均度记 0，不除零。 */
    fun snapshot(): MeshStats {
        val avgDegree = if (pointCount == 0L) 0.0 else 2.0 * edgeCount / pointCount
        return MeshStats(
            pointCount = pointCount,
            edgeCount = edgeCount,
            borderCount = borderCount,
            dupCount = dupCount,
            invalidCount = invalidCount,
            avgDegree = avgDegree,
            totalArea = totalArea,
        )
    }
}
