package io.legado.app.core.text.layout.toc

/**
 * 引导点排布结果。
 *
 * @property dots 可放下的引导点数；0 时退化为空格间隙。
 * @property gapWidth 标题尾与页码首之间的总余量（px）。
 * @property dotRunWidth 点线实际占用宽（含点间基础间距）。
 * @property extraSpacingPerGap 余量补入每个点间缝的附加宽（px）。
 * @property trailWidth 间距补足后落在点线尾部的余量（px）。
 * @property noDots 点数为 0：余量不足一个点宽，退化为空格。
 * @property pageLeft 页码左缘 x；页码右缘对齐版心右缘。
 */
data class LeaderLayout(
    val dots: Int,
    val gapWidth: Int,
    val dotRunWidth: Int,
    val extraSpacingPerGap: Int,
    val trailWidth: Int,
    val noDots: Boolean,
    val pageLeft: Int,
)

/**
 * 标题—页码引导点算式：给定标题宽、页码宽、版心宽，算可放点数与余量分配。
 *
 * 余量分配次序（先间距后尾部）：余量优先补进相邻点之间的缝，剩余再落尾部；
 * 这样点线在版心内尽量拉满，页码仍贴右缘。点宽 / 点距由调用方注入，本层不绘点。
 */
class LeaderDots(
    private val dotWidth: Int = 6,
    private val dotSpacing: Int = 4,
) {
    /**
     * 排布一段引导点。入参为几何宽（px），本层不折标题、不缩页码。
     */
    fun layout(titleWidth: Int, pageWidth: Int, contentWidth: Int): LeaderLayout {
        val pageLeft = contentWidth - pageWidth
        val gapWidth = (contentWidth - titleWidth - pageWidth).coerceAtLeast(0)
        val safeDot = dotWidth.coerceAtLeast(0)
        val safeGap = dotSpacing.coerceAtLeast(0)

        // 余量连一个点宽都放不下：退化为空格，不强行塞半点。
        if (safeDot <= 0 || gapWidth < safeDot) {
            return LeaderLayout(
                dots = 0,
                gapWidth = gapWidth,
                dotRunWidth = 0,
                extraSpacingPerGap = 0,
                trailWidth = gapWidth,
                noDots = true,
                pageLeft = pageLeft,
            )
        }

        // k 个点占宽 = k·点宽 +(k−1)·点距；反解最大 k。
        val pitch = safeDot + safeGap
        val dots = ((gapWidth + safeGap) / pitch).coerceAtLeast(1)
        val dotRunWidth = dots * safeDot + (dots - 1) * safeGap
        val remainder = gapWidth - dotRunWidth

        // 先补点间缝：每缝均分附加宽；除不尽的零头落尾部。
        val gaps = dots - 1
        val extraPerGap = if (gaps > 0) remainder / gaps else 0
        val trail = if (gaps > 0) remainder % gaps else remainder

        return LeaderLayout(
            dots = dots,
            gapWidth = gapWidth,
            dotRunWidth = dotRunWidth,
            extraSpacingPerGap = extraPerGap,
            trailWidth = trail,
            noDots = false,
            pageLeft = pageLeft,
        )
    }
}
