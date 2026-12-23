package io.legado.app.core.skin.material

/**
 * 磨砂毛玻璃参数：模糊半径 / 不透明度 / 描边宽，全为整数档。
 *
 * 为什么用整数档：core 只出档位数值，dp / px 换算与模糊合成归渲染层；整数档便于跨皮肤预设
 * 对齐、便于低端机整档降配。所有字段经 [normalized] 钳进合法区间，不允许负数或越界档。
 *
 * @property blurRadius 模糊半径档（dp 语义）；0 = 不模糊，叠纯 scrim。
 * @property opacity 不透明度档 0..255；0 全透明，255 实色盖底。
 * @property strokeWidth 描边宽档（px 语义）；0 = 无描边。
 */
data class GlassParams(
    val blurRadius: Int,
    val opacity: Int,
    val strokeWidth: Int,
) {

    /** 合法区间收束：半径 0..24、不透明度 0..255、描边 0..4；越界按最近档钳回，不改入参。 */
    fun normalized(): GlassParams = copy(
        blurRadius = blurRadius.coerceIn(0, MAX_BLUR_RADIUS),
        opacity = opacity.coerceIn(0, 255),
        strokeWidth = strokeWidth.coerceIn(0, MAX_STROKE_WIDTH),
    )

    companion object {
        /** 模糊半径上限档；超过即视为渲染层扛不住，钳回上限保帧率。 */
        const val MAX_BLUR_RADIUS: Int = 24

        /** 描边宽上限档；细线为主，粗线仅强描边槽使用。 */
        const val MAX_STROKE_WIDTH: Int = 4

        /** 柔档：浅模糊、低不透明、单线描边。 */
        val TIER_SOFT: GlassParams = GlassParams(6, 160, 1)

        /** 中档：标准毛玻璃，浮起面板主用。 */
        val TIER_MEDIUM: GlassParams = GlassParams(12, 190, 1)

        /** 强档：深模糊、高不透明、双线描边；弹窗 / 顶栏浮层用。 */
        val TIER_STRONG: GlassParams = GlassParams(18, 220, 2)
    }
}
