package io.legado.app.core.verticaltext.column

import kotlin.math.roundToInt

/**
 * 由页面可用宽与字形尺寸推导列方案。
 * 纯数值计算：不读屏幕密度、不碰 Canvas，结果可被任意渲染层复用。
 */
object ColumnSizer {

    /** gapRatio 合法区间：0=列间无空隙，1=列间距等于列宽；超出先夹紧，防止负间距或过宽空隙。 */
    private fun clampRatio(ratio: Float): Float = when {
        ratio < 0f -> 0f
        ratio > 1f -> 1f
        else -> ratio
    }

    /**
     * 推导列方案。
     * @param width 页面可用宽（纯数值）；<=0 时按单列兜底，避免空白态。
     * @param glyphSize 字形 em 尺寸；<=0 时列数退化为 1，避免除零。
     * @param gapRatio 列间距占列宽比例，默认 0.2；夹到 0f..1f。
     */
    fun plan(width: Int, glyphSize: Float, gapRatio: Float = 0.2f): ColumnPlan {
        val safeWidth = if (width > 0) width else 0
        val ratio = clampRatio(gapRatio)
        // 每列至少占一个字形宽；列数 = 可用宽 / 字形宽，向下取整且至少 1。
        val rawColumns = if (glyphSize > 0f) (safeWidth / glyphSize).toInt() else 1
        val columns = if (rawColumns >= 1) rawColumns else 1
        // 列宽 = 可用宽 / 列数 向下取整；非负整数除法即向下取整。
        val columnWidth = if (columns > 0) safeWidth / columns else 0
        val columnGap = (ratio * columnWidth).roundToInt().coerceAtLeast(0)
        return ColumnPlan(
            columns = columns,
            columnGap = columnGap,
            glyphSize = glyphSize,
            columnWidth = columnWidth
        )
    }
}
