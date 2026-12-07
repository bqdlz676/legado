package io.legado.app.core.host.inkcochineal2

import kotlin.math.min

/**
 * 胭脂虫红状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，虫红份 / 锡媒钳制、
 * 洋红鲜度折算与偏橙判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① scaleParts 钳到 [0, 20]，越界计 clamped。
 * - ② tinMordant 钳到 [0, 1]，越界计 clamped。
 * - ③ brilliance = min(1, 份/20×0.7 + 锡媒×0.3)，再钳到 [0, 1]。
 * - ④ tinMordant > 0.65f 时 orangey=true，计 orangey。
 * - ⑤ 同份同锡媒幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / orangey）/ Empty（未设虫红）/ Failed。
 */
class Inkcochineal2Host {

    private companion object {

        /** 虫红份下限（判据①）。 */
        const val SCALE_MIN = 0

        /** 虫红份上限（判据①）。 */
        const val SCALE_MAX = 20

        /** 份数折算基准：20 份时份数项为 1（判据③）。 */
        const val SCALE_BASE = 20f

        /** 份数项权重（判据③）。 */
        const val SCALE_WEIGHT = 0.7f

        /** 锡媒量下限（判据②）。 */
        const val TIN_MIN = 0f

        /** 锡媒量上限（判据②）。 */
        const val TIN_MAX = 1f

        /** 锡媒项权重（判据③）。 */
        const val TIN_WEIGHT = 0.3f

        /** 偏橙闸门：锡媒量严格大于 0.65 才计入偏橙（判据④）。 */
        const val ORANGE_GATE = 0.65f

        /** 鲜度下限（判据③）。 */
        const val BRILL_MIN = 0f

        /** 鲜度上限（判据③）。 */
        const val BRILL_MAX = 1f
    }

    /** 当前虫红快照（不可变，外部只读）。 */
    var state: Cochineal2State = Cochineal2State(
        spec = Cochineal2Spec(scaleParts = SCALE_MIN, tinMordant = TIN_MIN),
        brilliance = 0f,
        orangey = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkcochineal2Stage = Inkcochineal2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkcochineal2Mark = Inkcochineal2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkcochineal2Stats = Inkcochineal2Stats.Empty
        private set

    /** 当前虫红份（已钳制）。 */
    private var scales: Int = SCALE_MIN

    /** 当前锡媒量（已钳制）。 */
    private var tin: Float = TIN_MIN

    /** 是否已设虫红份（判据⑥ Empty 口径）。 */
    private var scalesKnown: Boolean = false

    /** 当前偏橙标记（快照回读）。 */
    private var orangey: Boolean = false

    /** 当前洋红鲜度（快照回读）。 */
    private var brilliance: Float = 0f

    /** 上一条原始份数；用于判据⑤幂等比对。 */
    private var rawScales: Int? = null

    /** 上一条原始锡媒；用于判据⑤幂等比对。 */
    private var rawTin: Float? = null

    /** 降级置位：发生过 clamped / orangey 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkcochineal2Event): Cochineal2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkcochineal2Event.SetScales -> onSetScales(event.n)
            is Inkcochineal2Event.SetTin -> onSetTin(event.v)
            Inkcochineal2Event.Reset -> onReset()
        }
    }

    private fun onSetScales(n: Int): Cochineal2State {
        if (stage == Inkcochineal2Stage.Failed) {
            return reject()
        }
        scalesKnown = true

        // 判据⑤：连续同份同锡媒幂等，早退不改状态，避免重复累加偏橙 / 钳制计数。
        val idempotent = rawScales != null && rawScales == n && rawTin != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcochineal2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SCALE_MIN || n > SCALE_MAX
        scales = n.coerceIn(SCALE_MIN, SCALE_MAX)
        rawScales = n

        recomputeBrilliance()
        // 偏橙由锡媒闸门判定：份数事件只回读快照标记，不重复累计偏橙计数，避免同态双计。
        orangey = tin > ORANGE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcochineal2Mark.CLAMPED
            }
            orangey -> {
                degraded = true
                stats = stats.copy(orangeyCount = stats.orangeyCount + 1)
                lastMark = Inkcochineal2Mark.ORANGEY
            }
            else -> lastMark = Inkcochineal2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTin(v: Float): Cochineal2State {
        if (stage == Inkcochineal2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设虫红份时锡媒上报被拒，快照保持 Empty。
        if (!scalesKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("锡媒量非有限值：$v")
            return state
        }

        // 判据⑤：连续同锡媒同份幂等，早退不改状态。
        val idempotent = rawScales != null && rawTin != null && rawTin == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcochineal2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TIN_MIN || v > TIN_MAX
        tin = v.coerceIn(TIN_MIN, TIN_MAX)
        rawTin = v

        recomputeBrilliance()
        orangey = tin > ORANGE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcochineal2Mark.CLAMPED
            }
            orangey -> {
                degraded = true
                stats = stats.copy(orangeyCount = stats.orangeyCount + 1)
                lastMark = Inkcochineal2Mark.ORANGEY
            }
            else -> lastMark = Inkcochineal2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：brilliance = min(1, 份/20×0.7 + 锡媒×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBrilliance() {
        val scalePart = scales.toFloat() / SCALE_BASE * SCALE_WEIGHT
        val tinPart = tin * TIN_WEIGHT
        val rawBrilliance = scalePart + tinPart
        brilliance = min(BRILL_MAX, rawBrilliance.coerceIn(BRILL_MIN, BRILL_MAX))
    }

    private fun onReset(): Cochineal2State {
        scales = SCALE_MIN
        tin = TIN_MIN
        scalesKnown = false
        orangey = false
        brilliance = 0f
        rawScales = null
        rawTin = null
        degraded = false
        stage = Inkcochineal2Stage.Empty
        reason = null
        lastMark = Inkcochineal2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkcochineal2Stage.Failed) {
            return
        }
        stage = when {
            !scalesKnown -> Inkcochineal2Stage.Empty
            degraded -> Inkcochineal2Stage.Degraded
            else -> Inkcochineal2Stage.Ready
        }
    }

    private fun reject(): Cochineal2State {
        lastMark = Inkcochineal2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkcochineal2Stage.Failed
        lastMark = Inkcochineal2Mark.INVALID
    }

    private fun publish(): Cochineal2State {
        state = Cochineal2State(
            spec = Cochineal2Spec(scaleParts = scales, tinMordant = tin),
            brilliance = brilliance,
            orangey = orangey,
        )
        return state
    }
}
