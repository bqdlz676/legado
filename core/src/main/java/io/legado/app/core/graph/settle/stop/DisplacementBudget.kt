package io.legado.app.core.graph.settle.stop

/**
 * 位移预算回执（不可变）。
 * @param totalDisplacement 全部样本位移长度之和。
 * @param sampleCount 参与累计的样本条数；空表记 0。
 */
data class MotionBudget(
    val totalDisplacement: Float,
    val sampleCount: Int,
)

/**
 * 总位移累计与阈值判定（纯函数内核）。
 *
 * 为什么用总位移而非最大位移：总位移刻画整图是否整体趋静，单节点微动不致误判收敛；
 * 阈值比较集中在此，调用方只传阈值入参，不散落魔法数。
 */
object DisplacementBudget {

    /**
     * 累计样本总位移。
     * 边界口径：空表 → 总位移 0、条数 0；NaN 分量样本按零长度计入（见 [MotionSample.magnitude]）。
     */
    fun total(samples: List<MotionSample>): MotionBudget {
        if (samples.isEmpty()) return MotionBudget(0f, 0)
        var sum = 0f
        for (sample in samples) sum += sample.magnitude()
        return MotionBudget(sum, samples.size)
    }

    /**
     * 总位移是否低于收敛阈值。
     * 边界口径：[threshold] < 0 回落 0；总位移 NaN 按 0 处理（不判成未收敛）。
     */
    fun isUnderThreshold(totalDisplacement: Float, threshold: Float): Boolean {
        val safeThreshold = if (threshold < 0f) 0f else threshold
        val total = if (totalDisplacement.isNaN()) 0f else totalDisplacement
        return total < safeThreshold
    }
}
