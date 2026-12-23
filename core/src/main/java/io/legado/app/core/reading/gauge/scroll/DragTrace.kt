package io.legado.app.core.reading.gauge.scroll

import io.legado.app.core.reading.gauge.tick.TickRange

/**
 * 一次拖动轨迹：起止像素、起点是否落在条内、位移是否短到判点击；不可变纯数据。
 *
 * 〔口径〕
 * - 起止像素非有限回落 0；起点用 [TickRange.contains] 判条内（闭区间，端点含等号）。
 * - 点击判定：|end − start| ≤ [clickSlopPx] 记点击，否则记拖动；slop 非有限或负值钳到 0。
 * - 轨迹只记录几何事实，不提交进度；提交 / 取消口径见 [DragCommit]。
 */
data class DragTrace(
    val startPx: Double,
    val endPx: Double,
    val inside: Boolean,
    val isClick: Boolean,
) {

    companion object {
        fun of(
            startPx: Double,
            endPx: Double,
            range: TickRange,
            clickSlopPx: Double,
        ): DragTrace {
            val start = if (startPx.isFinite()) startPx else 0.0
            val end = if (endPx.isFinite()) endPx else 0.0
            val inside = range.contains(start)
            val slop = if (clickSlopPx.isFinite()) Math.max(0.0, clickSlopPx) else 0.0
            val isClick = Math.abs(end - start) <= slop
            return DragTrace(start, end, inside, isClick)
        }
    }
}
