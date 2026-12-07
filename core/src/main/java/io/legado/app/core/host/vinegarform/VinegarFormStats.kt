package io.legado.app.core.host.vinegarform

/**
 * 形制测算累计统计：测算次数、成功/失败计数、出品率/强度/料液比均值。
 * 为什么用 data class：统计件不手写 copy/equals/hashCode，交给编译器生成，避免哈希口径漂移。
 */
data class VinegarFormStats(
    val evaluated: Int,
    val okCount: Int,
    val failedCount: Int,
    val avgYield: Double,
    val avgIntensity: Double,
    val avgLiquidRatio: Double
) {

    /** 快照：统计对象本身即不可变状态，snapshot 原样返回，便于上层留档对比。 */
    fun snapshot(): VinegarFormStats = this

    /**
     * 累计一条测算结果，返回新统计对象。
     * 为什么均值按全量测算摊：出错记录的兜底指标为零，计入均值后自然拉低，反映形制落地质量。
     * 为什么强度与料液比也留均值：这两项是工艺节奏的直接信号，单列均值后无需回扫明细。
     */
    fun apply(result: FormResult): VinegarFormStats {
        val nextEvaluated = evaluated + 1
        val nextOk = okCount + if (result.errorCode == FormErrorCode.OK) 1 else 0
        val nextFailed = failedCount + if (result.errorCode == FormErrorCode.OK) 0 else 1
        val nextAvgYield = average(avgYield, evaluated, result.yieldRate, nextEvaluated)
        val nextAvgIntensity = average(avgIntensity, evaluated, result.intensity, nextEvaluated)
        val nextAvgLiquid = average(avgLiquidRatio, evaluated, result.liquidSolidRatio, nextEvaluated)
        return VinegarFormStats(
            evaluated = nextEvaluated,
            okCount = nextOk,
            failedCount = nextFailed,
            avgYield = nextAvgYield,
            avgIntensity = nextAvgIntensity,
            avgLiquidRatio = nextAvgLiquid
        )
    }

    /** 增量均值：首条直接取本值，此后按条数加权摊薄，避免重复求和累积浮点误差。 */
    private fun average(prevAvg: Double, prevCount: Int, nextValue: Double, nextCount: Int): Double {
        if (nextCount == 1) {
            return nextValue
        }
        return (prevAvg * prevCount + nextValue) / nextCount
    }

    companion object {
        /** 空态统计：尚未累计任何测算，六字段均为零值。 */
        val Empty = VinegarFormStats(0, 0, 0, 0.0, 0.0, 0.0)
    }
}
