package io.legado.app.core.text.layout.goldbar

import kotlin.math.max

/**
 * 滑块在轨道上的起点偏移（页面系 px，已含 trackStart）。
 *
 * 〔行程口径〕可用行程 = trackLenPx − thumbLenPx；滚动归一 t = scrollPx / (content−viewport)，
 * 滑块起点 = trackStart + t × 行程。
 * 〔越界口径〕scrollPx <0 或 >content−viewport 钳回 [0, content−viewport]，标 [clamped]；
 * 几何 invalid / hidden 时起点 0、不发标记。
 * 〔超尾口径〕滑块起点 + 滑高超轨道末端时，把起点钳到「滑块末端齐轨道末端」，标 [overrun]；
 * overrun 与 clamped 可同时成立（滑高被最小滑高顶高后比轨道还长）。
 */
object ThumbOffset {

    /**
     * @param scrollPx 当前滚动位置（纸带坐标，px）。
     * @param geometry 轨道几何；invalid / hidden 下返零位。
     */
    fun offset(scrollPx: Double, geometry: BarGeometry): ThumbPosition {
        if (geometry.invalid || geometry.hidden) {
            return ThumbPosition(startPx = 0.0, clamped = false, overrun = false)
        }
        val maxScroll = geometry.contentLenPx - geometry.viewportLenPx
        val scrollClamped = !scrollPx.isFinite() || scrollPx < 0.0 || scrollPx > maxScroll
        val scroll = if (scrollPx.isFinite()) scrollPx.coerceIn(0.0, maxScroll) else 0.0
        val t = if (maxScroll <= 0.0) 0.0 else scroll / maxScroll

        val travel = max(0.0, geometry.trackLenPx - geometry.thumbLenPx)
        val rawStart = geometry.trackStart + t * travel
        val trackEnd = geometry.trackStart + geometry.trackLenPx
        val overrun = rawStart + geometry.thumbLenPx > trackEnd
        val start = if (overrun) trackEnd - geometry.thumbLenPx else rawStart
        return ThumbPosition(startPx = start, clamped = scrollClamped, overrun = overrun)
    }
}

/**
 * 滑块位置结果。
 *
 * @property startPx 滑块起点（页面系 px）。
 * @property clamped 滚动位置被越界钳制过。
 * @property overrun 滑块曾超轨道末端、被钳回末端齐边。
 */
data class ThumbPosition(
    val startPx: Double,
    val clamped: Boolean,
    val overrun: Boolean,
)
