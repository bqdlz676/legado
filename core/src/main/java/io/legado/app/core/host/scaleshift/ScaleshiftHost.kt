package io.legado.app.core.host.scaleshift

/**
 * 鳞纹错位装配迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（整数几何）：
 * - 先判负值落 Failed，再判鳞径或行数为零落 Empty；
 * - 实际偏移 = 错位量对鳞径取模，除法与取模前先判鳞径非零；
 * - 实际偏移 < 鳞径 / 2 判相邻行重叠，落 Degraded；半数行数 = 总行数 / 2；
 * - 四态 Ready / Degraded / Empty / Failed，Failed 一旦落定不被常规事件覆盖。
 */
class ScaleshiftHost {

    /** 当前错位结果（不可变，外部只读）。 */
    var state: ShiftResult = ShiftResult(
        requestedOffset = 0,
        scaleDiameter = 0,
        rowCount = 0,
        effectiveOffset = 0,
        halfRows = 0,
        pairedRows = 0,
        overlap = false,
        mirrorOffset = 0,
        leadGap = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ShiftStage = ShiftStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShiftMark = ShiftMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScaleshiftStats = ScaleshiftStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: ShiftEvent): ShiftResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShiftEvent.Arrange -> onArrange(event)
            ShiftEvent.Reset -> onReset()
        }
    }

    private fun onArrange(e: ShiftEvent.Arrange): ShiftResult {
        if (e.staggerOffset < 0 || e.scaleDiameter < 0 || e.rowCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ShiftMark.INVALID
            lastHint = "invalid-shift-input"
            reasonCode = CODE_INVALID_INPUT
            stage = ShiftStage.Failed
            return state
        }
        if (e.scaleDiameter == 0) {
            return markEmpty(
                mark = ShiftMark.DIAM_ZERO,
                hint = "shift-diam-zero",
                offset = e.staggerOffset,
                diam = e.scaleDiameter,
                rows = e.rowCount,
            )
        }
        if (e.rowCount == 0) {
            return markEmpty(
                mark = ShiftMark.ROW_ZERO,
                hint = "shift-row-zero",
                offset = e.staggerOffset,
                diam = e.scaleDiameter,
                rows = e.rowCount,
            )
        }
        val effectiveOffset = e.staggerOffset % e.scaleDiameter
        val half = e.scaleDiameter / 2
        val overlap = effectiveOffset < half
        val halfRows = e.rowCount / 2
        val pairedRows = e.rowCount - halfRows
        val mirrorOffset = e.scaleDiameter - effectiveOffset
        val leadGap = if (overlap) half - effectiveOffset else effectiveOffset - half
        state = ShiftResult(
            requestedOffset = e.staggerOffset,
            scaleDiameter = e.scaleDiameter,
            rowCount = e.rowCount,
            effectiveOffset = effectiveOffset,
            halfRows = halfRows,
            pairedRows = pairedRows,
            overlap = overlap,
            mirrorOffset = mirrorOffset,
            leadGap = leadGap,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            overlapCount = stats.overlapCount + if (overlap) 1 else 0,
            rowTotal = stats.rowTotal + e.rowCount,
            offsetTotal = stats.offsetTotal + effectiveOffset,
        )
        lastMark = if (overlap) ShiftMark.OVERLAP else ShiftMark.READY
        lastHint = if (overlap) "shift-overlap-offset" else ""
        refreshStage(overlap)
        return state
    }

    private fun markEmpty(
        mark: ShiftMark,
        hint: String,
        offset: Int,
        diam: Int,
        rows: Int,
    ): ShiftResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        state = ShiftResult(
            requestedOffset = offset,
            scaleDiameter = diam,
            rowCount = rows,
            effectiveOffset = 0,
            halfRows = 0,
            pairedRows = 0,
            overlap = false,
            mirrorOffset = 0,
            leadGap = 0,
        )
        configured = true
        stage = ShiftStage.Empty
        return state
    }

    private fun onReset(): ShiftResult {
        state = ShiftResult(
            requestedOffset = 0,
            scaleDiameter = 0,
            rowCount = 0,
            effectiveOffset = 0,
            halfRows = 0,
            pairedRows = 0,
            overlap = false,
            mirrorOffset = 0,
            leadGap = 0,
        )
        configured = false
        stage = ShiftStage.Empty
        reasonCode = 0
        lastMark = ShiftMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(overlap: Boolean) {
        if (stage == ShiftStage.Failed) return
        stage = when {
            !configured -> ShiftStage.Empty
            overlap -> ShiftStage.Degraded
            else -> ShiftStage.Ready
        }
    }

    companion object {
        /** 非法入参原因码。 */
        const val CODE_INVALID_INPUT = 1
    }
}
