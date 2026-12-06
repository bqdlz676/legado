package io.legado.app.core.text.layout.baseline

import kotlin.math.max

/**
 * 行高裁决：取行内最高元素的有效高 + 行间距。
 *
 * 口径：元素有效高 = max(元素自然高, 自身字体盒升部)；自然高不足升部时按升部撑高并标 raised，
 * 防止小字被行高压得贴线。行高 = 最高有效高 + 行距；行距为负钳到 0 并标 clamped。
 * 为什么按最高元素撑高：行内夹公式、注音、大字时整行必须跟着最高的走，按最矮元素行会裁字。
 *
 * 边界：任一元素有效高超整页可排高标 oversize，行高仍照算，交上层折行 / 换字号阶，不在本件降级裁切。
 */
object LineHeight {

    /**
     * @param items 行内元素；空行记高 0，不抛异常。
     * @param lineGapPx 行间距（px），负值钳 0。
     * @param pageAvailablePx 整页可排高（px），用于 oversize 判定；≤0 时不判超高。
     */
    fun height(
        items: List<LineItem>,
        lineGapPx: Float,
        pageAvailablePx: Float,
    ): LineHeightResult {
        val gapClamped = lineGapPx < 0f
        val keptGap = if (gapClamped) 0f else lineGapPx

        if (items.isEmpty()) {
            return LineHeightResult(0f, 0f, keptGap, gapClamped, false, false)
        }

        var maxItem = 0f
        var raised = false
        var oversize = false
        for (item in items) {
            val box = item.box
            val ascent = if (box.invalid) 0f else box.ascent
            val effective = max(item.naturalHeightPx, ascent)
            if (!box.invalid && item.naturalHeightPx < ascent) raised = true
            if (effective > maxItem) maxItem = effective
            if (pageAvailablePx > 0f && effective > pageAvailablePx) oversize = true
        }
        return LineHeightResult(
            lineHeightPx = maxItem + keptGap,
            maxItemHeightPx = maxItem,
            lineGapPx = keptGap,
            clamped = gapClamped,
            raised = raised,
            oversize = oversize,
        )
    }
}

/**
 * @property naturalHeightPx 元素自然行高（px，来自字体盒自然行高或实测盒高）。
 * @property box 元素自身字体盒；无效盒不参与升部撑高。
 */
data class LineItem(val naturalHeightPx: Float, val box: FontBox)

/**
 * @property lineHeightPx 行高 = 最高有效元素高 + 钳制后行距。
 * @property maxItemHeightPx 行内最高元素有效高。
 * @property lineGapPx 钳制后行距。
 * @property clamped 原始行距为负，已钳到 0。
 * @property raised 有元素自然高不足自身升部，已按升部撑高。
 * @property oversize 有元素有效高超整页可排高。
 */
data class LineHeightResult(
    val lineHeightPx: Float,
    val maxItemHeightPx: Float,
    val lineGapPx: Float,
    val clamped: Boolean,
    val raised: Boolean,
    val oversize: Boolean,
)
