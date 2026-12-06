package io.legado.app.core.emptystate.skeleton.pulse

/**
 * 脉冲时间线：给定 `nowMs` 求当前相位与不透明度。
 *
 * 为什么时刻由入参注入：纯 JVM 层不碰系统钟，上层持有时钟喂回 `nowMs: Long`，本类才可单测
 * 复现。相位按周期取模落到 [0,1)；负时刻钳 0，不把负模运算带进浮点求值。
 */
object PulseTimeline {

    /**
     * 当前相位 ∈ [0,1)：`nowMs` 按周期取模后除以周期。
     * 负时刻钳 0；周期经规格归一，不会出现除零。
     */
    fun phase(nowMs: Long, spec: PulseSpec): Float {
        val s = spec.normalized()
        val t = nowMs.coerceAtLeast(0L)
        return (t % s.periodMs).toFloat() / s.periodMs
    }

    /**
     * 当前不透明度：相位经缓动档插值到规格的谷底 / 峰顶之间。
     * 结果恒在 [minAlpha, maxAlpha] 闭区间内。
     */
    fun alpha(nowMs: Long, spec: PulseSpec): Float {
        val s = spec.normalized()
        val p = phase(nowMs, s)
        val eased = ease(p, s.ease)
        return s.minAlpha + (s.maxAlpha - s.minAlpha) * eased
    }

    /** 三档缓动；输入相位已在 [0,1)，输出夹进 [0,1]。 */
    private fun ease(p: Float, kind: PulseEase): Float = when (kind) {
        PulseEase.Linear -> p.coerceIn(0f, 1f)
        PulseEase.EaseOut -> (1f - (1f - p) * (1f - p)).coerceIn(0f, 1f)
        PulseEase.EaseInOut -> (p * p * (3f - 2f * p)).coerceIn(0f, 1f)
    }
}
