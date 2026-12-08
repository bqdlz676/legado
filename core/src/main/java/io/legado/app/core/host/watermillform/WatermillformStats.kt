package io.legado.app.core.host.watermillform

import kotlin.math.max

/**
 * 形制统计件：只承载一次或一批推算的汇总数值；不手写 copy/equals/hashCode，交给 data class。
 * 为什么单列统计件：宿主状态可随动作流转，统计件保持扁平可序列化，便于上层做对照表。
 */
data class FormStats(
    val sampleCount: Int,
    val totalPowerWatts: Double,
    val totalLossWatts: Double,
    val avgRpm: Double,
    val avgDailyFlourKg: Double,
    val peakDailyFlourKg: Double
) {

    /** 快照出口：返回自身副本，外部改不到内部字段。 */
    fun snapshot(): FormStats = this.copy()

    /** 折损占比：可用能里被溅落与摩擦耗散的份额；样本为 0 时记 0，防除零。 */
    fun lossShare(): Double {
        val available = totalPowerWatts + totalLossWatts
        return if (available > 0.0) totalLossWatts / available else 0.0
    }

    companion object {
        /** 空态基线：样本 0、数值全 0；任何兜底路径都拿它，不造 null。 */
        val Empty = FormStats(0, 0.0, 0.0, 0.0, 0.0, 0.0)

        /** 由单次结果起一份统计：均值即自身，峰值即自身；样本数记 1。 */
        fun fromComputed(computed: WheelComputed): FormStats {
            return FormStats(
                sampleCount = 1,
                totalPowerWatts = computed.powerWatts,
                totalLossWatts = computed.lossWatts,
                avgRpm = computed.rpm,
                avgDailyFlourKg = computed.dailyFlourKg,
                peakDailyFlourKg = computed.dailyFlourKg
            )
        }

        /**
         * 合并两份统计：样本数、功率、折损累加；均值按样本数加权；峰值取两者较大者。
         * 适用条件：批量推算后逐条并入；空基线参与合并不抬均值，避免除零。
         */
        fun merge(a: FormStats, b: FormStats): FormStats {
            val total = a.sampleCount + b.sampleCount
            if (total == 0) return Empty
            val weightedRpm = a.avgRpm * a.sampleCount + b.avgRpm * b.sampleCount
            val weightedFlour = a.avgDailyFlourKg * a.sampleCount + b.avgDailyFlourKg * b.sampleCount
            return FormStats(
                sampleCount = total,
                totalPowerWatts = a.totalPowerWatts + b.totalPowerWatts,
                totalLossWatts = a.totalLossWatts + b.totalLossWatts,
                avgRpm = weightedRpm / total,
                avgDailyFlourKg = weightedFlour / total,
                peakDailyFlourKg = max(a.peakDailyFlourKg, b.peakDailyFlourKg)
            )
        }
    }
}
