package io.legado.app.core.host.shelfanthemion

import kotlin.math.min

/**
 * 书架花饰带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单元数 / 线宽钳制、
 * 韵律密度折算与壅塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① unitCount 钳到 [1, 48]，越界计 clamped。
 * - ② strokeWidthMm 钳到 [0.5, 6]，越界计 clamped。
 * - ③ density = min(1, 单元数/48×0.6 + 线宽/6×0.4)，钳到 [0, 1]。
 * - ④ density > 0.85 时 cluttered=true，计 cluttered。
 * - ⑤ 同单元同线宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cluttered）/ Empty（未设单元数）/ Failed。
 */
class ShelfanthemionHost {

    private companion object {
        /** 单元数下限（判据①）。 */
        const val UNITS_MIN = 1

        /** 单元数上限（判据①）。 */
        const val UNITS_MAX = 48

        /** 单元数折算基准：48 个时单元项为 1（判据③）。 */
        const val UNITS_BASE = 48f

        /** 线宽下限（毫米，判据②）。 */
        const val STROKE_MIN = 0.5f

        /** 线宽上限（毫米，判据②）。 */
        const val STROKE_MAX = 6f

        /** 线宽折算基准：6mm 时线宽项为 1（判据③）。 */
        const val STROKE_BASE = 6f

        /** 单元项权重（判据③）。 */
        const val UNITS_WEIGHT = 0.6f

        /** 线宽项权重（判据③）。 */
        const val STROKE_WEIGHT = 0.4f

        /** 韵律密度下限（判据③）。 */
        const val DENSITY_MIN = 0f

        /** 韵律密度上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 壅塞闸门：密度严格大于 0.85 才计入（判据④）。 */
        const val CLUTTER_GATE = 0.85f
    }

    /** 当前花饰带快照（不可变，外部只读）。 */
    var state: AnthemionState = AnthemionState(
        spec = AnthemionSpec(unitCount = UNITS_MIN, strokeWidthMm = STROKE_MIN),
        density = 0f,
        cluttered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfanthemionStage = ShelfanthemionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfanthemionMark = ShelfanthemionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfanthemionStats = ShelfanthemionStats.Empty
        private set

    /** 当前单元数（已钳制）。 */
    private var units: Int = UNITS_MIN

    /** 当前线宽（已钳制）。 */
    private var stroke: Float = STROKE_MIN

    /** 是否已设单元数（判据⑥ Empty 口径）。 */
    private var unitsKnown: Boolean = false

    /** 是否已设线宽；未设前不触发壅塞标记，避免空数据误报。 */
    private var strokeKnown: Boolean = false

    /** 当前壅塞标记（快照回读）。 */
    private var cluttered: Boolean = false

    /** 当前韵律密度（快照回读）。 */
    private var density: Float = 0f

    /** 上一条原始单元数；用于判据⑤幂等比对。 */
    private var rawUnits: Int? = null

    /** 上一条原始线宽；用于判据⑤幂等比对。 */
    private var rawStroke: Float? = null

    /** 降级置位：发生过 clamped / cluttered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfanthemionEvent): AnthemionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfanthemionEvent.SetUnits -> onSetUnits(event.n)
            is ShelfanthemionEvent.SetStroke -> onSetStroke(event.w)
            ShelfanthemionEvent.Reset -> onReset()
        }
    }

    private fun onSetUnits(n: Int): AnthemionState {
        if (stage == ShelfanthemionStage.Failed) {
            return reject()
        }
        unitsKnown = true

        // 判据⑤：连续同单元同线宽幂等，早退不改状态，避免重复累加壅塞 / 钳制计数。
        val idempotent = rawUnits != null && rawUnits == n && rawStroke != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfanthemionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < UNITS_MIN || n > UNITS_MAX
        units = n.coerceIn(UNITS_MIN, UNITS_MAX)
        rawUnits = n

        recomputeDensity()
        // 壅塞由密度闸门判定：单元事件只回读快照标记，不重复累计壅塞计数，避免同态双计。
        cluttered = strokeKnown && density > CLUTTER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfanthemionMark.CLAMPED
        } else {
            lastMark = ShelfanthemionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStroke(w: Float): AnthemionState {
        if (stage == ShelfanthemionStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("线宽非有限值：$w")
            return state
        }
        // 判据⑥：未设单元数时线宽上报被拒，快照保持 Empty。
        if (!unitsKnown) {
            return reject()
        }
        strokeKnown = true

        // 判据⑤：连续同线宽同单元幂等，早退不改状态。
        val idempotent = rawUnits != null && rawStroke != null && rawStroke == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfanthemionMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < STROKE_MIN || w > STROKE_MAX
        stroke = w.coerceIn(STROKE_MIN, STROKE_MAX)
        rawStroke = w

        recomputeDensity()
        cluttered = density > CLUTTER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfanthemionMark.CLAMPED
            }
            cluttered -> {
                degraded = true
                stats = stats.copy(clutteredCount = stats.clutteredCount + 1)
                lastMark = ShelfanthemionMark.CLUTTERED
            }
            else -> lastMark = ShelfanthemionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：韵律密度 = min(1, 单元数/48×0.6 + 线宽/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDensity() {
        val unitsPart = units.toFloat() / UNITS_BASE * UNITS_WEIGHT
        val strokePart = stroke / STROKE_BASE * STROKE_WEIGHT
        val rawDensity = unitsPart + strokePart
        density = min(DENSITY_MAX, rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX))
    }

    private fun onReset(): AnthemionState {
        units = UNITS_MIN
        stroke = STROKE_MIN
        unitsKnown = false
        strokeKnown = false
        cluttered = false
        density = 0f
        rawUnits = null
        rawStroke = null
        degraded = false
        stage = ShelfanthemionStage.Empty
        reason = null
        lastMark = ShelfanthemionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfanthemionStage.Failed) {
            return
        }
        stage = when {
            !unitsKnown -> ShelfanthemionStage.Empty
            degraded -> ShelfanthemionStage.Degraded
            else -> ShelfanthemionStage.Ready
        }
    }

    private fun reject(): AnthemionState {
        lastMark = ShelfanthemionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfanthemionStage.Failed
        lastMark = ShelfanthemionMark.INVALID
    }

    private fun publish(): AnthemionState {
        state = AnthemionState(
            spec = AnthemionSpec(unitCount = units, strokeWidthMm = stroke),
            density = density,
            cluttered = cluttered,
        )
        return state
    }
}
