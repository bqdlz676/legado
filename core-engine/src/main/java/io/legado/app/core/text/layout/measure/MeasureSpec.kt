package io.legado.app.core.text.layout.measure

/**
 * 度量规格：字号、行距、排版方向、屏幕短边。
 *
 * 〔口径〕
 * - [charSizePx] / [screenShortSidePx] 非正或非有限（NaN、无穷）判 [invalid]：几何量不可信，
 *   后续区间与排序不得拿脏字号 / 脏短边去推舒适区，先留痕交上层补测量。
 * - [lineGapPx] 负值或非有限钳 0 并标 [clamped]：负行距没有物理意义，不能带进行距比除法；
 *   钳 0 而不是抛，避免采样脏值打断整页度量。
 * - [lineRatio] = (字号 + 行距) / 字号，即行高相对字号的倍数；规格 invalid 时返 0，避免除零。
 *
 * 〔注入项〕本件只承载给定几何量，不做档位换算；横竖排只存方向标记，区间口径归 [CharRange]。
 */
data class MeasureSpec(
    val charSizePx: Double,
    val lineGapPx: Double,
    val vertical: Boolean,
    val screenShortSidePx: Double,
) {

    /** 字号或屏幕短边非正 / 非有限（NaN、无穷）：规格不可用，脏值不带进区间与比值。 */
    val invalid: Boolean
        get() = !charSizePx.isFinite() || charSizePx <= 0.0 ||
            !screenShortSidePx.isFinite() || screenShortSidePx <= 0.0

    /** 原始行距为负或非有限：已钳 0。 */
    val clamped: Boolean get() = !lineGapPx.isFinite() || lineGapPx < 0.0

    /** 钳制后行距：负值 / 非有限落 0，非负原样。 */
    val effectiveLineGapPx: Double get() = if (clamped) 0.0 else lineGapPx

    /** 行距比 = (字号 + 行距) / 字号；invalid 返 0，不参与舒适区判定。 */
    val lineRatio: Double
        get() = if (invalid || charSizePx == 0.0) 0.0 else (charSizePx + effectiveLineGapPx) / charSizePx

    companion object {

        /**
         * 构造规格：行距负值由件内钳制，调用方直接给原始采样值即可。
         *
         * @param charSizePx 字号像素值，≤0 记 invalid。
         * @param lineGapPx 行距像素值，<0 钳 0 记 clamped。
         * @param vertical true 为竖排，false 为横排。
         * @param screenShortSidePx 屏幕短边像素值，≤0 记 invalid。
         */
        fun of(
            charSizePx: Double,
            lineGapPx: Double,
            vertical: Boolean,
            screenShortSidePx: Double,
        ): MeasureSpec = MeasureSpec(charSizePx, lineGapPx, vertical, screenShortSidePx)
    }
}
