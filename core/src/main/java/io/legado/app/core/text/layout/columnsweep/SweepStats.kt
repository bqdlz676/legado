package io.legado.app.core.text.layout.columnsweep

import kotlin.math.abs

/**
 * 列平移记账只读快照。
 *
 * @property pageCount 登记页数（按 [SweepStats.recordPage] 累计）。
 * @property invalidCount 非法几何 / 非法阈值次数。
 * @property clampedCount 列定位越界钳制次数。
 * @property inGapCount 落缝次数。
 * @property stillCount 原地不动次数。
 * @property overStartCount 越首列钳回次数。
 * @property overEndCount 越末列钳回次数。
 * @property snappedCount 不足一列抬一整列次数。
 * @property settleHereCount 低速原地吸附次数。
 * @property forwardCount 高速前向一列次数。
 * @property backwardCount 高速回退一列次数。
 * @property avgMovedCols 平均每次平移列数（绝对值口径）；无平移记 0.0。
 * @property settleCount 松手吸附回执总次数（被吸附次数）。
 * @property maxCol 登记到的最大列号；无登记记 0。
 */
data class SweepStatsSnapshot(
    val pageCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val inGapCount: Int,
    val stillCount: Int,
    val overStartCount: Int,
    val overEndCount: Int,
    val snappedCount: Int,
    val settleHereCount: Int,
    val forwardCount: Int,
    val backwardCount: Int,
    val avgMovedCols: Double,
    val settleCount: Int,
    val maxCol: Int,
)

/**
 * 列平移记账：定位、平移、吸附三处回执分别录入，集中收口，对外只出只读快照。
 *
 * 为什么统计与裁决分离：触摸拖动、松手吸附、翻页重排各有入口，分散自报会让口径漂移；
 * 单一计数器收口后，调试与回放不得就地改计数。
 */
class SweepStats {

    private var _pages = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _inGap = 0
    private var _still = 0
    private var _overStart = 0
    private var _overEnd = 0
    private var _snapped = 0
    private var _settleHere = 0
    private var _forward = 0
    private var _backward = 0
    private var _settle = 0
    private var movedSum = 0
    private var movedN = 0
    private var _maxCol = 0

    /** 登记一页（跨章重排后逐页入账）。 */
    fun recordPage() {
        _pages++
    }

    /** 录入一次列定位回执：invalid / clamped / inGap 分别入账。 */
    fun recordIndex(result: ColumnIndexResult) {
        when (result.flag) {
            ColumnIndexResult.Flag.VALID -> Unit
            ColumnIndexResult.Flag.INVALID -> _invalid++
            ColumnIndexResult.Flag.CLAMPED -> _clamped++
            ColumnIndexResult.Flag.IN_GAP -> _inGap++
        }
        trackMax(result.col)
    }

    /** 录入一次平移回执：方向与标记入账，平移列数绝对值并入平均；同时记最大列号。 */
    fun recordSweep(result: SweepResult) {
        when (result.flag) {
            SweepResult.Flag.NORMAL -> Unit
            SweepResult.Flag.STILL -> _still++
            SweepResult.Flag.OVER_START -> _overStart++
            SweepResult.Flag.OVER_END -> _overEnd++
            SweepResult.Flag.SNAPPED -> _snapped++
            SweepResult.Flag.INVALID -> _invalid++
        }
        movedSum += abs(result.moved)
        movedN++
        trackMax(result.col)
    }

    /** 录入一次松手吸附回执：被吸附次数与方向分别入账。 */
    fun recordSettle(result: SettleResult) {
        _settle++
        when (result.flag) {
            SettleResult.Flag.SETTLE_HERE -> _settleHere++
            SettleResult.Flag.FORWARD -> _forward++
            SettleResult.Flag.BACKWARD -> _backward++
            SettleResult.Flag.INVALID -> _invalid++
        }
        trackMax(result.col)
    }

    private fun trackMax(col: Int) {
        if (col > _maxCol) _maxCol = col
    }

    /** 只读快照：平均列数由登记现场折算，无录入记 0。 */
    fun snapshot(): SweepStatsSnapshot {
        val avg = if (movedN > 0) movedSum.toDouble() / movedN else 0.0
        return SweepStatsSnapshot(
            pageCount = _pages,
            invalidCount = _invalid,
            clampedCount = _clamped,
            inGapCount = _inGap,
            stillCount = _still,
            overStartCount = _overStart,
            overEndCount = _overEnd,
            snappedCount = _snapped,
            settleHereCount = _settleHere,
            forwardCount = _forward,
            backwardCount = _backward,
            avgMovedCols = avg,
            settleCount = _settle,
            maxCol = _maxCol,
        )
    }
}
