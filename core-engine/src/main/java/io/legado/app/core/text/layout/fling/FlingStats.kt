package io.legado.app.core.text.layout.fling

import kotlin.math.abs

/**
 * 一批甩手翻页的只读盘点：批次次数、各标记命中次数、总滑行距离、平均初速度、
 * 最大过冲与最大残余位移。
 *
 * 〔为什么是只读快照〕统计给上层做观感复盘（这批甩得猛不猛、回弹多不多），
 * 不回写批次本身；汇总单趟过完即冻结，后续改动样本不影响已出快照。
 *
 * 〔空输入口径〕批次为 0 时各计数 / 极值记 0，平均初速度返 null——空批次没有
 * 可平均的初速度，留 0 会跟「初速度真为 0」的批次混在一起。
 */

/**
 * 批次内一次甩手的可统计样本；由接线层把衰减、回弹、接管回执折算成本记录。
 *
 * @property v0 初速度（带符号）。
 * @property distance 本次总滑行距离（带符号）。
 * @property clamped 保留比 / 阈值被钳制。
 * @property still 初速度为 0。
 * @property settled 低速判停。
 * @property capped 过冲被上限钳制。
 * @property noBounce 未越过边界、无回弹。
 * @property absorbed 接管后惯性散尽。
 * @property overshoot 本次过冲位移（带符号）。
 * @property residual 本次接管残余位移（带符号）。
 */
data class FlingSample(
    val v0: Double,
    val distance: Double,
    val clamped: Boolean = false,
    val still: Boolean = false,
    val settled: Boolean = false,
    val capped: Boolean = false,
    val noBounce: Boolean = false,
    val absorbed: Boolean = false,
    val overshoot: Double = 0.0,
    val residual: Double = 0.0,
)

/**
 * 批次盘点快照。
 *
 * @property count 批次样本数。
 * @property clampedCount 标记 clamped 命中次数。
 * @property stillCount 标记 still 命中次数。
 * @property settledCount 标记 settled 命中次数。
 * @property cappedCount 标记 capped 命中次数。
 * @property noBounceCount 标记 noBounce 命中次数。
 * @property absorbedCount 标记 absorbed 命中次数。
 * @property totalDistance 总滑行距离（带符号求和）。
 * @property averageV0 平均初速度；空批次返 null。
 * @property maxOvershoot 最大过冲绝对值；空批次记 0.0。
 * @property maxResidual 最大残余位移绝对值；空批次记 0.0。
 */
data class FlingStats(
    val count: Int,
    val clampedCount: Int,
    val stillCount: Int,
    val settledCount: Int,
    val cappedCount: Int,
    val noBounceCount: Int,
    val absorbedCount: Int,
    val totalDistance: Double,
    val averageV0: Double?,
    val maxOvershoot: Double,
    val maxResidual: Double,
) {
    companion object {
        /** 单趟汇总样本；非有限值按 0 收口，不抛异常。 */
        fun of(samples: List<FlingSample>): FlingStats {
            if (samples.isEmpty()) {
                return FlingStats(
                    count = 0,
                    clampedCount = 0,
                    stillCount = 0,
                    settledCount = 0,
                    cappedCount = 0,
                    noBounceCount = 0,
                    absorbedCount = 0,
                    totalDistance = 0.0,
                    averageV0 = null,
                    maxOvershoot = 0.0,
                    maxResidual = 0.0,
                )
            }

            var v0Sum = 0.0
            var distanceSum = 0.0
            var maxOvershoot = 0.0
            var maxResidual = 0.0
            var clamped = 0
            var still = 0
            var settled = 0
            var capped = 0
            var noBounce = 0
            var absorbed = 0

            for (sample in samples) {
                val safeV0 = if (sample.v0.isFinite()) sample.v0 else 0.0
                val safeDistance = if (sample.distance.isFinite()) sample.distance else 0.0
                val safeOvershoot = if (sample.overshoot.isFinite()) sample.overshoot else 0.0
                val safeResidual = if (sample.residual.isFinite()) sample.residual else 0.0

                v0Sum += safeV0
                distanceSum += safeDistance
                maxOvershoot = maxOf(maxOvershoot, abs(safeOvershoot))
                maxResidual = maxOf(maxResidual, abs(safeResidual))
                if (sample.clamped) clamped++
                if (sample.still) still++
                if (sample.settled) settled++
                if (sample.capped) capped++
                if (sample.noBounce) noBounce++
                if (sample.absorbed) absorbed++
            }

            return FlingStats(
                count = samples.size,
                clampedCount = clamped,
                stillCount = still,
                settledCount = settled,
                cappedCount = capped,
                noBounceCount = noBounce,
                absorbedCount = absorbed,
                totalDistance = distanceSum,
                averageV0 = v0Sum / samples.size,
                maxOvershoot = maxOvershoot,
                maxResidual = maxResidual,
            )
        }
    }
}
