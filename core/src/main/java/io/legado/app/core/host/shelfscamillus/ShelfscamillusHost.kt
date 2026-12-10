package io.legado.app.core.host.shelfscamillus

import kotlin.math.min

/**
 * 柱础凹线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，凹线宽钳制、
 * 础石稳度折算与偏心判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① channelWidthMm 钳到 [1, 45]，越界计 clamped。
 * - ② setBackMm 钳到 [0, 30]，越界计 clamped。
 * - ③ steadiness = min(1, 凹线宽/45×0.5 + (30−回落深度)/30×0.5)，钳到 [0, 1]。
 * - ④ setBackMm > 22 时 eccentric=true，计 eccentric。
 * - ⑤ 同宽同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / eccentric）/ Empty（未设凹线宽）/ Failed。
 */
class ShelfscamillusHost {

    private companion object {
        /** 凹线宽下限（判据①）。 */
        const val WIDTH_MIN = 1f

        /** 凹线宽上限（判据①）。 */
        const val WIDTH_MAX = 45f

        /** 凹线宽折算基准：满稳度对应 45mm（判据③）。 */
        const val WIDTH_BASE = 45f

        /** 回落深度下限（判据②）。 */
        const val SETBACK_MIN = 0f

        /** 回落深度上限（判据②）。 */
        const val SETBACK_MAX = 30f

        /** 回落深度折算基准：满稳度对应回落 0mm（判据③）。 */
        const val SETBACK_BASE = 30f

        /** 凹线宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 回落深度项权重（判据③）。 */
        const val SETBACK_WEIGHT = 0.5f

        /** 础石稳度归一上限（判据③）。 */
        const val STEADINESS_MAX = 1f

        /** 偏心闸门：回落深度严格大于 22mm 判偏心（判据④）。 */
        const val ECCENTRIC_GATE = 22f
    }

    /** 当前柱础凹线快照（不可变，外部只读）。 */
    var state: ScamillusState = ScamillusState(
        spec = ScamillusSpec(channelWidthMm = 0f, setBackMm = 0f),
        steadiness = 0f,
        eccentric = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfscamillusStage = ShelfscamillusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfscamillusMark = ShelfscamillusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfscamillusStats = ShelfscamillusStats.Empty
        private set

    /** 当前凹线宽（已钳制）。 */
    private var width: Float = 0f

    /** 当前回落深度（已钳制）。 */
    private var setback: Float = 0f

    /** 是否已设凹线宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设回落深度；未设前不触发偏心回读，避免空数据误报。 */
    private var setbackKnown: Boolean = false

    /** 当前偏心标记（快照回读）。 */
    private var eccentric: Boolean = false

    /** 当前础石稳度（快照回读）。 */
    private var steadiness: Float = 0f

    /** 上一条原始凹线宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始回落深度；用于判据⑤幂等比对。 */
    private var rawSetback: Float? = null

    /** 降级置位：发生过 clamped / eccentric 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfscamillusEvent): ScamillusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfscamillusEvent.SetWidth -> onSetWidth(event.v)
            is ShelfscamillusEvent.SetSetback -> onSetSetback(event.v)
            ShelfscamillusEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): ScamillusState {
        if (stage == ShelfscamillusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("凹线宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同深幂等，早退不改状态，避免重复累加偏心 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawSetback != null && rawSetback == setback
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfscamillusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v
        rawSetback = setback

        recomputeSteadiness()
        // 偏心由回落深度闸门判定：未设展距前不触发偏心回读，避免空数据误报；凹线宽事件只回读快照标记，不重复累计偏心计数，避免同态双计。
        eccentric = setbackKnown && setback > ECCENTRIC_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfscamillusMark.CLAMPED
        } else {
            lastMark = ShelfscamillusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSetback(v: Float): ScamillusState {
        if (stage == ShelfscamillusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设凹线宽时回落深度上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("回落深度非有限值：$v")
            return state
        }
        setbackKnown = true

        // 判据⑤：连续同深同宽幂等，早退不改状态。
        val idempotent = rawSetback != null && rawSetback == v && rawWidth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfscamillusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SETBACK_MIN || v > SETBACK_MAX
        setback = v.coerceIn(SETBACK_MIN, SETBACK_MAX)
        rawSetback = v

        recomputeSteadiness()
        eccentric = setbackKnown && setback > ECCENTRIC_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfscamillusMark.CLAMPED
            }
            eccentric -> {
                degraded = true
                stats = stats.copy(eccentricCount = stats.eccentricCount + 1)
                lastMark = ShelfscamillusMark.ECCENTRIC
            }
            else -> lastMark = ShelfscamillusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：稳度 = min(1, 凹线宽/45×0.5 + (30−回落深度)/30×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSteadiness() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val setbackPart = (SETBACK_BASE - setback) / SETBACK_BASE * SETBACK_WEIGHT
        val rawSteadiness = widthPart + setbackPart
        steadiness = min(STEADINESS_MAX, rawSteadiness.coerceIn(0f, STEADINESS_MAX))
    }

    private fun onReset(): ScamillusState {
        width = 0f
        setback = 0f
        widthKnown = false
        setbackKnown = false
        eccentric = false
        steadiness = 0f
        rawWidth = null
        rawSetback = null
        degraded = false
        stage = ShelfscamillusStage.Empty
        reason = null
        lastMark = ShelfscamillusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfscamillusStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfscamillusStage.Empty
            degraded -> ShelfscamillusStage.Degraded
            else -> ShelfscamillusStage.Ready
        }
    }

    private fun reject(): ScamillusState {
        lastMark = ShelfscamillusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfscamillusStage.Failed
        lastMark = ShelfscamillusMark.INVALID
    }

    private fun publish(): ScamillusState {
        state = ScamillusState(
            spec = ScamillusSpec(channelWidthMm = width, setBackMm = setback),
            steadiness = steadiness,
            eccentric = eccentric,
        )
        return state
    }
}
