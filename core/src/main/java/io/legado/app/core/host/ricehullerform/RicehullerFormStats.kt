package io.legado.app.core.host.ricehullerform

/**
 * 砻盘形制统计件：汇总评估条数、成败分布与脱壳能力累计/峰值。
 * 为什么用纯 data class：统计快照只做读数，不携带行为；禁手写 copy/equals/hashCode，
 * 由编译器生成，避免字段增减时漏改等式约定。
 */
data class RicehullerFormStats(
    val samples: Int,
    val okSamples: Int,
    val failedSamples: Int,
    val totalCapacityIndex: Double,
    val maxCapacityIndex: Double,
    val lastCapacityIndex: Double
) {

    /** 快照方法：返回自身作为不可变读数；宿主累计值变化后由宿主另取新快照。 */
    fun snapshot(): RicehullerFormStats = this

    companion object {
        /** 空态常量：尚无任何评估时的确定基线，对外不出现 null。 */
        val Empty: RicehullerFormStats = RicehullerFormStats(
            samples = 0,
            okSamples = 0,
            failedSamples = 0,
            totalCapacityIndex = 0.0,
            maxCapacityIndex = 0.0,
            lastCapacityIndex = 0.0
        )
    }
}
