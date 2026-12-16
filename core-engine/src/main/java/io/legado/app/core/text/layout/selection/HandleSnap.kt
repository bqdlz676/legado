package io.legado.app.core.text.layout.selection

/**
 * 手柄端：起始端吸字的起始边界，结束端吸字的结束边界（半开）。
 *
 * 〔横排〕起始沿取字左沿、结束沿取字右沿；〔竖排〕起始沿取字上沿、结束沿取字下沿，
 * 纵向 / 横向中心对齐字身，避免手柄压在字缝线上。
 */
enum class HandleSide { START, END }

/**
 * 吸附结果：钳定后的字符序号与边界坐标，[snapped] 表示是否发生了纠正。
 *
 * [snapped] 为 true 的两种情形：序号越出网格被钳到首 / 末字；触点未压在字内
 * （行间 / 字间衰减命中最近邻）。字内直取不纠正时为 false，坐标仍对齐字边界。
 * [atFirst] / [atLast] 供上层判断是否已顶到文本首尾，隐藏越界侧手柄。
 */
data class SnapResult(
    val ordinal: Int,
    val x: Float,
    val y: Float,
    val snapped: Boolean,
    val atFirst: Boolean,
    val atLast: Boolean,
)

/**
 * 选区手柄吸附：把落点序号对齐到字的起始 / 结束边界，越行范围钳到首末字符。
 *
 * 〔粒度口径〕吸附以整字为单位，不按像素逐位贴边；字间距内的触点归最近邻字，
 * 单字选不中属粒度过粗，由上层词界扩选（[WordBoundary]）兜，本件不做半个字吸附。
 */
class HandleSnap(
    private val grid: HitGrid,
    private val vertical: Boolean = false,
) {

    /** 按序号直接吸附；越界钳到首 / 末字符。 */
    fun snap(ordinal: Int, side: HandleSide): SnapResult {
        if (grid.size == 0) return SnapResult(0, 0f, 0f, false, atFirst = true, atLast = true)
        val first = grid.firstOrdinal()
        val last = grid.lastOrdinal()
        var target = ordinal
        val clamped: Boolean
        when {
            target < first -> { target = first; clamped = true }
            target > last -> { target = last; clamped = true }
            else -> clamped = false
        }
        val cell = grid.cellAt(target)
            ?: return SnapResult(target, 0f, 0f, snapped = true, target == first, target == last)
        val (x, y) = anchor(cell, side)
        return SnapResult(
            ordinal = target,
            x = x,
            y = y,
            snapped = clamped,
            atFirst = target == first,
            atLast = target == last,
        )
    }

    /** 按触点坐标吸附：先命中网格取最近邻字，再对齐边界；字外触点标记吸附纠正。 */
    fun snapHit(x: Float, y: Float, side: HandleSide): SnapResult {
        if (grid.size == 0) return snap(0, side)
        val hit = grid.hitTest(x, y)
        val base = if (hit.ordinal < 0) {
            snap(grid.firstOrdinal(), side)
        } else {
            snap(hit.ordinal, side)
        }
        return base.copy(snapped = base.snapped || !hit.inside)
    }

    /** 取边界锚点坐标：横排贴左右沿、竖排贴上下沿，另一轴对齐字身中心。 */
    private fun anchor(cell: CharBox, side: HandleSide): Pair<Float, Float> = when (side) {
        HandleSide.START ->
            if (vertical) cell.centerX to cell.top else cell.left to cell.centerY
        HandleSide.END ->
            if (vertical) cell.centerX to cell.bottom else cell.right to cell.centerY
    }
}
