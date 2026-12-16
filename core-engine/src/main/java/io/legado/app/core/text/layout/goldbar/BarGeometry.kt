package io.legado.app.core.text.layout.goldbar

/**
 * 金线滚动条轨道几何：轨道起点、轨道长、内容总长、视口长（px，页面系纵向）。
 *
 * 〔失效口径〕trackStart / trackLenPx / contentLenPx / viewportLenPx 任一非有限或 ≤0
 * 判 [invalid]，比例不再推算；不猜默认轨道。
 * 〔隐藏口径〕内容不超一屏（contentLenPx ≤ viewportLenPx）标 [hidden]，整条滚动条不出画。
 * 〔最小滑高〕thumbLen = trackLen × viewport/content；算出值小于可注入最小滑高
 * （默认 [DEFAULT_MIN_THUMB_PX]）时钳到最小滑高并标 [clamped]；最小滑高注入非正时
 * 回默认值一并标 [clamped]。轨道按最小滑高反算可用行程归上层取用，本件只给钳后滑高。
 */
data class BarGeometry(
    val trackStart: Double,
    val trackLenPx: Double,
    val contentLenPx: Double,
    val viewportLenPx: Double,
    val minThumbPx: Double = DEFAULT_MIN_THUMB_PX,
) {

    /** 四项几何任一非有限或 ≤0：轨道不成立。 */
    val invalid: Boolean = listOf(trackStart, trackLenPx, contentLenPx, viewportLenPx)
        .any { !it.isFinite() || it <= 0.0 }

    /** 内容不足一屏：无滚动行程，整条条隐藏。 */
    val hidden: Boolean = !invalid && contentLenPx <= viewportLenPx

    /** 未钳制前按比例算出的滑高；invalid / hidden 下记 0。 */
    val rawThumbLenPx: Double = if (invalid || hidden) {
        0.0
    } else {
        trackLenPx * viewportLenPx / contentLenPx
    }

    /** 钳到最小滑高后的滑高；invalid / hidden 下记 0。 */
    val thumbLenPx: Double

    /** 最小滑高被顶高，或注入滑高非正被回默认。 */
    val clamped: Boolean

    init {
        val floorBad = !minThumbPx.isFinite() || minThumbPx < 0.0
        val floor = if (floorBad) DEFAULT_MIN_THUMB_PX else minThumbPx
        val hitFloor = rawThumbLenPx < floor
        clamped = !invalid && !hidden && (floorBad || hitFloor)
        thumbLenPx = when {
            invalid || hidden -> 0.0
            hitFloor -> floor
            else -> rawThumbLenPx
        }
    }

    companion object {
        /** 默认最小滑高（px）：极长内容滑块也不能缩成一点抓不住。 */
        const val DEFAULT_MIN_THUMB_PX: Double = 32.0
    }
}
