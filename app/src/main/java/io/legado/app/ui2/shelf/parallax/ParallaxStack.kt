package io.legado.app.ui2.shelf.parallax

/**
 * 书架页三层视差表：
 *  - [background] 背景地形，纵深 0，倍率 0.15（最慢，最远）；
 *  - [spine] 书脊，纵深 1，倍率 0.4；
 *  - [overlay] 浮层，纵深 2，倍率 1.0（随页同速，最近）。
 *
 * 倍率随纵深单调递增；[factorOf] 对表外纵深夹回两端，分段线性插值。
 */
object ParallaxStack {

    val background = ParallaxLayer(depth = 0f, parallaxFactor = 0.15f)
    val spine = ParallaxLayer(depth = 1f, parallaxFactor = 0.4f)
    val overlay = ParallaxLayer(depth = 2f, parallaxFactor = 1f)

    /** 固定三层表，顺序即远→近，供渲染层遍历叠放。 */
    val layers: List<ParallaxLayer> = listOf(background, spine, overlay)

    /**
     * 按纵深 [depth] 取视差倍率：0→0.15，1→0.4，2→1.0；
     * depth < 0 取背景倍率，> 2 取浮层倍率，中间分段线性。
     */
    fun factorOf(depth: Float): Float {
        val d = depth.coerceIn(background.depth, overlay.depth)
        return when {
            d <= spine.depth -> lerp(
                background.parallaxFactor,
                spine.parallaxFactor,
                d / spine.depth,
            )

            else -> lerp(
                spine.parallaxFactor,
                overlay.parallaxFactor,
                (d - spine.depth) / (overlay.depth - spine.depth),
            )
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
