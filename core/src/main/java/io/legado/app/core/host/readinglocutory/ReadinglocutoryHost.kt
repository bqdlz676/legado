package io.legado.app.core.host.readinglocutory

import kotlin.math.min

/**
 * 阅读对谈室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，隔间数与吸音率
 * 钳制、交谈清晰折算与串音判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cellCount 钳到 [1, 12]，越界计 clamped。
 * - ② absorptionRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ privacy = min(1, 隔间/12×0.4 + 吸音率×0.6)，钳到 [0, 1]。
 * - ④ absorptionRatio < 0.35 时 crosstalk = true，计 crosstalk。
 * - ⑤ 同隔间同吸音率重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / crosstalk）/ Empty（未设隔间）/ Failed。
 */
class ReadinglocutoryHost {

    private companion object {
        /** 隔间数下限（判据①）。 */
        const val CELL_MIN = 1

        /** 隔间数上限（判据①）。 */
        const val CELL_MAX = 12

        /** 吸音率下限（判据②）。 */
        const val ABS_MIN = 0f

        /** 吸音率上限（判据②）。 */
        const val ABS_MAX = 1f

        /** 隔间折算分母：满清晰对应隔间 12（判据③）。 */
        const val CELL_BASE = 12f

        /** 隔间权重（判据③）。 */
        const val CELL_WEIGHT = 0.4f

        /** 吸音率权重（判据③）。 */
        const val ABS_WEIGHT = 0.6f

        /** 清晰归一上限（判据③）。 */
        const val PRIV_MAX = 1f

        /** 串音阈值：钳制后吸音率严格小于该值判串音（判据④）。 */
        const val CROSS_GATE = 0.35f
    }

    /** 当前对谈室快照（不可变，外部只读）。 */
    var state: LocutoryState = LocutoryState(
        spec = LocutorySpec(cellCount = CELL_MIN, absorptionRatio = ABS_MIN),
        privacy = 0f,
        crosstalk = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglocutoryStage = ReadinglocutoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglocutoryMark = ReadinglocutoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglocutoryStats = ReadinglocutoryStats.Empty
        private set

    /** 当前隔间数（已钳制）。 */
    private var cells: Int = CELL_MIN

    /** 当前吸音率（已钳制）。 */
    private var absorption: Float = ABS_MIN

    /** 是否已设隔间数（判据⑥ Empty 口径）。 */
    private var cellsKnown: Boolean = false

    /** 是否已设吸音率；次维未齐套前不据默认零值判串音（判据④守卫）。 */
    private var absorptionKnown: Boolean = false

    /** 当前串音标记（快照回读）。 */
    private var crosstalk: Boolean = false

    /** 当前交谈清晰（快照回读）。 */
    private var privacy: Float = 0f

    /** 降级置位：发生过 clamped / crosstalk 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglocutoryEvent): LocutoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglocutoryEvent.SetCells -> onSetCells(event.n)
            is ReadinglocutoryEvent.SetAbsorption -> onSetAbsorption(event.r)
            ReadinglocutoryEvent.Reset -> onReset()
        }
    }

    private fun onSetCells(n: Int): LocutoryState {
        if (stage == ReadinglocutoryStage.Failed) {
            return reject()
        }

        val oldCells = cells
        val oldAbs = absorption
        val clamped = n < CELL_MIN || n > CELL_MAX
        cells = n.coerceIn(CELL_MIN, CELL_MAX)
        val idempotent = cellsKnown && cells == oldCells && absorption == oldAbs
        cellsKnown = true

        recomputePrivacy()
        // 次维（吸音率）未齐套前不据默认零值判串音；串音归属吸音率维度。
        crosstalk = absorptionKnown && isCrosstalk()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglocutoryMark.CLAMPED
            }
            crosstalk -> {
                // 串音归属吸音率维度：隔间事件只回读标记，不重复累计 crosstalkCount。
                degraded = true
                lastMark = ReadinglocutoryMark.CROSSTALK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglocutoryMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglocutoryMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetAbsorption(r: Float): LocutoryState {
        if (stage == ReadinglocutoryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设隔间时吸音率上报被拒，快照保持 Empty。
        if (!cellsKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("吸音率非有限值：$r")
            return state
        }

        val oldCells = cells
        val oldAbs = absorption
        val clamped = r < ABS_MIN || r > ABS_MAX
        absorption = r.coerceIn(ABS_MIN, ABS_MAX)
        val idempotent = cellsKnown && cells == oldCells && absorption == oldAbs
        absorptionKnown = true

        recomputePrivacy()
        crosstalk = isCrosstalk()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglocutoryMark.CLAMPED
            }
            crosstalk -> {
                degraded = true
                stats = stats.copy(crosstalkCount = stats.crosstalkCount + 1)
                lastMark = ReadinglocutoryMark.CROSSTALK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglocutoryMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglocutoryMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：清晰 = min(1, 隔间/12×0.4 + 吸音率×0.6)，再钳到 [0, 1]。 */
    private fun recomputePrivacy() {
        val cellTerm = cells.toFloat() / CELL_BASE * CELL_WEIGHT
        val absTerm = absorption * ABS_WEIGHT
        privacy = min(PRIV_MAX, (cellTerm + absTerm).coerceIn(0f, PRIV_MAX))
    }

    /** 判据④：钳制后吸音率严格小于 0.35 判串音。 */
    private fun isCrosstalk(): Boolean {
        return absorption < CROSS_GATE
    }

    private fun onReset(): LocutoryState {
        cells = CELL_MIN
        absorption = ABS_MIN
        cellsKnown = false
        absorptionKnown = false
        crosstalk = false
        privacy = 0f
        degraded = false
        stage = ReadinglocutoryStage.Empty
        reason = null
        lastMark = ReadinglocutoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinglocutoryStage.Failed) {
            return
        }
        stage = when {
            !cellsKnown -> ReadinglocutoryStage.Empty
            degraded -> ReadinglocutoryStage.Degraded
            else -> ReadinglocutoryStage.Ready
        }
    }

    private fun reject(): LocutoryState {
        lastMark = ReadinglocutoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinglocutoryStage.Failed
        lastMark = ReadinglocutoryMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): LocutoryState {
        state = LocutoryState(
            spec = LocutorySpec(cellCount = cells, absorptionRatio = absorption),
            privacy = privacy,
            crosstalk = crosstalk,
        )
        return state
    }
}
