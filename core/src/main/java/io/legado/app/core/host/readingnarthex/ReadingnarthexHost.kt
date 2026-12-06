package io.legado.app.core.host.readingnarthex

import kotlin.math.min

/**
 * 阅读前廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊柱数与门洞宽钳制、
 * 入内缓冲折算与穿堂风判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnCount 钳到 [2, 24]，越界计 clamped。
 * - ② portalWidthMm 钳到 [800, 4000]，越界计 clamped。
 * - ③ buffer = min(1, 廊柱/24×0.4 + 门洞/4000×0.6)，钳到 [0, 1]。
 * - ④ 门洞宽 > 3000mm 且廊柱 < 6 时 draughty=true，计 draughty。
 * - ⑤ 同柱同门重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / draughty）/ Empty（未设廊柱）/ Failed。
 */
class ReadingnarthexHost {

    private companion object {
        /** 廊柱数下限（判据①）。 */
        const val COL_MIN = 2

        /** 廊柱数上限（判据①）。 */
        const val COL_MAX = 24

        /** 门洞宽下限（毫米，判据②）。 */
        const val PORTAL_MIN = 800f

        /** 门洞宽上限（毫米，判据②）。 */
        const val PORTAL_MAX = 4000f

        /** 廊柱折算分母：满缓冲对应廊柱 24（判据③）。 */
        const val COL_BASE = 24f

        /** 门洞折算分母：满缓冲对应门洞 4000mm（判据③）。 */
        const val PORTAL_BASE = 4000f

        /** 廊柱权重（判据③）。 */
        const val COL_WEIGHT = 0.4f

        /** 门洞权重（判据③）。 */
        const val PORTAL_WEIGHT = 0.6f

        /** 缓冲归一上限（判据③）。 */
        const val BUFFER_MAX = 1f

        /** 穿堂门洞闸门：严格大于 3000mm（判据④）。 */
        const val DRAUGHTY_PORTAL_GATE = 3000f

        /** 穿堂廊柱闸门：严格小于 6 根（判据④）。 */
        const val DRAUGHTY_COL_GATE = 6
    }

    /** 当前阅读前廊快照（不可变，外部只读）。 */
    var state: NarthexState = NarthexState(
        spec = NarthexSpec(columnCount = COL_MIN, portalWidthMm = PORTAL_MIN),
        buffer = 0f,
        draughty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingnarthexStage = ReadingnarthexStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingnarthexMark = ReadingnarthexMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingnarthexStats = ReadingnarthexStats.Empty
        private set

    /** 当前廊柱数（已钳制）。 */
    private var columns: Int = COL_MIN

    /** 当前门洞宽（已钳制）。 */
    private var portal: Float = PORTAL_MIN

    /** 是否已设廊柱数（判据⑥ Empty 口径）。 */
    private var columnsKnown: Boolean = false

    /** 当前穿堂标记（快照回读）。 */
    private var draughty: Boolean = false

    /** 当前入内缓冲归一值（快照回读）。 */
    private var buffer: Float = 0f

    /** 上一条原始廊柱数；用于判据⑤幂等比对。 */
    private var rawColumns: Int? = null

    /** 上一条原始门洞宽；用于判据⑤幂等比对。 */
    private var rawPortal: Float? = null

    /** 降级置位：发生过 clamped / draughty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingnarthexEvent): NarthexState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingnarthexEvent.SetColumns -> onSetColumns(event.n)
            is ReadingnarthexEvent.SetPortal -> onSetPortal(event.w)
            ReadingnarthexEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): NarthexState {
        if (stage == ReadingnarthexStage.Failed) {
            return reject()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        columns = n.coerceIn(COL_MIN, COL_MAX)
        val idempotent = rawColumns != null && rawPortal != null && rawColumns == n && rawPortal == portal
        rawColumns = n
        columnsKnown = true

        recomputeBuffer()
        draughty = isDraughty()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingnarthexMark.CLAMPED
            }
            draughty -> {
                // 穿堂归属门洞维度：廊柱事件只回读标记，不重复累计 draughtyCount。
                degraded = true
                lastMark = ReadingnarthexMark.DRAUGHTY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingnarthexMark.IDEMPOTENT
            }
            else -> lastMark = ReadingnarthexMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPortal(w: Float): NarthexState {
        if (stage == ReadingnarthexStage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊柱时门洞上报被拒，快照保持 Empty。
        if (!columnsKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("门洞宽非有限值：$w")
            return state
        }

        val clamped = w < PORTAL_MIN || w > PORTAL_MAX
        portal = w.coerceIn(PORTAL_MIN, PORTAL_MAX)
        val idempotent = rawColumns != null && rawPortal != null && rawColumns == columns && rawPortal == w
        rawPortal = w

        recomputeBuffer()
        draughty = isDraughty()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingnarthexMark.CLAMPED
            }
            draughty -> {
                degraded = true
                stats = stats.copy(draughtyCount = stats.draughtyCount + 1)
                lastMark = ReadingnarthexMark.DRAUGHTY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingnarthexMark.IDEMPOTENT
            }
            else -> lastMark = ReadingnarthexMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): NarthexState {
        columns = COL_MIN
        portal = PORTAL_MIN
        columnsKnown = false
        draughty = false
        buffer = 0f
        rawColumns = null
        rawPortal = null
        degraded = false
        stage = ReadingnarthexStage.Empty
        reason = null
        lastMark = ReadingnarthexMark.PLAIN
        return publish()
    }

    /** 判据③：入内缓冲 = min(1, 廊柱/24×0.4 + 门洞/4000×0.6)，再钳到 [0, 1]。 */
    private fun recomputeBuffer() {
        val colTerm = columns.toFloat() / COL_BASE * COL_WEIGHT
        val portalTerm = portal / PORTAL_BASE * PORTAL_WEIGHT
        buffer = min(BUFFER_MAX, (colTerm + portalTerm).coerceIn(0f, BUFFER_MAX))
    }

    /** 判据④：门洞宽严格大于 3000mm 且廊柱严格小于 6 判穿堂。 */
    private fun isDraughty(): Boolean {
        return portal > DRAUGHTY_PORTAL_GATE && columns < DRAUGHTY_COL_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingnarthexStage.Failed) {
            return
        }
        stage = when {
            !columnsKnown -> ReadingnarthexStage.Empty
            degraded -> ReadingnarthexStage.Degraded
            else -> ReadingnarthexStage.Ready
        }
    }

    private fun reject(): NarthexState {
        lastMark = ReadingnarthexMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingnarthexStage.Failed
        lastMark = ReadingnarthexMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): NarthexState {
        state = NarthexState(
            spec = NarthexSpec(columnCount = columns, portalWidthMm = portal),
            buffer = buffer,
            draughty = draughty,
        )
        return state
    }
}
