package io.legado.app.core.render.glow2

/**
 * 辉光卷积链路画像只读快照：卷积次数、半径截顶计数、退化计数、平均能量保比。
 *
 * 口径：计数在卷积链路里持续累加，快照冻结一帧，对账基于同一帧数字。
 *
 * @param convolutions 卷积调用次数
 * @param cappedRadius 核半径被截到上限的次数
 * @param degenerates 归一化退化（全 0 核）次数
 * @param averageEnergyRatio 已记录卷积的平均能量保比；无卷积记 0
 */
data class GlowStats2(
    val convolutions: Long,
    val cappedRadius: Long,
    val degenerates: Long,
    val averageEnergyRatio: Double,
) {

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: GlowStats2 = GlowStats2(0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：卷积事件就地上报，[snapshot] 冻结一帧。
 * 本层只计数与求均值，核生成归 [Kernel2]、卷积归 [Spread2]。
 */
class GlowStats2Recorder {

    private var convolutions = 0L
    private var cappedRadius = 0L
    private var degenerates = 0L
    private var ratioSum = 0.0

    /** 上报一次卷积；capped 为半径截顶，degenerate 为全 0 核退化。 */
    fun record(capped: Boolean, degenerate: Boolean, energyRatio: Double) {
        convolutions++
        if (capped) cappedRadius++
        if (degenerate) degenerates++
        ratioSum += energyRatio
    }

    /** 冻结当前计数为只读快照；无卷积时平均保比记 0，不除零。 */
    fun snapshot(): GlowStats2 = GlowStats2(
        convolutions = convolutions,
        cappedRadius = cappedRadius,
        degenerates = degenerates,
        averageEnergyRatio = if (convolutions == 0L) 0.0 else ratioSum / convolutions,
    )
}
