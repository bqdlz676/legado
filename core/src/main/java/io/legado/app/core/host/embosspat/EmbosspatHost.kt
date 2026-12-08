package io.legado.app.core.host.embosspat

import kotlin.math.min

/**
 * 图案行列与间距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：行列 ≥1、间距 ≥0、版心宽高 ≥1，越界落 Failed；间距大于短边一半夹紧到一半并记 Degraded；
 * 单元尺寸 =（版心轴长 - 间距 ×（个数 - 1））/ 个数，除法前先判零；
 * 可容纳数 = 版心轴长 /（单元 + 间距），超出部分记裁切；单元小于 [MIN_CELL] 同样需裁切。
 */
class EmbosspatHost {

    /** 当前排布结果（不可变，外部只读）。 */
    var state: PatternResult = PatternResult(cellWidth = 0, cellHeight = 0, totalCells = 0, needCrop = false, cropExcess = 0, density = 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: PatternStage = PatternStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PatternMark = PatternMark.FIT
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件时间戳；未排布为 0。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EmbosspatStats = EmbosspatStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再分派到排布判定或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: PatternEvent): PatternResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PatternEvent.Define -> onDefine(event)
            PatternEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: PatternEvent.Define): PatternResult {
        if (e.rows < ROW_MIN || e.cols < COL_MIN || e.gap < GAP_MIN || e.frameWidth < FRAME_MIN || e.frameHeight < FRAME_MIN) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PatternMark.INVALID
            lastHint = "invalid-pattern-grid"
            reasonCode = CODE_INVALID_INPUT
            stage = PatternStage.Failed
            lastEventMs = e.nowMs
            return state
        }
        val span = min(e.frameWidth, e.frameHeight)
        val gapLimit = span / 2
        val gapClamped: Boolean
        val gapAdj: Int
        if (e.gap > gapLimit) {
            gapClamped = true
            gapAdj = gapLimit
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "gap-clamped"
        } else {
            gapClamped = false
            gapAdj = e.gap
            lastHint = ""
        }
        val cellWidth = cellSize(e.frameWidth, e.cols, gapAdj)
        val cellHeight = cellSize(e.frameHeight, e.rows, gapAdj)
        val totalCells = e.rows * e.cols
        val fitCols = fitAxis(e.frameWidth, cellWidth, gapAdj, e.cols)
        val fitRows = fitAxis(e.frameHeight, cellHeight, gapAdj, e.rows)
        val fitable = fitCols * fitRows
        val cropExcess = if (totalCells > fitable) totalCells - fitable else 0
        val belowMin = cellWidth < MIN_CELL || cellHeight < MIN_CELL
        val needCrop = cropExcess > 0 || belowMin
        val density = densityOf(totalCells, e.frameWidth, e.frameHeight)
        state = PatternResult(
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            totalCells = totalCells,
            needCrop = needCrop,
            cropExcess = cropExcess,
            density = density,
        )
        configured = true
        reasonCode = 0
        lastEventMs = e.nowMs
        if (needCrop) {
            stats = stats.copy(cropCount = stats.cropCount + 1)
            lastMark = PatternMark.CROP
        } else {
            stats = stats.copy(fitCount = stats.fitCount + 1)
            lastMark = PatternMark.FIT
        }
        if (gapClamped) lastMark = PatternMark.GAP_CLAMP
        refreshStage()
        return state
    }

    /** 单元尺寸：单列单行直接取轴长；其余先扣间距再均分，剩余为负记 0。 */
    private fun cellSize(axis: Int, count: Int, gap: Int): Int {
        if (count <= 1) return axis
        val spent = gap * (count - 1)
        val rest = axis - spent
        if (rest <= 0) return 0
        return rest / count
    }

    /** 轴上可容纳个数：步长非正按原个数记，否则轴长整除步长并封顶到原个数。 */
    private fun fitAxis(axis: Int, cell: Int, gap: Int, count: Int): Int {
        if (cell <= 0) return 0
        val step = cell + gap
        if (step <= 0) return count
        val fit = axis / step
        return if (fit > count) count else fit
    }

    /** 密度：版心面积为 0 时记 0，避免除零。 */
    private fun densityOf(cells: Int, frameWidth: Int, frameHeight: Int): Int {
        val area = frameWidth * frameHeight
        if (area <= 0) return 0
        return cells * DENSITY_BASE / area
    }

    private fun onReset(): PatternResult {
        state = PatternResult(cellWidth = 0, cellHeight = 0, totalCells = 0, needCrop = false, cropExcess = 0, density = 0)
        configured = false
        stage = PatternStage.Empty
        reasonCode = 0
        lastMark = PatternMark.FIT
        lastHint = ""
        lastEventMs = 0L
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == PatternStage.Failed) return
        stage = when {
            !configured -> PatternStage.Empty
            stats.clampedCount > 0 -> PatternStage.Degraded
            else -> PatternStage.Ready
        }
    }

    companion object {
        const val ROW_MIN = 1
        const val COL_MIN = 1
        const val GAP_MIN = 0
        const val FRAME_MIN = 1
        const val MIN_CELL = 8
        const val DENSITY_BASE = 10000
        const val CODE_INVALID_INPUT = 1
    }
}
