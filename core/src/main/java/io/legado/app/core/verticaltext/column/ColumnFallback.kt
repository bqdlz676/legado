package io.legado.app.core.verticaltext.column

import kotlin.math.ceil

/**
 * 非法列方案兜底：列数 <=0 或列宽 <=0 时，回退单列最小可读方案。
 * 保证任何输入下都有可用几何结果，绝不留空白态。
 */
object ColumnFallback {

    /** 兜底默认字形尺寸：仅当原 glyphSize 非法（<=0）时使用，保证最小可读。 */
    private const val MIN_GLYPH: Float = 12f

    fun ensure(plan: ColumnPlan): ColumnPlan {
        val invalid = plan.columns <= 0 || plan.columnWidth <= 0
        if (!invalid) return plan
        val glyph = if (plan.glyphSize > 0f) plan.glyphSize else MIN_GLYPH
        // 单列、列宽至少容纳一个字形（向上取整），间距归零。
        val width = ceil(glyph).toInt().coerceAtLeast(1)
        return ColumnPlan(columns = 1, columnGap = 0, glyphSize = glyph, columnWidth = width)
    }
}
