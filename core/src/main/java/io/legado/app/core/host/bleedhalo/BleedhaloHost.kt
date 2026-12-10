package io.legado.app.core.host.bleedhalo

/**
 * 光晕状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径 / 笔画宽 / 行距钳制、
 * 外径折算、邻行覆盖判定与建议下墨量收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，全程整数，除法除数先判零）。
 *
 * 迁移要点（对应派单判据）：
 * - ① radius 钳到 [0, 200]，越界计 clamped。
 * - ② stroke 钳到 [1, 100]，越界计 clamped。
 * - ③ lineSpacing 钳到 [1, 2000]，越界计 clamped。
 * - ④ outerDiameter = stroke + 3 × radius。
 * - ⑤ halfExtent = outerDiameter / 2；halfExtent ≥ lineSpacing 判盖邻行。
 * - ⑥ 盖邻行建议墨量 = 500 − radius 钳到 [0, 1000]；否则 = 700 + radius 钳到 [0, 1000]；Ready / Degraded / Empty / Failed。
 */
class BleedhaloHost {

    private companion object {
        /** 半径下限（判据①）。 */
        const val RADIUS_MIN = 0

        /** 半径上限（判据①）。 */
        const val RADIUS_MAX = 200

        /** 笔画宽下限（判据②）。 */
        const val STROKE_MIN = 1

        /** 笔画宽上限（判据②）。 */
        const val STROKE_MAX = 100

        /** 行距下限（判据③）。 */
        const val LINE_MIN = 1

        /** 行距上限（判据③）。 */
        const val LINE_MAX = 2000

        /** 半径在光晕外径中的展宽倍数（判据④）。 */
        const val RADIUS_SPREAD = 3

        /** 外径折半除数（判据⑤，常量 2，不会为零）。 */
        const val HALF_DIVISOR = 2

        /** 盖邻行基准墨量（判据⑥）。 */
        const val COVERS_INK_BASE = 500

        /** 未盖邻行基准墨量（判据⑥）。 */
        const val CLEAR_INK_BASE = 700

        /** 建议墨量下限（判据⑥）。 */
        const val INK_SUGGEST_MIN = 0

        /** 建议墨量上限（判据⑥）。 */
        const val INK_SUGGEST_MAX = 1000
    }

