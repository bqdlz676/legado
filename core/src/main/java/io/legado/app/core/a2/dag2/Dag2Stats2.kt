package io.legado.app.core.a2.dag2

/**
 * DAG 画像只读快照：轮次 + 拓扑计数 + 节点 / 边规模 + 含环图数 + 三态分桶。
 *
 * 为什么用不可变快照：图链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每次拓扑计算计一轮）
 * @param topoOps 拓扑计算次数
 * @param nodePeak 历史单图节点峰值
 * @param edgeCount 累计入账边数（去重前口径）
 * @param cyclicGraphs 含环图次数
 * @param assumedCount 推定态图数（空图）
 * @param clampedCount 钳制态图数（平行重复边钳重）
 * @param invalidCount 非法态图数（端点越界）
 */
data class Dag2Stats2(
    val rounds: Int,
    val topoOps: Int,
    val nodePeak: Int,
    val edgeCount: Int,
    val cyclicGraphs: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Dag2Stats2 = Dag2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；拓扑序、稳定序与环路径归 [DagTopo2]。
 */
class Dag2Stats2Recorder {

    private var rounds = 0
    private var topo = 0
    private var nodePeak = 0
    private var edges = 0
    private var cyclic = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /**
     * 上报一次拓扑计算。
     *
     * @param mark 回执三态标记
     * @param nodeCount 本次节点总数
     * @param edgeCount 本次入账边数（去重前）
     * @param cyclic 是否检出环
     */
    fun recordTopo(mark: DagMark2, nodeCount: Int, edgeCount: Int, cyclic: Boolean) {
        rounds++
        topo++
        nodePeak = maxOf(nodePeak, nodeCount)
        edges += edgeCount
        if (cyclic) cyclic++
        when (mark) {
            DagMark2.ASSUMED -> assumed++
            DagMark2.CLAMPED -> clamped++
            DagMark2.INVALID -> invalid++
            DagMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dag2Stats2 =
        Dag2Stats2(
            rounds = rounds,
            topoOps = topo,
            nodePeak = nodePeak,
            edgeCount = edges,
            cyclicGraphs = cyclic,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
