package io.legado.app.core.a2.scc2

/**
 * SCC 画像只读快照：轮次 + 求分量计数 + 分量 / 单点规模 + 三态分桶。
 *
 * 为什么用不可变快照：图链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每次求分量计一轮）
 * @param sccOps 求分量次数
 * @param nodePeak 历史单图节点峰值
 * @param componentCount 累计分量个数
 * @param singletonCount 累计单点分量个数
 * @param assumedCount 推定态图数（空图）
 * @param clampedCount 钳制态图数（平行重复边钳重）
 * @param invalidCount 非法态图数（端点越界）
 */
data class Scc2Stats2(
    val rounds: Int,
    val sccOps: Int,
    val nodePeak: Int,
    val componentCount: Int,
    val singletonCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Scc2Stats2 = Scc2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；分量划分与编号归 [SccTarjan2]。
 */
class Scc2Stats2Recorder {

    private var rounds = 0
    private var scc = 0
    private var nodePeak = 0
    private var components = 0
    private var singletons = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /**
     * 上报一次求分量。
     *
     * @param mark 回执三态标记
     * @param nodeCount 本次节点总数
     * @param componentCount 本次分量个数
     * @param singletonCount 本次单点分量个数
     */
    fun recordScc(mark: SccMark2, nodeCount: Int, componentCount: Int, singletonCount: Int) {
        rounds++
        scc++
        nodePeak = maxOf(nodePeak, nodeCount)
        components += componentCount
        singletons += singletonCount
        when (mark) {
            SccMark2.ASSUMED -> assumed++
            SccMark2.CLAMPED -> clamped++
            SccMark2.INVALID -> invalid++
            SccMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Scc2Stats2 =
        Scc2Stats2(
            rounds = rounds,
            sccOps = scc,
            nodePeak = nodePeak,
            componentCount = components,
            singletonCount = singletons,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
