package io.legado.app.core.host.inkminium

import kotlin.math.min

/**
 * 铅丹墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铅丹钳制、
 * 正红显色折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① leadOxideG 钳到 [0, 70]，越界计 clamped。
 * - ② vinegarMixTimes 钳到 [0, 8]，越界计 clamped。
 * - ③ redness = min(1, 铅丹/70×0.6 + 调次/8.0×0.4)，钳到 [0, 1]。
 * - ④ leadOxideG > 55 且 vinegarMixTimes < 2 时 darkening=true，计 darkening。
 * - ⑤ 同铅丹同调次幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / darkening）/ Empty（未设铅丹）/ Failed。
 */
class InkminiumHost {

    private companion object {
        /** 铅丹量下限（判据①）。 */
        const val LEAD_MIN = 0f

        /** 铅丹量上限（判据①）。 */
        const val LEAD_MAX = 70f

        /** 铅丹折算基准：满显色对应铅丹 70g（判据③）。 */
        const val LEAD_BASE = 70f

        /** 调次下限（判据②）。 */
        const val MIX_MIN = 0

        /** 调次上限（判据②）。 */
        const val MIX_MAX = 8

        /** 调次折算基准：满显色对应调次 8（判据③）。 */
        const val MIX_BASE = 8f

        /** 铅丹项权重（判据③）。 */
        const val LEAD_WEIGHT = 0.6f

        /** 调次项权重（判据③）。 */
        const val MIX_WEIGHT = 0.4f

        /** 正红显色归一上限（判据③）。 */
        const val REDNESS_MAX = 1f

        /** 发暗铅丹闸门：铅丹严格大于该值才计入（判据④）。 */
        const val DARK_LEAD_GATE = 55f

        /** 发暗调次闸门：调次严格小于该值才计入（判据④）。 */
        const val DARK_MIX_GATE = 2
    }

    /** 当前铅丹墨快照（不可变，外部只读）。 */
    var state: MiniumState = MiniumState(
        spec = MiniumSpec(leadOxideG = 0f, vinegarMixTimes = 0),
        redness = 0f,
        darkening = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkminiumStage = InkminiumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkminiumMark = InkminiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkminiumStats = InkminiumStats.Empty
        private set

    /** 当前铅丹量（已钳制）。 */
    private var leadG: Float = 0f

    /** 当前调次（已钳制）。 */
    private var mixTimes: Int = 0

    /** 是否已设铅丹量（判据⑥ Empty 口径）。 */
    private var leadKnown: Boolean = false

    /** 是否已设调次；未设前不触发发暗标记，避免空数据误报。 */
    private var mixKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var darkening: Boolean = false

    /** 当前正红显色（快照回读）。 */
    private var redness: Float = 0f

    /** 上一条原始铅丹量；用于判据⑤幂等比对。 */
    private var rawLead: Float? = null

    /** 上一条原始调次；用于判据⑤幂等比对。 */
    private var rawMix: Int? = null

    /** 降级置位：发生过 clamped / darkening 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkminiumEvent): MiniumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkminiumEvent.SetLead -> onSetLead(event.g)
            is InkminiumEvent.SetMix -> onSetMix(event.n)
            InkminiumEvent.Reset -> onReset()
        }
    }

    private fun onSetLead(g: Float): MiniumState {
        if (stage == InkminiumStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("铅丹量非有限值：$g")
            return state
        }
        leadKnown = true

        // 判据⑤：连续同铅丹同调次幂等，早退不改状态，避免重复累加发暗 / 钳制计数。
        val idempotent = rawLead != null && rawLead == g && rawMix != null && rawMix == mixTimes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkminiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < LEAD_MIN || g > LEAD_MAX
        leadG = g.coerceIn(LEAD_MIN, LEAD_MAX)
        rawLead = g
        rawMix = mixTimes

        recomputeRedness()
        // 发暗由双条件闸门判定：铅丹事件只回读快照标记，不重复累计发暗计数，避免同态双计。
        darkening = mixKnown && leadG > DARK_LEAD_GATE && mixTimes < DARK_MIX_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkminiumMark.CLAMPED
        } else {
            lastMark = InkminiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMix(n: Int): MiniumState {
        if (stage == InkminiumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设铅丹量时调次上报被拒，快照保持 Empty。
        if (!leadKnown) {
            return reject()
        }
        mixKnown = true

        // 判据⑤：连续同调次同铅丹幂等，早退不改状态。
        val idempotent = rawLead != null && rawMix != null && rawMix == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkminiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < MIX_MIN || n > MIX_MAX
        mixTimes = n.coerceIn(MIX_MIN, MIX_MAX)
        rawMix = n

        recomputeRedness()
        darkening = leadG > DARK_LEAD_GATE && mixTimes < DARK_MIX_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkminiumMark.CLAMPED
            }
            darkening -> {
                degraded = true
                stats = stats.copy(darkeningCount = stats.darkeningCount + 1)
                lastMark = InkminiumMark.DARKENED
            }
            else -> lastMark = InkminiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：正红显色 = min(1, 铅丹/70×0.6 + 调次/8.0×0.4)，再钳到 [0, 1]。 */
    private fun recomputeRedness() {
        val leadPart = leadG / LEAD_BASE * LEAD_WEIGHT
        val mixPart = mixTimes.toFloat() / MIX_BASE * MIX_WEIGHT
        val rawRedness = leadPart + mixPart
        redness = min(REDNESS_MAX, rawRedness.coerceIn(0f, REDNESS_MAX))
    }

    private fun onReset(): MiniumState {
        leadG = 0f
        mixTimes = 0
        leadKnown = false
        mixKnown = false
        darkening = false
        redness = 0f
        rawLead = null
        rawMix = null
        degraded = false
        stage = InkminiumStage.Empty
        reason = null
        lastMark = InkminiumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkminiumStage.Failed) {
            return
        }
        stage = when {
            !leadKnown -> InkminiumStage.Empty
            degraded -> InkminiumStage.Degraded
            else -> InkminiumStage.Ready
        }
    }

    private fun reject(): MiniumState {
        lastMark = InkminiumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkminiumStage.Failed
        lastMark = InkminiumMark.INVALID
    }

    private fun publish(): MiniumState {
        state = MiniumState(
            spec = MiniumSpec(leadOxideG = leadG, vinegarMixTimes = mixTimes),
            redness = redness,
            darkening = darkening,
        )
        return state
    }
}
