package io.legado.app.core.verticaltext.column

/**
 * 竖排列布局的纯数值几何方案。
 * 只承载列数、列间距、字形尺寸、单列宽四个数值，不触碰任何渲染 API；
 * 字段合法性由 ColumnFallback 兜底，避免出现空白态。
 */
data class ColumnPlan(
    val columns: Int,
    val columnGap: Int,
    val glyphSize: Float,
    val columnWidth: Int
)
