package io.legado.app.core.text.layout.hairline

/**
 * 发丝线吸附轴向。
 *
 * 横线法向是 y（吸附到像素行边界），竖线法向是 x（吸附到像素列边界）；
 * 两轴落点不同——混着吸附会让竖线跨半个像素，左右两侧灰度不一，一条线看着比另一条粗。
 */
enum class HairAxis { HORIZONTAL, VERTICAL }

/**
 * 发丝线规格：线宽（dp）、屏幕密度、轴向。
 *
 * 口径：
 *  - [density] ≤0 / 非有限，或 [widthDp] <0 / 非有限 → [invalid]，回落到默认密度与默认线宽；
 *  - [widthDp] == 0 → [zeroWidth]：语义为「不画」，下游禁止把 0 宽抬成 1px；
 *  - 轴向只取 [HairAxis] 两值，横线吸 y、竖线吸 x。
 *
 * @property widthDp 规格线宽（dp）；invalid 时回落到 [FALLBACK_WIDTH_DP]。
 * @property density 屏幕密度（px/dp）；invalid 时回落到 [FALLBACK_DENSITY]。
 * @property axis 吸附轴向。
 * @property invalid 规格不可用（密度 / 宽度非法）时为真。
 * @property zeroWidth 线宽为 0、应不画时为真。
 */
data class HairSpec(
    val widthDp: Float,
    val density: Float,
    val axis: HairAxis,
    val invalid: Boolean = false,
    val zeroWidth: Boolean = false,
) {
    companion object {
        /** 非法密度回落基准：1x 屏。 */
        const val FALLBACK_DENSITY: Float = 1f

        /** 非法宽度回落基准：1dp。 */
        const val FALLBACK_WIDTH_DP: Float = 1f

        /**
         * 规格入口：密度 / 宽度非法判 [invalid] 回落默认；宽度 0 标 [zeroWidth]。
         * 负宽与非有限值不进零宽分支——0 是显式「不画」，负值是坏输入，两者留痕分开。
         */
        fun of(widthDp: Float, density: Float, axis: HairAxis): HairSpec {
            val badDensity = !density.isFinite() || density <= 0f
            val badWidth = !widthDp.isFinite() || widthDp < 0f
            val invalid = badDensity || badWidth
            val zeroWidth = !invalid && widthDp == 0f
            return HairSpec(
                widthDp = if (invalid) FALLBACK_WIDTH_DP else widthDp,
                density = if (invalid) FALLBACK_DENSITY else density,
                axis = axis,
                invalid = invalid,
                zeroWidth = zeroWidth,
            )
        }
    }
}
