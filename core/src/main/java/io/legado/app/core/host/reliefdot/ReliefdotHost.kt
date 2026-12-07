package io.legado.app.core.host.reliefdot

/**
 * 点阵压印判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 行列或点径为负：参数非法，进 Failed 态。
 * - 行数或列数为 0：无网格可排，进 Empty 态。
 * - 点径为 0：未定点径，进 Degraded 态。
 * - 点间余量小于 2：需缩点，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class ReliefdotHost {

    private val recorder = ReliefdotStatsRecorder()

    private var initialized = false
    private var last: DotState = DotState(0, 0, 0, 0L, 0, false, DotKind.None, "", "", "")
    private var lastMark: DotMark = DotMark.OK

    /** 投递一个判定事件，返回点阵只读快照。 */
    fun accept(event: DotEvent): DotState = when (event) {
        is DotEvent.Gauge -> gauge(event.rows, event.cols, event.dotDiameter, event.nowMs)
        is DotEvent.Reset -> onReset()
    }

    /** 检查一组点阵，返回点总数、点间余量与缩点标记。 */
    fun gauge(rows: Int, cols: Int, dotDiameter: Int, nowMs: Long): DotState {
        recorder.recordGauge(nowMs)
        if (rows < MIN_VALUE || cols < MIN_VALUE || dotDiameter < MIN_VALUE) {
            return fail(rows, cols, dotDiameter, "grid parameter invalid")
        }
        val totalDots = rows.toLong() * cols.toLong()
        val gapY = PITCH - dotDiameter
        val shrink = gapY < SHRINK_GAP
        if (rows == ZERO || cols == ZERO) {
            recorder.recordNoGrid()
            initialized = true
            lastMark = DotMark.NO_GRID
            last = DotState(
                rows = rows,
                cols = cols,
                dotDiameter = dotDiameter,
                totalDots = totalDots,
                gapY = gapY,
                shrink = shrink,
                kind = DotKind.NoGrid,
                copyKey = KEY_NO_GRID,
                suggestion = SUGGEST_NO_GRID,
                reason = "rows or cols zero",
            )
            return last
        }
        if (dotDiameter == ZERO) {
            recorder.recordNoDot()
            initialized = true
            lastMark = DotMark.NO_DOT
            last = DotState(
                rows = rows,
                cols = cols,
                dotDiameter = dotDiameter,
                totalDots = totalDots,
                gapY = gapY,
                shrink = shrink,
                kind = DotKind.NoDot,
                copyKey = KEY_NO_DOT,
                suggestion = SUGGEST_NO_DOT,
                reason = "dot diameter zero",
            )
            return last
        }
        if (shrink) {
            recorder.recordCrowded()
            initialized = true
            lastMark = DotMark.CROWDED
            last = DotState(
                rows = rows,
                cols = cols,
                dotDiameter = dotDiameter,
                totalDots = totalDots,
                gapY = gapY,
                shrink = shrink,
                kind = DotKind.Crowded,
                copyKey = KEY_CROWDED,
                suggestion = SUGGEST_CROWDED,
                reason = "dot gap too narrow",
            )
            return last
        }
        initialized = true
        lastMark = DotMark.OK
        last = DotState(
            rows = rows,
            cols = cols,
            dotDiameter = dotDiameter,
            totalDots = totalDots,
            gapY = gapY,
            shrink = shrink,
            kind = DotKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前点阵只读快照。 */
    fun state(): DotState = last

    /** 当前宿主显式状态。 */
    fun stage(): DotStage = when {
        !initialized -> DotStage.Empty
        lastMark == DotMark.NO_GRID -> DotStage.Empty
        lastMark == DotMark.INVALID -> DotStage.Failed
        lastMark == DotMark.NO_DOT -> DotStage.Degraded
        lastMark == DotMark.CROWDED -> DotStage.Degraded
        else -> DotStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReliefdotStats = recorder.snapshot()

    private fun fail(rows: Int, cols: Int, dotDiameter: Int, reason: String): DotState {
        recorder.recordInvalid()
        initialized = true
        lastMark = DotMark.INVALID
        last = DotState(
            rows = rows,
            cols = cols,
            dotDiameter = dotDiameter,
            totalDots = 0L,
            gapY = 0,
            shrink = false,
            kind = DotKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): DotState {
        initialized = false
        lastMark = DotMark.OK
        last = DotState(0, 0, 0, 0L, 0, false, DotKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val PITCH: Int = 24
        const val SHRINK_GAP: Int = 2
        const val KEY_NO_GRID: String = "relief.dot.nogrid"
        const val KEY_NO_DOT: String = "relief.dot.nodot"
        const val KEY_CROWDED: String = "relief.dot.shrink"
        const val SUGGEST_NO_GRID: String = "补全点阵行列后再排布"
        const val SUGGEST_NO_DOT: String = "补定点径后再排点阵"
        const val SUGGEST_CROWDED: String = "缩小点径，留点间余量不少于 2"
    }
}
