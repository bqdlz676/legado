package io.legado.app.core.host.shelfregula

import io.legado.app.core.host.shelfregula.RegulaSpec
import io.legado.app.core.host.shelfregula.RegulaState
import io.legado.app.core.host.shelfregula.ShelfregulaEvent
import io.legado.app.core.host.shelfregula.ShelfregulaMark
import io.legado.app.core.host.shelfregula.ShelfregulaStage
import io.legado.app.core.host.shelfregula.ShelfregulaStats
import kotlin.math.min

/**
 * 规线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，线宽 / 分格钳制、
 * 层间分隔折算与跑线判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lineWidthMm 钳到 [1, 24]，越界计 clamped。
 * - ② panelCount 钳到 [2, 24]，越界计 clamped。
 * - ③ division = min(1, 线宽/24×0.4 + 分格/24×0.6)，钳到 [0, 1]。
 * - ④ panelCount > 16 时 drifted=true，计 drifted。
 * - ⑤ 同宽同格幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / drifted）/ Empty（未设线宽）/ Failed。
 */
class ShelfregulaHost {

    private companion object {
        /** 线宽下限（毫米，判据①）。 */
        const val LINE_MIN = 1f

        /** 线宽上限（毫米，判据①）。 */
        const val LINE_MAX = 24f

        /** 线宽折算基准：24mm 时线宽项为 1（判据③）。 */
        const val LINE_BASE = 24f

        /** 线宽项权重（判据③）。 */
        const val LINE_WEIGHT = 0.4f

        /** 分格数下限（判据②）。 */
        const val PANEL_MIN = 2

        /** 分格数上限（判据②）。 */
        const val PANEL_MAX = 24

        /** 分格折算基准：24 格时分格项为 1（判据③）。 */
        const val PANEL_BASE = 24f

        /** 分格项权重（判据③）。 */
        const val PANEL_WEIGHT = 0.6f

        /** 分隔下限（判据③）。 */
        const val DIVISION_MIN = 0f

        /** 分隔上限（判据③）。 */
        const val DIVISION_MAX = 1f

        /** 跑线闸门：分格数严格大于 16 才计入跑线（判据④）。 */
        const val DRIFT_GATE = 16
    }

    /** 当前规线快照（不可变，外部只读）。 */
    var state: RegulaState = RegulaState(
        spec = RegulaSpec(lineWidthMm = LINE_MIN, panelCount = PANEL_MIN),
        division = 0f,
        drifted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfregulaStage = ShelfregulaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfregulaMark = ShelfregulaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfregulaStats = ShelfregulaStats.Empty
        private set

    /** 当前线宽（已钳制）。 */
    private var line: Float = LINE_MIN

    /** 当前分格数（已钳制）。 */
    private var panels: Int = PANEL_MIN

    /** 是否已设线宽（判据⑥ Empty 口径）。 */
    private var lineKnown: Boolean = false

    /** 是否已设分格；未设前不触发跑线标记，避免空数据误报。 */
    private var panelsKnown: Boolean = false

    /** 当前跑线标记（快照回读）。 */
    private var drifted: Boolean = false

    /** 当前层间分隔（快照回读）。 */
    private var division: Float = 0f

    /** 上一条原始线宽；用于判据⑤幂等比对。 */
    private var rawLine: Float? = null

    /** 上一条原始分格数；用于判据⑤幂等比对。 */
    private var rawPanels: Int? = null

    /** 降级置位：发生过 clamped / drifted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfregulaEvent): RegulaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfregulaEvent.SetLine -> onSetLine(event.v)
            is ShelfregulaEvent.SetPanels -> onSetPanels(event.n)
            ShelfregulaEvent.Reset -> onReset()
        }
    }

    private fun onSetLine(v: Float): RegulaState {
        if (stage == ShelfregulaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("线宽非有限值：$v")
            return state
        }
        lineKnown = true

        // 判据⑤：连续同宽同格幂等，早退不改状态，避免重复累加跑线 / 钳制计数。
        val idempotent = rawLine != null && rawLine == v && rawPanels != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfregulaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < LINE_MIN || v > LINE_MAX
        line = v.coerceIn(LINE_MIN, LINE_MAX)
        rawLine = v

        recomputeDivision()
        // 跑线由分格闸门判定：线宽事件只回读快照标记，不重复累计跑线计数，避免同态双计。
        drifted = panelsKnown && panels > DRIFT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfregulaMark.CLAMPED
            }
            drifted -> {
                degraded = true
                stats = stats.copy(driftedCount = stats.driftedCount + 1)
                lastMark = ShelfregulaMark.DRIFTED
            }
            else -> lastMark = ShelfregulaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPanels(n: Int): RegulaState {
        if (stage == ShelfregulaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设线宽时分格上报被拒，快照保持 Empty。
        if (!lineKnown) {
            return reject()
        }

        // 判据⑤：连续同格同宽幂等，早退不改状态。
        val idempotent = rawLine != null && rawPanels != null && rawPanels == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfregulaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PANEL_MIN || n > PANEL_MAX
        panels = n.coerceIn(PANEL_MIN, PANEL_MAX)
        rawPanels = n

        recomputeDivision()
        drifted = panels > DRIFT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfregulaMark.CLAMPED
            }
            drifted -> {
                degraded = true
                stats = stats.copy(driftedCount = stats.driftedCount + 1)
                lastMark = ShelfregulaMark.DRIFTED
            }
            else -> lastMark = ShelfregulaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：分隔 = min(1, 线宽/24×0.4 + 分格/24×0.6)，再钳到 [0, 1]。 */
    private fun recomputeDivision() {
        val linePart = line / LINE_BASE * LINE_WEIGHT
        val panelPart = panels.toFloat() / PANEL_BASE * PANEL_WEIGHT
        val rawDivision = linePart + panelPart
        division = min(DIVISION_MAX, rawDivision.coerceIn(DIVISION_MIN, DIVISION_MAX))
    }

    private fun onReset(): RegulaState {
        line = LINE_MIN
        panels = PANEL_MIN
        lineKnown = false
        panelsKnown = false
        drifted = false
        division = 0f
        rawLine = null
        rawPanels = null
        degraded = false
        stage = ShelfregulaStage.Empty
        reason = null
        lastMark = ShelfregulaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfregulaStage.Failed) {
            return
        }
        stage = when {
            !lineKnown -> ShelfregulaStage.Empty
            degraded -> ShelfregulaStage.Degraded
            else -> ShelfregulaStage.Ready
        }
    }

    private fun reject(): RegulaState {
        lastMark = ShelfregulaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfregulaStage.Failed
        lastMark = ShelfregulaMark.INVALID
    }

    private fun publish(): RegulaState {
        state = RegulaState(
            spec = RegulaSpec(lineWidthMm = line, panelCount = panels),
            division = division,
            drifted = drifted,
        )
        return state
    }
}