    /** 当前光晕快照（不可变，外部只读）。 */
    var state: HaloState = HaloState(
        spec = HaloSpec(radius = RADIUS_MIN, stroke = STROKE_MIN, lineSpacing = LINE_MIN),
        outerDiameter = STROKE_MIN,
        halfExtent = 0,
        coversLine = false,
        suggestedInk = CLEAR_INK_BASE,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: HaloStage = HaloStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HaloMark = HaloMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HaloStats = HaloStats.Empty
        private set

    /** 当前半径（已钳制）。 */
    private var radius: Int = RADIUS_MIN

    /** 当前笔画宽（已钳制）。 */
    private var stroke: Int = STROKE_MIN

    /** 当前行距（已钳制）。 */
    private var lineSpacing: Int = LINE_MIN

    /** 是否已设半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设笔画宽；未设前不触发盖邻行标记，避免空数据误报。 */
    private var strokeKnown: Boolean = false

    /** 是否已设行距。 */
    private var lineKnown: Boolean = false

    /** 当前盖邻行标记（快照回读）。 */
    private var coversLine: Boolean = false

    /** 当前外径（快照回读）。 */
    private var outerDiameter: Int = STROKE_MIN

    /** 当前半幅（快照回读）。 */
    private var halfExtent: Int = 0

    /** 当前建议墨量（快照回读）。 */
    private var suggestedInk: Int = CLEAR_INK_BASE

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Int? = null

    /** 上一条原始笔画宽；用于判据⑤幂等比对。 */
    private var rawStroke: Int? = null

    /** 上一条原始行距；用于判据⑤幂等比对。 */
    private var rawLine: Int? = null

    /** 降级置位：发生过 clamped / covers 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: HaloEvent): HaloState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is HaloEvent.SetRadius -> onSetRadius(event.radius)
            is HaloEvent.SetStroke -> onSetStroke(event.stroke)
            is HaloEvent.SetLineSpacing -> onSetLineSpacing(event.lineSpacing)
            is HaloEvent.Invalidate -> onInvalidate(event.reason)
            HaloEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(radiusValue: Int): HaloState {
        if (stage == HaloStage.Failed) {
            return reject()
        }
        radiusKnown = true

        val idempotent = rawRadius != null && rawRadius == radiusValue && rawStroke != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = HaloMark.IDEMPOTENT
            return publish()
        }

        val clamped = radiusValue < RADIUS_MIN || radiusValue > RADIUS_MAX
        radius = radiusValue.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = radiusValue

        recomputeHalo()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = HaloMark.CLAMPED
            }
            coversLine -> {
                degraded = true
                stats = stats.copy(coversCount = stats.coversCount + 1)
                lastMark = HaloMark.COVERS
            }
            else -> lastMark = HaloMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStroke(strokeValue: Int): HaloState {
        if (stage == HaloStage.Failed) {
            return reject()
        }
        if (!radiusKnown) {
            return reject()
        }
        strokeKnown = true

        val idempotent = rawRadius != null && rawStroke != null && rawStroke == strokeValue
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = HaloMark.IDEMPOTENT
            return publish()
        }

        val clamped = strokeValue < STROKE_MIN || strokeValue > STROKE_MAX
        stroke = strokeValue.coerceIn(STROKE_MIN, STROKE_MAX)
        rawStroke = strokeValue

        recomputeHalo()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = HaloMark.CLAMPED
            }
            coversLine -> {
                degraded = true
                stats = stats.copy(coversCount = stats.coversCount + 1)
                lastMark = HaloMark.COVERS
            }
            else -> lastMark = HaloMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLineSpacing(lineValue: Int): HaloState {
        if (stage == HaloStage.Failed) {
            return reject()
        }
        if (!radiusKnown) {
            return reject()
        }
        lineKnown = true

        val idempotent = rawRadius != null && rawLine != null && rawLine == lineValue
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = HaloMark.IDEMPOTENT
            return publish()
        }

        val clamped = lineValue < LINE_MIN || lineValue > LINE_MAX
        lineSpacing = lineValue.coerceIn(LINE_MIN, LINE_MAX)
        rawLine = lineValue

        recomputeHalo()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = HaloMark.CLAMPED
            }
            coversLine -> {
                degraded = true
                stats = stats.copy(coversCount = stats.coversCount + 1)
                lastMark = HaloMark.COVERS
            }
            else -> lastMark = HaloMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据④⑤⑥：外径 = 笔画宽 + 3 × 半径；半幅 = 外径 / 2；半幅 ≥ 行距盖邻行；建议墨量按是否盖邻行折算。 */
    private fun recomputeHalo() {
        outerDiameter = stroke + RADIUS_SPREAD * radius
        halfExtent = outerDiameter / HALF_DIVISOR
        coversLine = halfExtent >= lineSpacing
        suggestedInk = if (coversLine) {
            (COVERS_INK_BASE - radius).coerceIn(INK_SUGGEST_MIN, INK_SUGGEST_MAX)
        } else {
            (CLEAR_INK_BASE + radius).coerceIn(INK_SUGGEST_MIN, INK_SUGGEST_MAX)
        }
    }

    private fun onInvalidate(reasonText: String): HaloState {
        reason = reasonText
        stage = HaloStage.Failed
        lastMark = HaloMark.INVALID
        // 置坏后无有效光晕可报：派生快照归零，避免空态基线值被误读为有效几何。
        radius = RADIUS_MIN
        stroke = STROKE_MIN
        lineSpacing = LINE_MIN
        radiusKnown = false
        strokeKnown = false
        lineKnown = false
        coversLine = false
        outerDiameter = 0
        halfExtent = 0
        suggestedInk = 0
        rawRadius = null
        rawStroke = null
        rawLine = null
        degraded = false
        return publish()
    }

    private fun onReset(): HaloState {
        radius = RADIUS_MIN
        stroke = STROKE_MIN
        lineSpacing = LINE_MIN
        radiusKnown = false
        strokeKnown = false
        lineKnown = false
        coversLine = false
        outerDiameter = STROKE_MIN
        halfExtent = 0
        suggestedInk = CLEAR_INK_BASE
        rawRadius = null
        rawStroke = null
        rawLine = null
        degraded = false
        reason = ""
        stage = HaloStage.Empty
        lastMark = HaloMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == HaloStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> HaloStage.Empty
            degraded -> HaloStage.Degraded
            else -> HaloStage.Ready
        }
    }

    private fun reject(): HaloState {
        lastMark = HaloMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): HaloState {
        state = HaloState(
            spec = HaloSpec(radius = radius, stroke = stroke, lineSpacing = lineSpacing),
            outerDiameter = outerDiameter,
            halfExtent = halfExtent,
            coversLine = coversLine,
            suggestedInk = suggestedInk,
        )
        return state
    }
}
