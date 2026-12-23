package io.legado.app.ui2.fx.budget

import io.legado.app.ui2.skin.model.SkinMotion

/**
 * 帧预算守卫：滑动窗口统计帧耗时，按连续超支触发粒子预算降档，稳住后再回升。
 *
 * 降档规则：
 *  - 连续 [OVER_STREAK] 帧评级为 Over，粒子预算从 `particleBudget` 降到 `particleBudgetLowEnd`；
 *  - 降档后保持 [RECOVER_MS] 毫秒，期间不再重复降档；到期后回升到常规预算；
 *  - 当帧实际可渲染粒子数由本守卫的 [allowance] 决定，渲染层不得另写死循环上限。
 *
 * 时间只经 [FrameClock] 读取；测试可注入假时钟快进，不做真实休眠。
 */
class BudgetGuard(
    private val budget: FrameBudget,
    private val motion: SkinMotion,
    private val clock: FrameClock = SystemFrameClock,
) {

    private val samples = ArrayDeque<Sample>()
    private var overStreak = 0
    private var downgraded = false
    private var downgradedAt = 0L

    /** 常规预算与低端预算都夹到 ≥1，保证 allowance 永不为 0。 */
    private val fullBudget = motion.particleBudget.coerceAtLeast(1)
    private val lowBudget = motion.particleBudgetLowEnd.coerceIn(1, fullBudget)

    /** 当前帧允许在场的粒子数；降档期返回低端预算，否则返回常规预算。 */
    fun allowance(): Int {
        recoverIfDue()
        return if (downgraded) lowBudget else fullBudget
    }

    /** 上报一帧耗时，更新滑动窗口与降档状态。 */
    fun onFrame(frameMs: Float) {
        val now = clock.nowMs()
        samples.addLast(Sample(now, frameMs))
        evict(now)
        when (budget.verdict(frameMs)) {
            FrameBudget.Level.Over -> {
                overStreak++
                if (overStreak >= OVER_STREAK && !downgraded) {
                    downgraded = true
                    downgradedAt = now
                }
            }
            FrameBudget.Level.Tight, FrameBudget.Level.OK -> overStreak = 0
        }
        recoverIfDue()
    }

    /** 窗口内平均帧耗时（ms）；空窗口返回 0f。 */
    fun averageFrameMs(): Float {
        evict(clock.nowMs())
        if (samples.isEmpty()) return 0f
        var sum = 0.0
        for (sample in samples) sum += sample.frameMs.toDouble()
        return (sum / samples.size).toFloat()
    }

    private fun evict(now: Long) {
        val cutoff = now - budget.windowMs.toLong()
        while (samples.isNotEmpty() && samples.first().timestamp < cutoff) {
            samples.removeFirst()
        }
    }

    private fun recoverIfDue() {
        if (downgraded && clock.nowMs() - downgradedAt >= RECOVER_MS) {
            downgraded = false
            overStreak = 0
        }
    }

    private data class Sample(val timestamp: Long, val frameMs: Float)

    companion object {
        /** 连续超支帧数阈值。 */
        const val OVER_STREAK = 3

        /** 降档后保持时长（ms），到期回升。 */
        const val RECOVER_MS = 2000L
    }
}
