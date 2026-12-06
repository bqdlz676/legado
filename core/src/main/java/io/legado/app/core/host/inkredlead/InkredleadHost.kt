package io.legado.app.core.host.inkredlead

import io.legado.app.core.host.inkredlead.InkredleadEvent
import io.legado.app.core.host.inkredlead.InkredleadMark
import io.legado.app.core.host.inkredlead.InkredleadStage
import io.legado.app.core.host.inkredlead.InkredleadStats
import io.legado.app.core.host.inkredlead.RedleadSpec
import io.legado.app.core.host.inkredlead.RedleadState

/**
 * 铅丹状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，细度与油比
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fineness 钳到 [0, 1]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ opacity = min(1, 细度 × 0.65 + 油比 × 0.35)，钳到 [0, 1]。
 * - ④ oilRatio > 0.7 时 effloresced=true，计 effloresced。
 * - ⑤ 连续相同细度 + 油比幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / effloresced）/ Empty（未设细度）/ Failed。
 */
class InkredleadHost {

    private companion object {
        /** 细度下限（判据①）。 */
        const val FINE_MIN = 0f

        /** 细度上限（判据①）。 */
        const val FINE_MAX = 1f

        /** 油比下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油比上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 细度折算权重（判据③）。 */
        const val FINE_WEIGHT = 0.65f

        /** 油比折算权重（判据③）。 */
        const val OIL_WEIGHT = 0.35f

        /** 返碱阈值：油比严格大于此值判返碱（判据④）。 */
        const val EFF_THRESHOLD = 0.7f

        /** 覆盖力下限（判据③）。 */
        const val OPAC_MIN = 0f

        /** 覆盖力上限（判据③）。 */
        const val OPAC_MAX = 1f
    }

    /** 当前丹料快照（不可变，外部只读）。 */
    var state: RedleadState = RedleadState(
        spec = RedleadSpec(fineness = FINE_MIN, oilRatio = OIL_MIN),
        opacity = OPAC_MIN,
        effloresced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkredleadStage = InkredleadStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkredleadMark = InkredleadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkredleadStats = InkredleadStats.Empty
        private set

    /** 当前细度（钳制后）。 */
    private var fineness: Float = FINE_MIN

    /** 当前油比（钳制后）。 */
    private var oilRatio: Float = OIL_MIN

    /** 是否已携入细度信息（判据⑥ Empty 口径）。 */
    private var fineKnown: Boolean = false

    /** 当前是否返碱（判据④）。 */
    private var effloresced: Boolean = false

    /** 当前覆盖力（判据③）。 */
    private var opacity: Float = OPAC_MIN

    /** 上一条原始细度；用于判据⑤幂等比对。 */
    private var lastRawFine: Float? = null

    /** 上一条原始油比；用于判据⑤幂等比对。 */
    private var lastRawOil: Float? = null

    /** 降级置位：发生过 clamped / effloresced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkredleadEvent): RedleadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkredleadEvent.SetFine -> onSetFine(event.v)
            is InkredleadEvent.SetOil -> onSetOil(event.v)
            is InkredleadEvent.Reset -> onReset()
        }
    }

    private fun onSetFine(v: Float): RedleadState {
        if (stage == InkredleadStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("丹粉细度非有限值：$v")
            return state
        }
        // 首条携入细度信息的事件落地后，丹况视为已知。
        fineKnown = true

        // 判据⑤：连续相同细度 + 油比幂等，不改状态。
        if (lastRawFine != null && lastRawFine == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkredleadMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < FINE_MIN || v > FINE_MAX
        fineness = v.coerceIn(FINE_MIN, FINE_MAX)
        lastRawFine = v

        applyDerived()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (effloresced) {
            degraded = true
            stats = stats.copy(efflorescedCount = stats.efflorescedCount + 1)
        }
        lastMark = when {
            clamped -> InkredleadMark.CLAMPED
            effloresced -> InkredleadMark.EFFLORESCED
            else -> InkredleadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(v: Float): RedleadState {
        if (stage == InkredleadStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("油性媒材比例非有限值：$v")
            return state
        }
        // 判据⑥：未设细度时油比动作被拒，快照保持空态。
        if (!fineKnown) {
            return reject()
        }

        // 判据⑤：连续相同细度 + 油比幂等，不改状态。
        if (lastRawOil != null && lastRawOil == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkredleadMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < OIL_MIN || v > OIL_MAX
        oilRatio = v.coerceIn(OIL_MIN, OIL_MAX)
        lastRawOil = v

        applyDerived()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (effloresced) {
            degraded = true
            stats = stats.copy(efflorescedCount = stats.efflorescedCount + 1)
        }
        lastMark = when {
            clamped -> InkredleadMark.CLAMPED
            effloresced -> InkredleadMark.EFFLORESCED
            else -> InkredleadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 由钳制后的细度 / 油比重算返碱与覆盖力（判据③④）。 */
    private fun applyDerived() {
        effloresced = oilRatio > EFF_THRESHOLD
        val finePart = fineness * FINE_WEIGHT
        val oilPart = oilRatio * OIL_WEIGHT
        opacity = minOf(OPAC_MAX, finePart + oilPart).coerceIn(OPAC_MIN, OPAC_MAX)
    }

    private fun onReset(): RedleadState {
        fineness = FINE_MIN
        oilRatio = OIL_MIN
        fineKnown = false
        effloresced = false
        opacity = OPAC_MIN
        lastRawFine = null
        lastRawOil = null
        degraded = false
        stage = InkredleadStage.Empty
        reason = null
        lastMark = InkredleadMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkredleadStage.Failed) {
            return
        }
        stage = when {
            !fineKnown -> InkredleadStage.Empty
            degraded -> InkredleadStage.Degraded
            else -> InkredleadStage.Ready
        }
    }

    private fun reject(): RedleadState {
        lastMark = InkredleadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkredleadStage.Failed
        lastMark = InkredleadMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): RedleadState {
        state = RedleadState(
            spec = RedleadSpec(fineness = fineness, oilRatio = oilRatio),
            opacity = opacity,
            effloresced = effloresced,
        )
        return state
    }
}
