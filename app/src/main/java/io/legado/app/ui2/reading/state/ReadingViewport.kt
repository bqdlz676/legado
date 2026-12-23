package io.legado.app.ui2.reading.state

/**
 * 阅读版心几何（px 语义）。[width]/[height] 为容器尺寸；横纵内边距；[lineSpacing] 行距倍率。
 * 纯数值可单测；所有派生口径都夹到合法区间，负宽 / 极小行高不崩。
 */
data class ReadingViewport(
    val width: Int,
    val height: Int,
    val paddingHorizontal: Int,
    val paddingVertical: Int,
    val lineSpacing: Float,
) {

    /** 版心可用文字宽：容器宽减两侧内边距；夹到 ≥0，不出现负宽。 */
    fun textWidthPx(): Int = (width - 2 * paddingHorizontal).coerceAtLeast(0)

    /**
     * 每页可排行数：版心高除以单行高 [lineHeightPx]（px，由上层字体尺寸回灌）。
     * 行高 ≤0 时按 1px 计；版心高不足一行时保底 1 行，至少给一处可排区域。
     */
    fun linesPerPage(lineHeightPx: Float): Int {
        val usableHeight = (height - 2 * paddingVertical).toFloat().coerceAtLeast(0f)
        val lineHeight = lineHeightPx.coerceAtLeast(1f)
        return maxOf(1, (usableHeight / lineHeight).toInt())
    }
}
