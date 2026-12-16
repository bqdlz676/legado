package io.legado.app.core.text.layout.shadow

/**
 * 一层投影（不可变纯数据）：偏移、模糊半径、不透明度、色偏 ARGB。
 * 本件只装参数与钳制留痕，不持有画笔 / 画布；多层拼装归 [StackShadow]。
 *
 * 〔钳制口径〕blurPx <0 钳到 0；alpha 越 [0,1]（含非有限值）钳回端点，任一被收即置
 * [clamped]。dx / dy 为有向偏移，负值表示方向反侧，不做钳制。
 *
 * @property dx 水平偏移（px，可含小数，密度缩放后落库）。
 * @property dy 竖直偏移（px，向下为正）。
 * @property blurPx 模糊半径（≥0，px）。
 * @property alpha 不透明度（[0,1] 实数，不用百分比）。
 * @property tintArgb 色偏打包 ARGB；纯黑底上避免脏黑由 [TintShadow] 插值。
 * @property clamped 模糊半径或不透明度被钳制过。
 */
data class ShadowLayer(
    val dx: Double,
    val dy: Double,
    val blurPx: Int,
    val alpha: Double,
    val tintArgb: Int,
    val clamped: Boolean,
) {

    /** 全零判空：无偏移、无模糊、不透明度为零即空层；色偏不参与判空（透明层颜色无意义）。 */
    val isEmpty: Boolean
        get() = dx == 0.0 && dy == 0.0 && blurPx == 0 && alpha == 0.0

    companion object {

        /** 由请求值拼单层：负模糊钳 0；越界 / 非有限不透明度回端点并留痕。 */
        fun of(
            dx: Double,
            dy: Double,
            blurPx: Int,
            alpha: Double,
            tintArgb: Int,
        ): ShadowLayer {
            val blurClamped = blurPx < 0
            val safeBlur = blurPx.coerceAtLeast(0)
            val alphaClamped = !alpha.isFinite() || alpha !in 0.0..1.0
            // 非有限值在 coerceIn 里会原样漏过：+Inf 落上端点 1.0，−Inf / NaN 落 0.0。
            val safeAlpha = when {
                !alpha.isFinite() -> if (alpha > 1.0) 1.0 else 0.0
                alpha < 0.0 -> 0.0
                alpha > 1.0 -> 1.0
                else -> alpha
            }
            return ShadowLayer(
                dx = dx,
                dy = dy,
                blurPx = safeBlur,
                alpha = safeAlpha,
                tintArgb = tintArgb,
                clamped = blurClamped || alphaClamped,
            )
        }
    }
}
