package io.legado.app.core.host.ribbonsway

import kotlin.math.abs

/**
 * 丝带摆动阻尼迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，当前摆角、角速度与静止标记
 * 收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型、只用整数几何）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 时间进度由 startMs / nowMs 入参相减得出，不读系统时钟；周期毫秒为整数。
 * - ② 阻尼按周期逐次百分比衰减，摆幅只做整数乘除；三角函数走 30 度分段整数查表。
 * - ③ 当前摆角 = 衰减后摆幅乘查表正弦 / 1000；角速度代理值 = 衰减后摆幅乘查表余弦 / 1000。
 * - ④ 静止阈 2 度：摆角与角速度绝对值都不超过 2 才标记静止。
 * - ⑤ 未到起始时刻落 Degraded，角度角速度归零；摆幅为零出 Empty；周期 / 摆幅 / 阻尼非法进 Failed。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；Failed 后事件一律拒入。
 */
class RibbonswayHost {

    /** 静止判定阈值，整数度。 */
    private val staticThreshold = 2

    /** 衰减步数硬封顶，防止超长时长下循环次数失控。 */
    private val maxDecaySteps = 32

    /** 正弦千分比查表：0/30/60/90/120/150/180/210/240/270/300/330/360 度。 */
    private val sinTable = intArrayOf(0, 500, 866, 1000, 866, 500, 0, -500, -866, -1000, -866, -500, 0)

    /** 当前摆动快照（不可变，外部只读）。 */
    var state: SwaySnapshot = SwaySnapshot(0, 0L, 0L, 0, 0, true)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonswayStage = RibbonswayStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonswayMark = RibbonswayMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonswayStats = RibbonswayStats.Empty
        private set

    /** 是否已评估过一次摆动。 */
    private var assessed: Boolean = false

    /** 上一次快照是否来自回落分支，供幂等比对使用。 */
    private var lastDegraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonswayEvent): SwaySnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonswayEvent.Assess -> onAssess(event.startMs, event.nowMs, event.amplitude, event.damping, event.periodMs)
            RibbonswayEvent.Reset -> onReset()
        }
    }

    private fun onAssess(startMs: Long, nowMs: Long, amplitude: Int, damping: Int, periodMs: Long): SwaySnapshot {
        if (stage == RibbonswayStage.Failed) {
            return reject()
        }
        if (periodMs <= 0) {
            fail("周期毫秒非正：$periodMs")
            return state
        }
        if (amplitude < 0) {
            fail("摆幅为负：$amplitude")
            return state
        }
        if (damping < 0 || damping > 100) {
            fail("阻尼越界：$damping")
            return state
        }

        if (amplitude == 0) {
            val snap = SwaySnapshot(0, periodMs, 0L, 0, 0, static = true)
            publishState(snap, RibbonswayStage.Empty, degraded = false, nowMs)
            lastMark = RibbonswayMark.PLAIN
            return state
        }

        val elapsed = nowMs - startMs
        if (elapsed < 0) {
            val snap = SwaySnapshot(amplitude, periodMs, elapsed, 0, 0, static = true)
            publishState(snap, RibbonswayStage.Degraded, degraded = true, nowMs)
            lastMark = RibbonswayMark.INVALID
            return state
        }

        val steps = (elapsed / periodMs).toInt().coerceAtMost(maxDecaySteps)
        val amp = decayAmplitude(amplitude, damping, steps)
        val phase = ((elapsed % periodMs) * 360L / periodMs).toInt()
        val s = sinPermille(phase)
        val c = cosPermille(phase)
        val angle = amp * s / 1000
        val velocity = amp * c / 1000
        val static = abs(angle) <= staticThreshold && abs(velocity) <= staticThreshold
        val snap = SwaySnapshot(amplitude, periodMs, elapsed, angle, velocity, static)

        if (assessed && snap == state) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonswayMark.IDEMPOTENT
            return state
        }

        publishState(snap, RibbonswayStage.Ready, degraded = false, nowMs)
        lastMark = RibbonswayMark.PLAIN
        return state
    }

    /** 逐周期衰减：每个周期摆幅乘 (100 - 阻尼) / 100，阻尼 0–100 为百分比，整数截断。 */
    private fun decayAmplitude(amplitude: Int, damping: Int, steps: Int): Int {
        var amp = amplitude
        repeat(steps) {
            amp = amp * (100 - damping) / 100
        }
        return amp
    }

    /** 相位归一到 0–359 整数度。 */
    private fun normalizePhase(phaseDeg: Int): Int {
        val wrapped = phaseDeg % 360
        return if (wrapped < 0) wrapped + 360 else wrapped
    }

    /** 正弦千分比：30 度一格线性插值，全程整数运算。 */
    private fun sinPermille(phase: Int): Int {
        val p = normalizePhase(phase)
        val slot = p / 30
        val frac = p % 30
        val a = sinTable[slot]
        val b = sinTable[slot + 1]
        return a + (b - a) * frac / 30
    }

    /** 余弦千分比：cos(θ) = sin(θ + 90)，复用同一张查表。 */
    private fun cosPermille(phase: Int): Int = sinPermille(phase + 90)

    private fun onReset(): SwaySnapshot {
        assessed = false
        lastDegraded = false
        state = SwaySnapshot(0, 0L, 0L, 0, 0, static = true)
        stage = RibbonswayStage.Empty
        reason = ""
        lastMark = RibbonswayMark.PLAIN
        return state
    }

    private fun publishState(snap: SwaySnapshot, next: RibbonswayStage, degraded: Boolean, nowMs: Long) {
        state = snap
        assessed = true
        lastDegraded = degraded
        stage = next
        stats = stats.copy(
            assessedCount = stats.assessedCount + 1,
            successCount = stats.successCount + 1,
            invalidCount = stats.invalidCount + if (degraded) 1 else 0,
            lastStamp = nowMs,
        )
    }

    private fun reject(): SwaySnapshot {
        lastMark = RibbonswayMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonswayStage.Failed
        lastMark = RibbonswayMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
