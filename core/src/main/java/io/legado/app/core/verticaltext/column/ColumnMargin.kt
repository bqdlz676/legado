package io.legado.app.core.verticaltext.column

import kotlin.math.roundToInt

/**
 * 给列方案加左右页边距。列数保持不变，只收窄单列宽。
 * 适用条件：排版前先按页面宽度 inset，再交给流布局，避免文字贴边。
 */
object ColumnMargin {

    /** ratio 夹紧到 0f..1f：负边距无意义，超过 1 会把列宽压成负数。 */
    private fun clampRatio(ratio: Float): Float = when {
        ratio < 0f -> 0f
        ratio > 1f -> 1f
        else -> ratio
    }

    /**
     * @param marginRatio 单边边距占列宽比例，默认 0.08；左右各取一份。
     */
    fun inset(plan: ColumnPlan, marginRatio: Float = 0.08f): ColumnPlan {
        val ratio = clampRatio(marginRatio)
        val inset = (plan.columnWidth * ratio).roundToInt()
        // 两边各扣一份；扣完不为负，剩余为 0 的情形交给 ColumnFallback 兜底。
        val newWidth = (plan.columnWidth - inset * 2).coerceAtLeast(0)
        return plan.copy(columnWidth = newWidth)
    }
}
