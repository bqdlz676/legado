package io.legado.app.core.host.inkruddle

import io.legado.app.core.host.inkruddle.RuddleSpec
import io.legado.app.core.host.inkruddle.RuddleState
import io.legado.app.core.host.inkruddle.InkruddleEvent
import io.legado.app.core.host.inkruddle.InkruddleMark
import io.legado.app.core.host.inkruddle.InkruddleStage
import io.legado.app.core.host.inkruddle.InkruddleStats
import kotlin.math.min

/**
 * 赭石墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉量 / 黏度钳制、
 * 沉稳度折算与沉渣判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ochrePowderG 钳到 [0, 80]，越界计 clamped。
 * - ② glueViscosity 钳到 [0, 1]，越界计 clamped。
 * - ③ earthTone = min(1, 赭粉/80×0.6 + (1 − 黏度)×0.4)，钳到 [0, 1]。
 * - ④ glueViscosity < 0.2 时 sediment=true，计 sediment。
 * - ⑤ 同粉同胶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sediment）/ Empty（未设赭粉）/ Failed。
 */
class InkruddleHost {

    private companion object {
        /** 赭粉下限（克，判据①）。 */
        const val POW_MIN = 0f

        /** 赭粉上限（克，判据①）。 */
        const val POW_MAX = 80f

        /** 粉量折算基准：80g 时粉量项为 1（判据③）。 */
        const val POW_BASE = 80f

        /** 黏度下限（判据②）。 */
        const val VISC_MIN = 0f

        /** 黏度上限（判据②）。 */
        const val VISC_MAX = 1f

        /** 粉量项权重（判据③）。 */
        const val POW_WEIGHT = 0.6f

        /** 黏度项权重（判据③）。 */
        const val VISC_WEIGHT = 0.4f

        /** 沉稳度下限（判据③）。 */
        const val TONE_MIN = 0f

        /** 沉稳度上限（判据③）。 */
        const val TONE_MAX = 1f

        /** 沉渣黏度闸门：黏度严格小于 0.2 才计入（判据④）。 */
        const val SEDIMENT_GATE = 0.2f
    }

    /** 当前墨料快照（不可变，外部只读）。 */
    var state: RuddleState = RuddleState(
        spec = RuddleSpec(ochrePowderG = POW_MIN, glueViscosity = VISC_MIN),
        earthTone = 0f,
        sediment = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkruddleStage = InkruddleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkruddleMark = InkruddleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkruddleStats = InkruddleStats.Empty
        private set

    /** 当前赭粉量（已钳制）。 */
    private var powder: Float = POW_MIN

    /** 当前胶液黏度（已钳制）。 */
    private var viscosity: Float = VISC_MIN

    /** 是否已设赭粉（判据⑥ Empty 口径）。 */
    private var powderKnown: Boolean = false

    /** 当前沉渣标记（快照回读）。 */
    private var sediment: Boolean = false

    /** 当前沉稳度（快照回读）。 */
    private var earthTone: Float = 0f

    /** 上一条原始粉量；用于判据⑤幂等比对。 */
    private var rawPowder: Float? = null

    /** 上一条原始黏度；用于判据⑤幂等比对。 */
    private var rawViscosity: Float? = null

    /** 降级置位：发生过 clamped / sediment 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkruddleEvent): RuddleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkruddleEvent.SetPowder -> onSetPowder(event.p)
            is InkruddleEvent.SetViscosity -> onSetViscosity(event.v)
            InkruddleEvent.Reset -> onReset()
        }
    }

    private fun onSetPowder(p: Float): RuddleState {
        if (stage == InkruddleStage.Failed) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("赭石粉量非有限值：$p")
            return state
        }
        powderKnown = true

        // 判据⑤：连续同粉同胶幂等，早退不改状态，避免重复累加沉渣 / 钳制计数。
        val idempotent = rawPowder != null && rawPowder == p && rawViscosity != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkruddleMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < POW_MIN || p > POW_MAX
        powder = p.coerceIn(POW_MIN, POW_MAX)
        rawPowder = p

        recomputeTone()
        // 沉渣只由黏度闸门决定：粉量事件只回读快照标记，不重复累计沉渣计数，避免同态双计。
        sediment = viscosity < SEDIMENT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkruddleMark.CLAMPED
        } else {
            lastMark = InkruddleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetViscosity(v: Float): RuddleState {
        if (stage == InkruddleStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶液黏度非有限值：$v")
            return state
        }
        // 判据⑥：未设赭粉时黏度上报被拒，快照保持 Empty。
        if (!powderKnown) {
            return reject()
        }

        // 判据⑤：连续同胶同粉幂等，早退不改状态。
        val idempotent = rawPowder != null && rawViscosity != null && rawViscosity == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkruddleMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < VISC_MIN || v > VISC_MAX
        viscosity = v.coerceIn(VISC_MIN, VISC_MAX)
        rawViscosity = v

        recomputeTone()
        sediment = viscosity < SEDIMENT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkruddleMark.CLAMPED
            }
            sediment -> {
                degraded = true
                stats = stats.copy(sedimentCount = stats.sedimentCount + 1)
                lastMark = InkruddleMark.SEDIMENT
            }
            else -> lastMark = InkruddleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉稳度 = min(1, 赭粉/80×0.6 + (1 − 黏度)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeTone() {
        val powderPart = powder / POW_BASE * POW_WEIGHT
        val viscPart = (1 - viscosity) * VISC_WEIGHT
        val rawTone = powderPart + viscPart
        earthTone = min(TONE_MAX, rawTone.coerceIn(TONE_MIN, TONE_MAX))
    }

    private fun onReset(): RuddleState {
        powder = POW_MIN
        viscosity = VISC_MIN
        powderKnown = false
        sediment = false
        earthTone = 0f
        rawPowder = null
        rawViscosity = null
        degraded = false
        stage = InkruddleStage.Empty
        reason = null
        lastMark = InkruddleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkruddleStage.Failed) {
            return
        }
        stage = when {
            !powderKnown -> InkruddleStage.Empty
            degraded -> InkruddleStage.Degraded
            else -> InkruddleStage.Ready
        }
    }

    private fun reject(): RuddleState {
        lastMark = InkruddleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkruddleStage.Failed
        lastMark = InkruddleMark.INVALID
    }

    private fun publish(): RuddleState {
        state = RuddleState(
            spec = RuddleSpec(ochrePowderG = powder, glueViscosity = viscosity),
            earthTone = earthTone,
            sediment = sediment,
        )
        return state
    }
}
