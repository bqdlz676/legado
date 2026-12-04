package io.legado.app.core.text.layout.vertical

/**
 * 竖排中单个字身的落点几何：列号 + 纵向半开区间 + 原文下标。
 *
 * 为什么单列一个值对象：布局、注音、锚点桥接、统计四层都要携带同一个落点；把列号与纵向
 * 区间捆在一起，避免某一层手里只有 column 却要回查 y 坐标。
 *
 * 〔区间口径〕纵向为半开区间 `[yStart, yEnd)`：上界属于下一字，命中判定不把相邻字的起始线
 * 重复算给本字；y 轴向下，原点在版心右上角。
 */
data class VerticalPoint(
    /** 列号：0 为最右列，自右向左递增。 */
    val column: Int,
    /** 字身上沿的 y 坐标（格，含）。 */
    val yStart: Float,
    /** 字身下沿的 y 坐标（格，不含）。 */
    val yEnd: Float,
    /** 对应原文下标（从 0 起），供锚点回链与逐字对齐。 */
    val charIndex: Int,
) {

    /** 字身纵向中线：注音挂点、纵向居中判定都取此值。 */
    val yCenter: Float get() = (yStart + yEnd) / 2f

    /** 半开区间命中：y 落在 `[yStart, yEnd)` 内；下沿贴线不算本字。 */
    fun contains(y: Float): Boolean = y >= yStart && y < yEnd
}
