package io.legado.app.core.host.shelfbeadreel

import kotlin.math.min

/**
 * 书架卷草珠饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠列数与卷须长钳制、
 * 连续纹样折算与断卷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beadRowCount 钳到 [1, 12]，越界计 clamped。
 * - ② tendrilLengthMm 钳到 [5, 80]，越界计 clamped。
 * - ③ continuity = min(1, 珠列/12×0.5 + 卷须/80×0.5)，钳到 [0, 1]。
 * - ④ 卷须长 < 12mm 时 severed=true，计 severed。
 * - ⑤ 同珠列同卷须重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / severed）/ Empty（未设珠列）/ Failed。
 */
class ShelfbeadreelHost {

    private companion object {
        /** 珠列数下限（判据①）。 */
        const val ROW_MIN = 1

        /** 珠列数上限（判据①）。 */
        const val ROW_MAX = 12

        /** 卷须长下限（毫米，判据②）。 */
        const val TENDRIL_MIN = 5f

        /** 卷须长上限（毫米，判据②）。 */
        const val TENDRIL_MAX = 80f

        /** 珠列折算分母：满连续对应珠列 12（判据③）。 */
        const val ROW_BASE = 12f

        /** 卷须折算分母：满连续对应卷须 80mm（判据③）。 */
        const val TENDRIL_BASE = 80f

        /** 珠列权重（判据③）。 */
        const val ROW_WEIGHT = 0.5f

        /** 卷须权重（判据③）。 */
        const val TENDRIL_WEIGHT = 0.5f

        /** 连续归一上限（判据③）。 */
        const val CONTINUITY_MAX = 1f

        /** 断卷闸门：严格小于 12mm 才判断卷（判据④）。 */
        const val SEVER_GATE = 12f
    }

    /** 当前卷草珠饰快照（不可变，外部只读）。 */
    var state: BeadreelState = BeadreelState(
        spec = BeadreelSpec(beadRowCount = ROW_MIN, tendrilLengthMm = TENDRIL_MIN),
        continuity = 0f,
        severed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbeadreelStage = ShelfbeadreelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbeadreelMark = ShelfbeadreelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbeadreelStats = ShelfbeadreelStats.Empty
        private set

    /** 当前珠列数（已钳制）。 */
    private var rows: Int = ROW_MIN

    /** 当前卷须长（已钳制）。 */
    private var tendril: Float = TENDRIL_MIN

    /** 是否已设珠列数（判据⑥ Empty 口径）。 */
    private var rowsKnown: Boolean = false

    /** 是否已设卷须长；未设前断卷标记不触发，避免默认下限误报。 */
    private var tendrilKnown: Boolean = false

    /** 当前断卷标记（快照回读）。 */
    private var severed: Boolean = false

    /** 当前连续纹样归一值（快照回读）。 */
    private var continuity: Float = 0f

    /** 上一条原始珠列数；用于判据⑤幂等比对。 */
    private var rawRows: Int? = null

    /** 上一条原始卷须长；用于判据⑤幂等比对。 */
    private var rawTendril: Float? = null

    /** 降级置位：发生过 clamped / severed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbeadreelEvent): BeadreelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbeadreelEvent.SetRows -> onSetRows(event.n)
            is ShelfbeadreelEvent.SetTendril -> onSetTendril(event.l)
            ShelfbeadreelEvent.Reset -> onReset()
        }
    }

    private fun onSetRows(n: Int): BeadreelState {
        if (stage == ShelfbeadreelStage.Failed) {
            return reject()
        }

        val clamped = n < ROW_MIN || n > ROW_MAX
        rows = n.coerceIn(ROW_MIN, ROW_MAX)
        val idempotent = rawRows != null && rawTendril != null && rawRows == n && rawTendril == tendril
        rawRows = n
        rowsKnown = true

        recomputeContinuity()
        severed = isSevered()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbeadreelMark.CLAMPED
            }
            severed -> {
                // 断卷归属卷须维度：珠列事件只回读标记，不重复累计 severedCount。
                degraded = true
                lastMark = ShelfbeadreelMark.SEVERED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfbeadreelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfbeadreelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTendril(l: Float): BeadreelState {
        if (stage == ShelfbeadreelStage.Failed) {
            return reject()
        }
        // 判据⑥：未设珠列时卷须上报被拒，快照保持 Empty。
        if (!rowsKnown) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("卷须长非有限值：$l")
            return state
        }

        val clamped = l < TENDRIL_MIN || l > TENDRIL_MAX
        tendril = l.coerceIn(TENDRIL_MIN, TENDRIL_MAX)
        val idempotent = rawRows != null && rawTendril != null && rawRows == rows && rawTendril == l
        rawTendril = l
        tendrilKnown = true

        recomputeContinuity()
        severed = isSevered()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbeadreelMark.CLAMPED
            }
            severed -> {
                degraded = true
                stats = stats.copy(severedCount = stats.severedCount + 1)
                lastMark = ShelfbeadreelMark.SEVERED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfbeadreelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfbeadreelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): BeadreelState {
        rows = ROW_MIN
        tendril = TENDRIL_MIN
        rowsKnown = false
        tendrilKnown = false
        severed = false
        continuity = 0f
        rawRows = null
        rawTendril = null
        degraded = false
        stage = ShelfbeadreelStage.Empty
        reason = null
        lastMark = ShelfbeadreelMark.PLAIN
        return publish()
    }

    /** 判据③：连续纹样 = min(1, 珠列/12×0.5 + 卷须/80×0.5)，再钳到 [0, 1]。 */
    private fun recomputeContinuity() {
        val rowTerm = rows.toFloat() / ROW_BASE * ROW_WEIGHT
        val tendrilTerm = tendril / TENDRIL_BASE * TENDRIL_WEIGHT
        continuity = min(CONTINUITY_MAX, (rowTerm + tendrilTerm).coerceIn(0f, CONTINUITY_MAX))
    }

    /** 判据④：卷须长已上报且钳制后严格小于 12mm 判断卷；未上报前不触发。 */
    private fun isSevered(): Boolean {
        return tendrilKnown && tendril < SEVER_GATE
    }

    private fun refreshStage() {
        if (stage == ShelfbeadreelStage.Failed) {
            return
        }
        stage = when {
            !rowsKnown -> ShelfbeadreelStage.Empty
            degraded -> ShelfbeadreelStage.Degraded
            else -> ShelfbeadreelStage.Ready
        }
    }

    private fun reject(): BeadreelState {
        lastMark = ShelfbeadreelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfbeadreelStage.Failed
        lastMark = ShelfbeadreelMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): BeadreelState {
        state = BeadreelState(
            spec = BeadreelSpec(beadRowCount = rows, tendrilLengthMm = tendril),
            continuity = continuity,
            severed = severed,
        )
        return state
    }
}
