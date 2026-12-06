package io.legado.app.core.emptystate.ornament.arc

/**
 * 绢纹弧线宽：按深度档 1..3 取基础粗细，再随弧长（跨角）比例略增；最细不小于 1，
 * 线宽跌破 1 会画成发丝残线，故设硬下限。
 */
object ArcWeight {

    /** 线宽硬下限（抽象像素）。 */
    const val MIN_WIDTH: Int = 1

    /** 各档基础线宽；下标 0 留空不用。 */
    private val BASE_BY_TIER: IntArray = intArrayOf(0, 1, 2, 3)

    /**
     * @param tier 档 1..3；非法档钳到 1。
     * @param arcSpanDeg 弧跨角（度）；≤0 按 1 度兜底，避免除零。
     */
    fun widthFor(tier: Int, arcSpanDeg: Int): Int {
        val t = tier.coerceIn(1, 3)
        val span = arcSpanDeg.coerceAtLeast(1)
        val ratio = span.toFloat() / 360f
        val extra = (ratio * 2).toInt()
        return (BASE_BY_TIER[t] + extra).coerceAtLeast(MIN_WIDTH)
    }
}
