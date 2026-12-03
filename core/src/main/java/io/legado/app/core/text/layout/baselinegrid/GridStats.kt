package io.legado.app.core.text.layout.baselinegrid

import kotlin.math.abs

/**
 * 栅格记账只读快照。
 *
 * @property pageCount 登记页数（按跨页回执累计）。
 * @property invalidCount 规格非法 / 吸附越界次数。
 * @property clampedCount 负缝钳制次数。
 * @property raisedCount 零步长抬升 / 向下取整落 0 抬一阶次数。
 * @property onGridCount 恰落栅格线次数。
 * @property upCount 向上吸附次数。
 * @property downCount 向下吸附次数。
 * @property minOneCount 不足一阶抬到一阶次数。
 * @property noLineCount 不足一阶返空行位的页数。
 * @property unevenCount 相邻页行数差超上限的回执批次数。
 * @property emptyCount 空页高列表回执批次数。
 * @property avgLinesPerPage 平均每页行数；无登记记 0.0。
 * @property maxLineSpread 登记页中最大行数差；无登记记 0。
 * @property avgSnapOffset 平均吸附偏移绝对值；无吸附记 0.0。
 */
data class GridStatsSnapshot(
    val pageCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val raisedCount: Int,
    val onGridCount: Int,
    val upCount: Int,
    val downCount: Int,
    val minOneCount: Int,
    val noLineCount: Int,
    val unevenCount: Int,
    val emptyCount: Int,
    val avgLinesPerPage: Double,
    val maxLineSpread: Int,
    val avgSnapOffset: Double,
)

/**
 * 栅格记账：规格、吸附、补齐、跨页四处回执分别录入，集中收口，对外只出只读快照。
 *
 * 为什么统计与裁决分离：逐页吸附、整章补齐、跨页对读各有入口，分散自报会让口径漂移；
 * 单一计数器收口后，调试与回放不得就地改计数。
 */
class GridStats {

    private var _pageCount = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _raised = 0
    private var _onGrid = 0
    private var _up = 0
    private var _down = 0
    private var _minOne = 0
    private var _noLine = 0
    private var _uneven = 0
    private var _empty = 0

    private val lineCounts = mutableListOf<Int>()
    private var snapOffsetSum = 0
    private var snapOffsetN = 0

    /** 录入一份节律规格：invalid / clamped / raised 标记分别入账。 */
    fun recordRhythm(rhythm: Rhythm) {
        if (rhythm.flags.contains(Rhythm.Flag.INVALID)) _invalid++
        if (rhythm.flags.contains(Rhythm.Flag.CLAMPED)) _clamped++
        if (rhythm.flags.contains(Rhythm.Flag.RAISED)) _raised++
    }

    /** 录入一次吸附回执：方向入账，偏移绝对值并入平均；invalid 同样计数。 */
    fun recordSnap(result: SnapResult) {
        when (result.flag) {
            SnapResult.Flag.ON_GRID -> _onGrid++
            SnapResult.Flag.UP -> _up++
            SnapResult.Flag.DOWN -> _down++
            SnapResult.Flag.INVALID -> _invalid++
        }
        snapOffsetSum += abs(result.offset)
        snapOffsetN++
    }

    /** 录入一次补齐回执：minOne / raised 入账。 */
    fun recordIntegral(result: IntegralResult) {
        when (result.flag) {
            IntegralResult.Flag.MIN_ONE -> _minOne++
            IntegralResult.Flag.RAISED -> _raised++
            IntegralResult.Flag.NONE -> Unit
        }
    }

    /** 录入一次跨页回执：页数、空行位页、uneven / empty 批次入账。 */
    fun recordCrossPage(result: CrossPageResult) {
        _pageCount += result.pages.size
        lineCounts += result.pages.map { it.size }
        _noLine += result.pages.count { it.isEmpty() }
        if (result.flags.contains(CrossPageResult.Flag.UNEVEN)) _uneven++
        if (result.flags.contains(CrossPageResult.Flag.EMPTY)) _empty++
    }

    /** 只读快照：均值与极差由登记现场折算，无录入记 0。 */
    fun snapshot(): GridStatsSnapshot {
        val totalLines = lineCounts.sum()
        val avgLines = if (_pageCount > 0) totalLines.toDouble() / _pageCount else 0.0
        val spread = (lineCounts.maxOrNull() ?: 0) - (lineCounts.minOrNull() ?: 0)
        val avgOffset = if (snapOffsetN > 0) snapOffsetSum.toDouble() / snapOffsetN else 0.0
        return GridStatsSnapshot(
            pageCount = _pageCount,
            invalidCount = _invalid,
            clampedCount = _clamped,
            raisedCount = _raised,
            onGridCount = _onGrid,
            upCount = _up,
            downCount = _down,
            minOneCount = _minOne,
            noLineCount = _noLine,
            unevenCount = _uneven,
            emptyCount = _empty,
            avgLinesPerPage = avgLines,
            maxLineSpread = spread,
            avgSnapOffset = avgOffset,
        )
    }
}
