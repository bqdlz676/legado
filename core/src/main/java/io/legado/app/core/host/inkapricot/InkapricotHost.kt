package io.legado.app.core.host.inkapricot

import io.legado.app.core.host.inkapricot.ApricotSpec
import io.legado.app.core.host.inkapricot.ApricotState
import io.legado.app.core.host.inkapricot.InkapricotEvent
import io.legado.app.core.host.inkapricot.InkapricotMark
import io.legado.app.core.host.inkapricot.InkapricotStage
import io.legado.app.core.host.inkapricot.InkapricotStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 墨杏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，果数 / 墨密钳制、
 * 疏密折算与堆叠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fruitCount 钳到 [1, 12]，越界计 clamped。
 * - ② dotDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ balance = min(1, (1 − |fruitCount−5|/7) × 0.6 + (1 − dotDensity) × 0.4)，钳到 [0, 1]。
 * - ④ dotDensity > 0.85 时 piled=true，计 piled。
 * - ⑤ 同果数同墨密幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / piled）/ Empty（未设杏果）/ Failed。
 */
class InkapricotHost {

    private companion object {
        /** 果数下限（判据①）。 */
        const val FRUIT_MIN = 1

        /** 果数上限（判据①）。 */
        const val FRUIT_MAX = 12

        /** 墨密下限（判据②）。 */
        const val DOT_MIN = 0f

        /** 墨密上限（判据②）。 */
        const val DOT_MAX = 1f

        /** 果数理想值（判据③）。 */
        const val FRUIT_IDEAL = 5

        /** 果数离差满档跨度（判据③）。 */
        const val FRUIT_SPREAD = 7f

        /** 果数项权重（判据③）。 */
        const val FRUIT_WEIGHT = 0.6f

        /** 墨密项权重（判据③）。 */
        const val DOT_WEIGHT = 0.4f

        /** 得宜度下限（判据③）。 */
        const val BALANCE_MIN = 0f

        /** 得宜度上限（判据③）。 */
        const val BALANCE_MAX = 1f

        /** 堆叠墨密闸门：严格大于才堆叠（判据④）。 */
        const val PILE_DOT_MIN = 0.85f
    }

    /** 当前墨杏快照（不可变，外部只读）。 */
    var state: ApricotState = ApricotState(
        spec = ApricotSpec(fruitCount = 0, dotDensity = 0f),
        balance = 0f,
        piled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkapricotStage = InkapricotStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkapricotMark = InkapricotMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkapricotStats = InkapricotStats.Empty
        private set

    /** 当前果数（已钳制）。 */
    private var fruitCount: Int = 0

    /** 当前墨密（已钳制）。 */
    private var dot: Float = 0f

    /** 是否已设杏果（判据⑥ Empty 口径）。 */
    private var fruitKnown: Boolean = false

    /** 当前堆叠标记（快照回读）。 */
    private var piled: Boolean = false

    /** 当前得宜度（快照回读）。 */
    private var balance: Float = 0f

    /** 上一条原始果数；用于判据⑤幂等比对。 */
    private var rawFruit: Int? = null

    /** 上一条原始墨密；用于判据⑤幂等比对。 */
    private var rawDot: Float? = null

    /** 降级置位：发生过 clamped / piled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkapricotEvent): ApricotState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkapricotEvent.SetFruits -> onSetFruits(event.n)
            is InkapricotEvent.SetDot -> onSetDot(event.d)
            InkapricotEvent.Reset -> onReset()
        }
    }

    private fun onSetFruits(n: Int): ApricotState {
        if (stage == InkapricotStage.Failed) {
            return reject()
        }
        fruitKnown = true

        // 判据⑤：连续同果数同墨密幂等，早退不改状态，避免重复累加堆叠 / 钳制计数。
        val idempotent = rawFruit != null && rawFruit == n &&
            rawDot != null && rawDot == dot
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkapricotMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < FRUIT_MIN || n > FRUIT_MAX
        fruitCount = n.coerceIn(FRUIT_MIN, FRUIT_MAX)
        rawFruit = n
        rawDot = dot

        recomputeBalance()
        piled = dot > PILE_DOT_MIN
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkapricotMark.CLAMPED
            }
            piled -> {
                degraded = true
                stats = stats.copy(piledCount = stats.piledCount + 1)
                lastMark = InkapricotMark.PILED
            }
            else -> lastMark = InkapricotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDot(d: Float): ApricotState {
        if (stage == InkapricotStage.Failed) {
            return reject()
        }
        // 判据⑥：未设杏果时墨密上报被拒，快照保持 Empty。
        if (!fruitKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨密非有限值：$d")
            return state
        }

        // 判据⑤：连续同墨密同果数幂等，早退不改状态。
        val idempotent = rawFruit != null && rawDot != null && rawDot == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkapricotMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DOT_MIN || d > DOT_MAX
        dot = d.coerceIn(DOT_MIN, DOT_MAX)
        rawDot = d

        recomputeBalance()
        piled = dot > PILE_DOT_MIN
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkapricotMark.CLAMPED
            }
            piled -> {
                degraded = true
                stats = stats.copy(piledCount = stats.piledCount + 1)
                lastMark = InkapricotMark.PILED
            }
            else -> lastMark = InkapricotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ApricotState {
        fruitCount = 0
        dot = 0f
        fruitKnown = false
        piled = false
        balance = 0f
        rawFruit = null
        rawDot = null
        degraded = false
        stage = InkapricotStage.Empty
        reason = null
        lastMark = InkapricotMark.PLAIN
        return publish()
    }

    /** 判据③：果数离差项 ×0.6 + 墨密项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeBalance() {
        val fruitGap = abs(fruitCount - FRUIT_IDEAL).toFloat() / FRUIT_SPREAD
        val fruitPart = (1f - fruitGap) * FRUIT_WEIGHT
        val dotPart = (1f - dot) * DOT_WEIGHT
        val rawBalance = fruitPart + dotPart
        balance = min(BALANCE_MAX, rawBalance.coerceIn(BALANCE_MIN, BALANCE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkapricotStage.Failed) {
            return
        }
        stage = when {
            !fruitKnown -> InkapricotStage.Empty
            degraded -> InkapricotStage.Degraded
            else -> InkapricotStage.Ready
        }
    }

    private fun reject(): ApricotState {
        lastMark = InkapricotMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkapricotStage.Failed
        lastMark = InkapricotMark.INVALID
    }

    private fun publish(): ApricotState {
        state = ApricotState(
            spec = ApricotSpec(fruitCount = fruitCount, dotDensity = dot),
            balance = balance,
            piled = piled,
        )
        return state
    }
}
