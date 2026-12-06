package io.legado.app.core.emptystate.ornament.ring

/**
 * 一次插画编排留痕：点数、弧道数、环段数、是否降档。纯事实记录，不累加聚合，
 * 聚合平均与趋势统计留在上层；负数计数钳 0，不抛异常。
 *
 * @param dotCount 本次编排墨点个数。
 * @param arcLaneCount 本次编排绢纹弧道数。
 * @param ringSegmentCount 本次编排保留下来的环段数。
 * @param downgraded 是否因容量 / 帧率触发降档（减点减道）；false 为满档编排。
 */
data class OrnamentTrace(
    val dotCount: Int,
    val arcLaneCount: Int,
    val ringSegmentCount: Int,
    val downgraded: Boolean,
) {

    companion object {

        /** 记录一次编排；计数负者钳 0，降档布尔原样落痕。 */
        fun record(
            dots: Int,
            arcs: Int,
            rings: Int,
            downgraded: Boolean,
        ): OrnamentTrace = OrnamentTrace(
            dotCount = dots.coerceAtLeast(0),
            arcLaneCount = arcs.coerceAtLeast(0),
            ringSegmentCount = rings.coerceAtLeast(0),
            downgraded = downgraded,
        )
    }
}
