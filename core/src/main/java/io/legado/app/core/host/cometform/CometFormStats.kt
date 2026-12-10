package io.legado.app.core.host.cometform

import kotlin.math.max

/**
 * 轨迹统计快照。
 * 为什么用 data class：Stats 不手写 copy/equals/hashCode，交给编译器生成；
 * snapshot() 恒返回自身，便于上层把宿主状态转成不可变快照存档。
 */
data class CometFormStats(
    val sampleCount: Int,
    val meanBrightness: Double,
    val peakToMeanRatio: Double,
    val visibleDuration: Double,
    val longestRunSec: Double,
    val fitAvailable: Boolean,
    val qualityTag: String
) {
    /** 快照恒等返回：统计值已在构造时定型，后续不再随宿主变化。 */
    fun snapshot(): CometFormStats = this

    companion object {
        /** 空态兜底：全部计数与标度置零，质量标签写死为无观测。 */
        val Empty = CometFormStats(
            sampleCount = 0,
            meanBrightness = 0.0,
            peakToMeanRatio = 0.0,
            visibleDuration = 0.0,
            longestRunSec = 0.0,
            fitAvailable = false,
            qualityTag = "无观测"
        )
    }
}

/** 统计计算器：从宿主状态派生快照，纯函数、无副作用。 */
class CometFormStatsCalculator {

    /** 汇总 Ready 状态；floor 与分析时使用的可见下限保持一致，保证口径统一。 */
    fun summarize(state: CometFormState, floor: Double): CometFormStats {
        if (state is CometFormState.Empty) {
            return CometFormStats.Empty
        }
        val ready = state as CometFormState.Ready
        if (ready.samples.isEmpty()) {
            return CometFormStats.Empty
        }
        // 兜底态会原样保留含 NaN/无穷的采样（供溯源），求均值与连续段前先剔非有限值，避免脏值污染汇总。
        val finiteSamples = ready.samples.filter { it.t.isFinite() && it.brightness.isFinite() }
        if (finiteSamples.isEmpty()) {
            return CometFormStats.Empty
        }
        val mean = finiteSamples.map { it.brightness }.average()
        val ratio = if (mean > 1.0e-12) ready.peakBrightness / mean else 0.0
        val run = longestVisibleRun(finiteSamples, floor)
        val tag = qualityTag(ready.fit)
        return CometFormStats(
            sampleCount = finiteSamples.size,
            meanBrightness = mean,
            peakToMeanRatio = ratio,
            visibleDuration = ready.visibleDuration,
            longestRunSec = run,
            fitAvailable = ready.fit != null,
            qualityTag = tag
        )
    }

    /** 最长连续可见段：扫描亮度不低于下限的连续采样，取最长一段的首末时刻差。 */
    private fun longestVisibleRun(samples: List<CometObservation>, floor: Double): Double {
        var best = 0.0
        var start: CometObservation? = null
        var cursor: CometObservation? = null
        for (obs in samples) {
            if (obs.brightness >= floor) {
                if (start == null) {
                    start = obs
                }
                cursor = obs
            } else {
                if (start != null && cursor != null) {
                    best = max(best, cursor.t - start.t)
                }
                start = null
                cursor = null
            }
        }
        if (start != null && cursor != null) {
            best = max(best, cursor.t - start.t)
        }
        return best
    }

    /** 质量标签按残差均方根分档：近零为直线贴合，中等为轻度漂移，过大为轨迹发散。 */
    private fun qualityTag(fit: CometTrajectoryFit?): String {
        if (fit == null) {
            return "样本不足"
        }
        return when {
            fit.rmsResidual < 1.0e-9 -> "直线贴合"
            fit.rmsResidual < 5.0 -> "轻度漂移"
            else -> "轨迹发散"
        }
    }

    /** 峰值超额倍数：比值减一即为超出平均亮度的幅度，负值说明峰值未高于均值，按零截断。 */
    fun peakExcess(stats: CometFormStats): Double = max(0.0, stats.peakToMeanRatio - 1.0)
}
