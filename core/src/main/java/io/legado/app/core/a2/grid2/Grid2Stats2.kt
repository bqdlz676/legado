package io.legado.app.core.a2.grid2

/**
 * 网格内核画像只读快照：探针轮次、三态分桶、邻接调用与落格邻居累计。
 *
 * 为什么用不可变快照：计数在阅读 / 网格链路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param probeRounds 探针总轮次
 * @param assumedCount 落在网格内的探针次数
 * @param clampedCount 越界裁剪落边的探针次数
 * @param invalidCount 退化网格上的无效探针次数
 * @param neighborCalls 邻接列举调用次数
 * @param wrapCalls 环形环绕调用次数
 * @param neighborCellCount 邻接列举累计落格邻居数
 */
data class Grid2Stats2(
    val probeRounds: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val neighborCalls: Long,
    val wrapCalls: Long,
    val neighborCellCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Grid2Stats2 = Grid2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：探针与邻接结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；坐标换算与邻接判定归 [Grid2] / [Grid2Adjacency2]。
 */
class Grid2Stats2Recorder {

    private var probeRounds = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var neighborCalls = 0L
    private var wrapCalls = 0L
    private var neighborCells = 0L

    /** 上报一次探针回执，按三态分别入账。 */
    fun recordProbe(outcome: Grid2ProbeOutcome2) {
        probeRounds++
        when (outcome.probe) {
            Grid2Probe2.ASSUMED -> assumed++
            Grid2Probe2.CLAMPED -> clamped++
            Grid2Probe2.INVALID -> invalid++
        }
    }

    /** 上报一次邻接列举：调用次数与落格邻居数分别累计。 */
    fun recordNeighbors(cells: List<Grid2Point2>) {
        neighborCalls++
        neighborCells += cells.size
    }

    /** 上报一次环形环绕调用。 */
    fun recordWrap() {
        wrapCalls++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Grid2Stats2 =
        Grid2Stats2(
            probeRounds = probeRounds,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            neighborCalls = neighborCalls,
            wrapCalls = wrapCalls,
            neighborCellCount = neighborCells,
        )
}
