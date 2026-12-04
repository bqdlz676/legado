package io.legado.app.core.compute.integrate2

/**
 * 积分画像只读快照。
 *
 * @param integralCount 上报的积分调用次数
 * @param refinedLayers 累计自适应细化层数
 * @param unmetTolCount 容限未达（触顶）次数
 * @param avgSegments 平均段数；无记录时为 0，不除零
 */
data class IntegrateStats(
    val integralCount: Long,
    val refinedLayers: Long,
    val unmetTolCount: Long,
    val avgSegments: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: IntegrateStats = IntegrateStats(0, 0, 0, 0.0)
    }
}

/**
 * 积分计数累加器：逐次积分上报细化层数、未达次数与段数，快照冻结一帧。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 互不引用类型，三包可独立复用。
 */
class IntegrateStatsRecorder {

    private var integralCount = 0L
    private var layerSum = 0L
    private var unmetCount = 0L
    private var segmentSum = 0L

    /** 上报一次积分结果。 */
    fun record(layers: Int, unmet: Int, segments: Int) {
        integralCount++
        layerSum += layers.toLong()
        unmetCount += unmet.toLong()
        segmentSum += segments.toLong()
    }

    /** 取只读快照；平均段数按调用次数摊，零记录返 0。 */
    fun snapshot(): IntegrateStats {
        val avg = if (integralCount == 0L) 0.0 else segmentSum.toDouble() / integralCount
        return IntegrateStats(integralCount, layerSum, unmetCount, avg)
    }
}
