package io.legado.app.core.a2.paths2

/**
 * 路径画像只读快照：轮次 + BFS / Dijkstra 计数 + 可达 / 不可达分桶 + 三态分桶。
 *
 * 为什么用不可变快照：图链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每次路径计算计一轮）
 * @param bfsOps BFS 计算次数
 * @param dijkstraOps Dijkstra 计算次数
 * @param reachableCount 可达回执次数
 * @param unreachableCount 不可达回执次数
 * @param assumedCount 推定态次数（空图）
 * @param clampedCount 钳制态次数（平行边钳重）
 * @param invalidCount 非法态次数（端点越界 / 负权）
 */
data class Paths2Stats2(
    val rounds: Int,
    val bfsOps: Int,
    val dijkstraOps: Int,
    val reachableCount: Int,
    val unreachableCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Paths2Stats2 = Paths2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；最短路与路径回溯归 [PathsShort2]。
 */
class Paths2Stats2Recorder {

    private var rounds = 0
    private var bfs = 0
    private var dijkstra = 0
    private var reachable = 0
    private var unreachable = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 BFS；按可达性与三态分桶。 */
    fun recordBfs(mark: PathsMark2, reachable: Boolean) {
        rounds++
        bfs++
        bucket(mark, reachable)
    }

    /** 上报一次 Dijkstra；按可达性与三态分桶。 */
    fun recordDijkstra(mark: PathsMark2, reachable: Boolean) {
        rounds++
        dijkstra++
        bucket(mark, reachable)
    }

    private fun bucket(mark: PathsMark2, isReachable: Boolean) {
        if (isReachable) reachable++ else unreachable++
        when (mark) {
            PathsMark2.ASSUMED -> assumed++
            PathsMark2.CLAMPED -> clamped++
            PathsMark2.INVALID -> invalid++
            PathsMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Paths2Stats2 =
        Paths2Stats2(
            rounds = rounds,
            bfsOps = bfs,
            dijkstraOps = dijkstra,
            reachableCount = reachable,
            unreachableCount = unreachable,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
