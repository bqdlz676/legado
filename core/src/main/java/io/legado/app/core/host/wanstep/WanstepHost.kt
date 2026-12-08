package io.legado.app.core.host.wanstep

/**
 * 万字不到头纹铺排状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：单元数、边长 ≥0 合法，负值落 Failed；单元为零落 CELL_ZERO，边长为零落 SIDE_ZERO；
 * 列数 = 方阵外包列数（最小 k 使 k*k ≥ cells），行数 = ceil(cells/cols)，除法前先判列数为零；
 * 总宽高 = 列数/行数 × 边长；cells % cols != 0 判末行未满，落 Degraded 并建议错位补边。
 * nowMs 仅入参透传，不取系统时钟。
 */
class WanstepHost {

    /** 当前铺排结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        cells = 0,
        side = 0,
        cols = 0,
        rows = 0,
        totalWidth = 0,
        totalHeight = 0,
        needOffset = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WanstepStats = WanstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.cells < 0 || e.side < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "wanstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.cells == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.CELL_ZERO
            lastHint = "wanstep-cell-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CELL_ZERO,
                messageKey = "wanstep-cell-zero",
                adviceKey = "wanstep-advice-add-cells",
                resolved = false,
                cells = 0,
                side = e.side,
                cols = 0,
                rows = 0,
                totalWidth = 0,
                totalHeight = 0,
                needOffset = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.side == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.SIDE_ZERO
            lastHint = "wanstep-side-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.SIDE_ZERO,
                messageKey = "wanstep-side-zero",
                adviceKey = "wanstep-advice-set-side",
                resolved = false,
                cells = e.cells,
                side = 0,
                cols = 0,
                rows = 0,
                totalWidth = 0,
                totalHeight = 0,
                needOffset = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val cols = ceilSqrt(e.cells)
        val rows = if (cols == 0) 0 else (e.cells + cols - 1) / cols
        val totalWidth = cols * e.side
        val totalHeight = rows * e.side
        val needOffset = e.cells % cols != 0
        if (needOffset) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                offsetCount = stats.offsetCount + 1,
            )
            lastMark = StepMark.ROW_INCOMPLETE
            lastHint = "wanstep-row-incomplete"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.ROW_INCOMPLETE,
                messageKey = "wanstep-row-incomplete",
                adviceKey = "wanstep-advice-offset-edge",
                resolved = false,
                cells = e.cells,
                side = e.side,
                cols = cols,
                rows = rows,
                totalWidth = totalWidth,
                totalHeight = totalHeight,
                needOffset = true,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "wanstep-ready",
            adviceKey = "wanstep-advice-none",
            resolved = true,
            cells = e.cells,
            side = e.side,
            cols = cols,
            rows = rows,
            totalWidth = totalWidth,
            totalHeight = totalHeight,
            needOffset = false,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            cells = 0,
            side = 0,
            cols = 0,
            rows = 0,
            totalWidth = 0,
            totalHeight = 0,
            needOffset = false,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    private fun ceilSqrt(n: Int): Int {
        var k = 1
        while (k.toLong() * k.toLong() < n.toLong()) {
            k += 1
        }
        return k
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
