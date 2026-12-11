package io.legado.app.ui.book.read.ink

/**
 * 卷轴形态的滚动算术（长计划 N-025 的纯逻辑层）。
 *
 * 为什么先把算术抽出来：卷轴要「列随指走、松手吸附」，但真正决定手感的是三个数——
 * 当前滚到第几页、页内位移多少、松手后该落到哪一页。这三个数算不对，
 * 画面做得再细也会出现「滑过头一格」或「松手回弹到上一页」。
 *
 * 三条口径与反例：
 *  1. **吸附按「过半即翻」**：位移超过半页就落到下一页，而不是按速度猜——
 *     按速度猜在慢速拖动时几乎必然回弹，用户会觉得页面「粘手」；
 *  2. **越界钳在首末页**：卷轴到章首再往上拉不许出现负页，到章末再往下拉不许出现「空白页」；
 *  3. **预取窗口 ±1 页**：只多画一页就够，多画会白烧内存，不画会在滑动时露白。
 */
object ScrollPaging {

    /** 预取半径：当前页前后各一页。 */
    const val PREFETCH_RADIUS = 1

    /**
     * 滚到第几页。
     *
     * @param scrollPx 累计滚动像素（向下为正）
     * @param pageExtentPx 一页的滚动长度；非正数按 1 兜底（防除零把页号算成 NaN/∞）
     * @param pageCount 总页数；非正返回 0 页
     */
    fun pageAt(scrollPx: Float, pageExtentPx: Float, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val extent = if (pageExtentPx.isFinite() && pageExtentPx > 0f) pageExtentPx else 1f
        val raw = (scrollPx / extent).toInt()
        return raw.coerceIn(0, pageCount - 1)
    }

    /** 页内位移（0..extent），供绘制时把整页往上顶。 */
    fun offsetInPage(scrollPx: Float, pageExtentPx: Float, pageCount: Int): Float {
        if (pageCount <= 0) return 0f
        val extent = if (pageExtentPx.isFinite() && pageExtentPx > 0f) pageExtentPx else 1f
        val page = pageAt(scrollPx, extent, pageCount)
        val within = scrollPx - page * extent
        return within.coerceIn(0f, extent)
    }

    /**
     * 松手后的吸附目标页。
     *
     * @param currentPage 松手时所在页
     * @param offsetInPage 页内位移
     * @param extent 一页长度
     * @param velocityPxPerSec 手指速度（正 = 向下 = 往后翻）；只用来判断「甩一下」，
     *        阈值 [FLING_PX_PER_SEC] 以下一律按过半吸附
     */
    fun snapTarget(
        currentPage: Int,
        offsetInPage: Float,
        extent: Float,
        velocityPxPerSec: Float,
        pageCount: Int,
    ): Int {
        if (pageCount <= 0) return 0
        val page = currentPage.coerceIn(0, pageCount - 1)
        val safeExtent = if (extent.isFinite() && extent > 0f) extent else 1f
        val fling = if (velocityPxPerSec.isFinite()) velocityPxPerSec else 0f
        val step = when {
            fling >= FLING_PX_PER_SEC -> 1
            fling <= -FLING_PX_PER_SEC -> -1
            // 过半即翻：这才是慢速拖动时唯一不粘手的判据。
            offsetInPage > safeExtent * 0.5f -> 1
            offsetInPage < -safeExtent * 0.5f -> -1
            else -> 0
        }
        return (page + step).coerceIn(0, pageCount - 1)
    }

    /** 需要预渲染的页（含当前页，去重后按页序升序）。 */
    fun prefetchWindow(currentPage: Int, pageCount: Int, radius: Int = PREFETCH_RADIUS): IntRange {
        if (pageCount <= 0) return IntRange.EMPTY
        val page = currentPage.coerceIn(0, pageCount - 1)
        val r = radius.coerceAtLeast(0)
        return (page - r).coerceAtLeast(0)..(page + r).coerceAtMost(pageCount - 1)
    }

    /** 「甩一下」阈值：1200px/s，约等于成年人快速划一下的一半速度。 */
    const val FLING_PX_PER_SEC = 1200f
}
