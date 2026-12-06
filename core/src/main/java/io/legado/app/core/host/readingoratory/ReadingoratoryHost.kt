package io.legado.app.core.host.readingoratory

import kotlin.math.min

/**
 * 阅读祈祷室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛位宽 / 烛照度钳制、
 * 专注度折算与昏暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nicheWidthMm 钳到 [400, 1600]，越界计 clamped。
 * - ② candleLux 钳到 [10, 400]，越界计 clamped。
 * - ③ solitude = min(1, 龛位/1600×0.4 + 烛光/400×0.6)，钳到 [0, 1]。
 * - ④ candleLux < 60 时 dim=true，计 dim。
 * - ⑤ 同龛同烛幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dim）/ Empty（未设龛位）/ Failed。
 */
class ReadingoratoryHost {

    private companion object {
        /** 龛位宽下限（毫米，判据①）。 */
        const val NICHE_MIN = 400f

        /** 龛位宽上限（毫米，判据①）。 */
        const val NICHE_MAX = 1600f

        /** 龛位宽折算基准：1600mm 时龛位项为 1（判据③）。 */
        const val NICHE_BASE = 1600f

        /** 烛照度下限（勒克斯，判据②）。 */
        const val LUX_MIN = 10f

        /** 烛照度上限（勒克斯，判据②）。 */
        const val LUX_MAX = 400f

        /** 烛照度折算基准：400lx 时烛光项为 1（判据③）。 */
        const val LUX_BASE = 400f

        /** 龛位项权重（判据③）。 */
        const val NICHE_WEIGHT = 0.4f

        /** 烛光项权重（判据③）。 */
        const val LUX_WEIGHT = 0.6f

        /** 专注度下限（判据③）。 */
        const val SOL_MIN = 0f

        /** 专注度上限（判据③）。 */
        const val SOL_MAX = 1f

        /** 昏暗闸门：烛照度严格小于 60 才计入（判据④）。 */
        const val DIM_GATE = 60f
    }

    /** 当前祈祷室快照（不可变，外部只读）。 */
    var state: OratoryState = OratoryState(
        spec = OratorySpec(nicheWidthMm = NICHE_MIN, candleLux = LUX_MIN),
        solitude = 0f,
        dim = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingoratoryStage = ReadingoratoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingoratoryMark = ReadingoratoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingoratoryStats = ReadingoratoryStats.Empty
        private set

    /** 当前龛位宽（已钳制）。 */
    private var niche: Float = NICHE_MIN

    /** 当前烛照度（已钳制）。 */
    private var lux: Float = LUX_MIN

    /** 是否已设龛位宽（判据⑥ Empty 口径）。 */
    private var nicheKnown: Boolean = false

    /** 是否已设烛照度；未设前不触发昏暗标记，避免空数据误报。 */
    private var luxKnown: Boolean = false

    /** 当前昏暗标记（快照回读）。 */
    private var dim: Boolean = false

    /** 当前专注度（快照回读）。 */
    private var solitude: Float = 0f

    /** 上一条原始龛位宽；用于判据⑤幂等比对。 */
    private var rawNiche: Float? = null

    /** 上一条原始烛照度；用于判据⑤幂等比对。 */
    private var rawLux: Float? = null

    /** 降级置位：发生过 clamped / dim 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingoratoryEvent): OratoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingoratoryEvent.SetNiche -> onSetNiche(event.w)
            is ReadingoratoryEvent.SetLux -> onSetLux(event.l)
            ReadingoratoryEvent.Reset -> onReset()
        }
    }

    private fun onSetNiche(w: Float): OratoryState {
        if (stage == ReadingoratoryStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("龛位宽非有限值：$w")
            return state
        }
        nicheKnown = true

        // 判据⑤：连续同龛同烛幂等，早退不改状态，避免重复累加昏暗 / 钳制计数。
        val idempotent = rawNiche != null && rawNiche == w && rawLux != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingoratoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < NICHE_MIN || w > NICHE_MAX
        niche = w.coerceIn(NICHE_MIN, NICHE_MAX)
        rawNiche = w

        recomputeSolitude()
        // 昏暗由烛光闸门判定：龛位事件只回读快照标记，不重复累计昏暗计数，避免同态双计。
        dim = luxKnown && lux < DIM_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingoratoryMark.CLAMPED
        } else {
            lastMark = ReadingoratoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLux(l: Float): OratoryState {
        if (stage == ReadingoratoryStage.Failed) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("烛照度非有限值：$l")
            return state
        }
        // 判据⑥：未设龛位时烛照度上报被拒，快照保持 Empty。
        if (!nicheKnown) {
            return reject()
        }
        luxKnown = true

        // 判据⑤：连续同烛同龛幂等，早退不改状态。
        val idempotent = rawNiche != null && rawLux != null && rawLux == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingoratoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LUX_MIN || l > LUX_MAX
        lux = l.coerceIn(LUX_MIN, LUX_MAX)
        rawLux = l

        recomputeSolitude()
        dim = lux < DIM_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingoratoryMark.CLAMPED
            }
            dim -> {
                degraded = true
                stats = stats.copy(dimCount = stats.dimCount + 1)
                lastMark = ReadingoratoryMark.DIM
            }
            else -> lastMark = ReadingoratoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：专注度 = min(1, 龛位/1600×0.4 + 烛光/400×0.6)，再钳到 [0, 1]。 */
    private fun recomputeSolitude() {
        val nichePart = niche / NICHE_BASE * NICHE_WEIGHT
        val luxPart = lux / LUX_BASE * LUX_WEIGHT
        val rawSol = nichePart + luxPart
        solitude = min(SOL_MAX, rawSol.coerceIn(SOL_MIN, SOL_MAX))
    }

    private fun onReset(): OratoryState {
        niche = NICHE_MIN
        lux = LUX_MIN
        nicheKnown = false
        luxKnown = false
        dim = false
        solitude = 0f
        rawNiche = null
        rawLux = null
        degraded = false
        stage = ReadingoratoryStage.Empty
        reason = null
        lastMark = ReadingoratoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingoratoryStage.Failed) {
            return
        }
        stage = when {
            !nicheKnown -> ReadingoratoryStage.Empty
            degraded -> ReadingoratoryStage.Degraded
            else -> ReadingoratoryStage.Ready
        }
    }

    private fun reject(): OratoryState {
        lastMark = ReadingoratoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingoratoryStage.Failed
        lastMark = ReadingoratoryMark.INVALID
    }

    private fun publish(): OratoryState {
        state = OratoryState(
            spec = OratorySpec(nicheWidthMm = niche, candleLux = lux),
            solitude = solitude,
            dim = dim,
        )
        return state
    }
}
