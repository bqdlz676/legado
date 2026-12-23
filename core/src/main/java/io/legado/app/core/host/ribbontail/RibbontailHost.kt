package io.legado.app.core.host.ribbontail

import kotlin.math.abs

/**
 * 丝带尾摆几何迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，末端偏移、折点数与最大偏移量
 * 收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型、只用整数几何）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 相位 0–360 整数度归一到 0–359，三角函数走 30 度分段整数查表，不取浮点。
 * - ② 末端偏移 = 丝带长度乘查表余弦 / 正弦再折千分比，水平 / 竖直各出一个整数像素值。
 * - ③ 折点数 = 长度 / 折段长，摆幅过半程再加一折，封顶 12。
 * - ④ 最大偏移量等于丝带长度；长度为零出 Empty 全零快照。
 * - ⑤ 过短或相位越界落 Degraded；长度为负进 Failed，Failed 后事件一律拒入。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；时间由 nowMs 入参注入，不读系统时钟。
 */
class RibbontailHost {

    /** 正弦千分比查表：0/30/60/90/120/150/180/210/240/270/300/330/360 度。 */
    private val sinTable = intArrayOf(0, 500, 866, 1000, 866, 500, 0, -500, -866, -1000, -866, -500, 0)

    /** 低于该长度视为过短尾摆，降级可用。 */
    private val minLength = 8

    /** 每折对应长度，整数像素。 */
    private val foldSegment = 32

    /** 折点数硬封顶，防止超长丝带摊出无限多折。 */
    private val maxFolds = 12

    /** 当前几何快照（不可变，外部只读）。 */
    var state: TailSnapshot = TailSnapshot(0, 0, 0, 0, 0, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbontailStage = RibbontailStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbontailMark = RibbontailMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbontailStats = RibbontailStats.Empty
        private set

    /** 是否已评估过一次几何。 */
    private var assessed: Boolean = false

    /** 上一次快照是否来自回落分支，供幂等比对使用。 */
    private var lastDegraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbontailEvent): TailSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbontailEvent.Assess -> onAssess(event.length, event.phaseDeg, event.nowMs)
            RibbontailEvent.Reset -> onReset()
        }
    }

    private fun onAssess(length: Int, phaseDeg: Int, nowMs: Long): TailSnapshot {
        if (stage == RibbontailStage.Failed) {
            return reject()
        }
        if (length < 0) {
            fail("丝带长度为负：$length")
            return state
        }

        val phase = normalizePhase(phaseDeg)
        val phaseOutOfRange = phaseDeg < 0 || phaseDeg > 360

        if (length == 0) {
            val snap = TailSnapshot(0, phase, 0, 0, 0, 0)
            publishState(snap, RibbontailStage.Empty, degraded = false, nowMs)
            lastMark = RibbontailMark.PLAIN
            return state
        }

        val short = length < minLength
        val degraded = short || phaseOutOfRange
        val snap = compute(length, phase)

        if (assessed && snap == state && degraded == lastDegraded) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbontailMark.IDEMPOTENT
            return state
        }

        publishState(snap, if (degraded) RibbontailStage.Degraded else RibbontailStage.Ready, degraded, nowMs)
        lastMark = if (degraded) RibbontailMark.INVALID else RibbontailMark.PLAIN
        return state
    }

    /** 几何计算：查表取千分比正弦 / 余弦，折点按长度与摆幅分段。 */
    private fun compute(length: Int, phase: Int): TailSnapshot {
        val s = sinPermille(phase)
        val c = cosPermille(phase)
        val offsetX = length * c / 1000
        val offsetY = length * s / 1000
        val baseFolds = length / foldSegment
        val bendFold = if (abs(s) >= 700) 1 else 0
        val folds = (baseFolds + bendFold).coerceIn(0, maxFolds)
        return TailSnapshot(length, phase, offsetX, offsetY, folds, length)
    }

    /** 相位归一到 0–359 整数度；越界值由调用方标记回落。 */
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

    private fun onReset(): TailSnapshot {
        assessed = false
        lastDegraded = false
        state = TailSnapshot(0, 0, 0, 0, 0, 0)
        stage = RibbontailStage.Empty
        reason = ""
        lastMark = RibbontailMark.PLAIN
        return state
    }

    private fun publishState(snap: TailSnapshot, next: RibbontailStage, degraded: Boolean, nowMs: Long) {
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

    private fun reject(): TailSnapshot {
        lastMark = RibbontailMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbontailStage.Failed
        lastMark = RibbontailMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
