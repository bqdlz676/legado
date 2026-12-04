package io.legado.app.core.text.layout.spring2

import kotlin.math.abs

/** 稳定裁决结果（不可变）。 */
data class SettleResult(
    val settled: Boolean,
    val timedOut: Boolean,
    val overshoot: Boolean,
    val settleTime: Double,
    val peakProgress: Double,
)

/**
 * 稳定判据：位移阈值 + 速度阈值双满足才算落定；兜底时长超时记 timedOut，直接落终点。
 *
 * 为什么双阈值：单看位移会把仍在缓慢滑动的慢段误判成停；单看速度会把停在半路的
 * 静止点误判成落定。两者同时满足，才归为稳定。
 */
class Settle {

    /**
     * 对一条已采样轨迹做稳定裁决。
     *
     * 采样点列为空（步长非法）时无可观测轨迹，按超时兜底，不抛空指针。
     */
    fun analyze(sample: SampleResult): SettleResult {
        val points = sample.points
        if (points.isEmpty()) {
            return SettleResult(
                settled = false,
                timedOut = true,
                overshoot = false,
                settleTime = DEFAULT_MAX_DURATION,
                peakProgress = 0.0,
            )
        }
        var peak = points.first().progress
        var settleAt = -1.0
        for (i in points.indices) {
            val p = points[i].progress
            if (p > peak) peak = p
            val velocity = if (i == 0) {
                0.0
            } else {
                val dt = points[i].time - points[i - 1].time
                if (dt > 0.0) (p - points[i - 1].progress) / dt else 0.0
            }
            if (settleAt < 0.0 &&
                abs(1.0 - p) <= POSITION_THRESHOLD &&
                abs(velocity) <= VELOCITY_THRESHOLD
            ) {
                settleAt = points[i].time
            }
        }
        val overshoot = peak > 1.0 + OVERSHOOT_RATIO
        return if (settleAt >= 0.0) {
            SettleResult(settled = true, timedOut = false, overshoot = overshoot,
                settleTime = settleAt, peakProgress = peak)
        } else {
            // 兜底：未在窗口内落定，记 timedOut，稳定时长记满窗口，终点交接线层直接落位。
            SettleResult(settled = false, timedOut = true, overshoot = overshoot,
                settleTime = DEFAULT_MAX_DURATION, peakProgress = peak)
        }
    }

    companion object {
        // 位移阈值 1%：归一行程内偏差低于百分之一，肉眼已读为落定；再松会把慢漂移误判成停。
        const val POSITION_THRESHOLD: Double = 0.01

        // 速度阈值 0.02/秒：归一 0..1 尺度上，低于此速单帧内位移不可察；单看位移会漏掉仍在滑动的慢段。
        const val VELOCITY_THRESHOLD: Double = 0.02

        // 兜底 2s：翻页 / 面板弹出超过两秒即被感知为卡顿；硬顶防止极弱阻尼弹簧一直振荡不收敛。
        const val DEFAULT_MAX_DURATION: Double = 2.0

        // 过冲 5%：进度越过终点 5% 以上才记 overshoot；小于此量混入弹簧自然回弹，肉眼不辨。
        const val OVERSHOOT_RATIO: Double = 0.05
    }
}
