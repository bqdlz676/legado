package io.legado.app.core.host.inkcobalt3

import io.legado.app.core.host.inkcobalt3.Cobalt3Spec
import io.legado.app.core.host.inkcobalt3.Cobalt3State
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Event
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Mark
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Stage
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Stats

/**
 * 钴蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，熔块 / 钴比钳制与
 * 花斑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① frit 钳到 [0, 16]，越界计 clamped。
 * - ② cobaltRatio 钳到 [0, 1]，非有限浮点值（NaN / Inf）落 Failed 计 invalid。
 * - ③ royalBlue = min(1, 熔块/16×0.55 + 钴比×0.45)，再钳到 [0,1]。
 * - ④ cobaltRatio > 0.92f 时 streaky=true，计 streaky（0.92 不判）。
 * - ⑤ 同熔块同钴比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / streaky）/ Empty（未设熔块）/ Failed。
 */
class Inkcobalt3Host {

    private companion object {
        /** 熔块下限（判据①）。 */
        const val FRIT_MIN = 0

        /** 熔块上限（判据①）。 */
        const val FRIT_MAX = 16

        /** 熔块归一基准：16 块时熔块项为 1（判据③）。 */
        const val FRIT_BASE = 16f

        /** 熔块项权重（判据③）。 */
        const val FRIT_WEIGHT = 0.55f

        /** 钴比下限（判据②）。 */
        const val COBALT_MIN = 0f

        /** 钴比上限（判据②）。 */
        const val COBALT_MAX = 1f

        /** 钴比项权重（判据③）。 */
        const val COBALT_WEIGHT = 0.45f

        /** 花斑闸门：钴比严格大于此值判 streaky（判据④）。 */
        const val STREAKY_ABOVE = 0.92f

        /** 宝蓝调下限（判据③）。 */
        const val ROYAL_MIN = 0f

        /** 宝蓝调上限（判据③）。 */
        const val ROYAL_MAX = 1f
    }

    /** 当前钴蓝快照（不可变，外部只读）；未设熔块时规格为下限零值。 */
    var state: Cobalt3State = Cobalt3State(
        spec = Cobalt3Spec(frit = FRIT_MIN, cobaltRatio = COBALT_MIN),
        royalBlue = 0f,
        streaky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkcobalt3Stage = Inkcobalt3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkcobalt3Mark = Inkcobalt3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkcobalt3Stats = Inkcobalt3Stats.Empty
        private set

    /** 当前熔块数（已钳制）。 */
    private var frit: Int = FRIT_MIN

    /** 当前钴比（已钳制）。 */
    private var cobalt: Float = COBALT_MIN

    /** 是否已设熔块（判据⑥ Empty 口径）。 */
    private var fritKnown: Boolean = false

    /** 是否已设钴比；未设前不触发花斑回读，避免空数据误报。 */
    private var cobaltKnown: Boolean = false

    /** 当前花斑标记（快照回读）。 */
    private var streaky: Boolean = false

    /** 当前宝蓝调（快照回读）。 */
    private var royalBlue: Float = 0f

    /** 上一条原始熔块；用于判据⑤幂等比对。 */
    private var rawFrit: Int? = null

    /** 上一条原始钴比；用于判据⑤幂等比对。 */
    private var rawCobalt: Float? = null

    /** 降级置位：发生过 clamped / streaky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkcobalt3Event): Cobalt3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkcobalt3Event.SetFrit -> onSetFrit(event.n)
            is Inkcobalt3Event.SetCobalt -> onSetCobalt(event.v)
            Inkcobalt3Event.Reset -> onReset()
        }
    }

    private fun onSetFrit(n: Int): Cobalt3State {
        if (stage == Inkcobalt3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且熔块未变才幂等，早退不改状态，避免重复累加钳制 / 花斑计数。
        val idempotent = rawFrit != null && rawFrit == n && cobaltKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcobalt3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < FRIT_MIN || n > FRIT_MAX
        frit = n.coerceIn(FRIT_MIN, FRIT_MAX)
        rawFrit = n
        fritKnown = true

        recomputeRoyalBlue()
        // 判据④：次维钴比未上报时不据默认零值判花斑；齐套后按 false→true 跃迁落账一次。
        val wasStreaky = streaky
        val streakyNow = cobaltKnown && cobalt > STREAKY_ABOVE
        streaky = streakyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcobalt3Mark.CLAMPED
            }
            streakyNow -> {
                degraded = true
                if (!wasStreaky) {
                    stats = stats.copy(streakyCount = stats.streakyCount + 1)
                }
                lastMark = Inkcobalt3Mark.STREAKY
            }
            else -> lastMark = Inkcobalt3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCobalt(v: Float): Cobalt3State {
        if (stage == Inkcobalt3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设熔块时钴比上报被拒，快照保持 Empty（钴比先于熔块判 rejected）。
        if (!fritKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("钴比含非有限浮点值：$v")
            return state
        }

        val idempotent = rawFrit != null && rawCobalt != null && rawCobalt == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcobalt3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < COBALT_MIN || v > COBALT_MAX
        cobalt = v.coerceIn(COBALT_MIN, COBALT_MAX)
        rawCobalt = v
        cobaltKnown = true

        recomputeRoyalBlue()
        val wasStreaky = streaky
        val streakyNow = cobalt > STREAKY_ABOVE
        streaky = streakyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcobalt3Mark.CLAMPED
            }
            streakyNow -> {
                degraded = true
                if (!wasStreaky) {
                    stats = stats.copy(streakyCount = stats.streakyCount + 1)
                }
                lastMark = Inkcobalt3Mark.STREAKY
            }
            else -> lastMark = Inkcobalt3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：宝蓝调 = min(1, 熔块/16×0.55 + 钴比×0.45)，再钳到 [0, 1]。 */
    private fun recomputeRoyalBlue() {
        val fritPart = frit.toFloat() / FRIT_BASE * FRIT_WEIGHT
        val cobaltPart = cobalt * COBALT_WEIGHT
        val rawRoyal = fritPart + cobaltPart
        royalBlue = minOf(ROYAL_MAX, rawRoyal.coerceIn(ROYAL_MIN, ROYAL_MAX))
    }

    private fun onReset(): Cobalt3State {
        frit = FRIT_MIN
        cobalt = COBALT_MIN
        fritKnown = false
        cobaltKnown = false
        streaky = false
        royalBlue = 0f
        rawFrit = null
        rawCobalt = null
        degraded = false
        stage = Inkcobalt3Stage.Empty
        reason = null
        lastMark = Inkcobalt3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkcobalt3Stage.Failed) {
            return
        }
        stage = when {
            !fritKnown -> Inkcobalt3Stage.Empty
            degraded -> Inkcobalt3Stage.Degraded
            else -> Inkcobalt3Stage.Ready
        }
    }

    private fun reject(): Cobalt3State {
        lastMark = Inkcobalt3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkcobalt3Stage.Failed
        lastMark = Inkcobalt3Mark.INVALID
    }

    private fun publish(): Cobalt3State {
        state = Cobalt3State(
            spec = Cobalt3Spec(frit = frit, cobaltRatio = cobalt),
            royalBlue = royalBlue,
            streaky = streaky,
        )
        return state
    }
}
