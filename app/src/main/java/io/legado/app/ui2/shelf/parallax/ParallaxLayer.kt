package io.legado.app.ui2.shelf.parallax

/**
 * 书架页单个视差层。
 *
 * @param depth 纵深次序：越小越靠后（远景），越大越靠前（近景）。
 * @param parallaxFactor 滚动位移倍率：1f 随页同速，越小滚动越慢，近大远小形成隆起观感。
 */
data class ParallaxLayer(
    val depth: Float,
    val parallaxFactor: Float,
) {

    /** 该层在滚动量 [scroll]（px，正方向向下）上的位移，纯线性倍率。 */
    fun offsetFor(scroll: Float): Float = scroll * parallaxFactor
}
