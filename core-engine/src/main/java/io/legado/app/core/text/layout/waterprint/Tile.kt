package io.legado.app.core.text.layout.waterprint

import kotlin.math.abs

/**
 * 暗纹纹样单元：尺寸 / 倾角 / 间距 / 透明度。
 *
 * 〔为什么纯数据〕本层只算平铺网格、相位与避让，不画像素；几何单位与排版主线同系
 * （相对页像素），不接触平台画布。
 * 〔合法性口径〕宽或高 ≤0 判 [invalid]，回落默认尺寸；间距低于可注入下限钳到下限并标
 * [tooDense]；alpha 越 [0,1] 钳制标 [alphaClamped]；角度归一到 (−90, 90]。
 */
data class Tile(
    val widthPx: Float,
    val heightPx: Float,
    val angleDeg: Float,
    val spacingPx: Float,
    val alpha: Float,
    val invalid: Boolean,
    val tooDense: Boolean,
    val alphaClamped: Boolean,
    val angleNormalized: Boolean,
) {

    /** 综合钳制标记：alpha 钳制或角度归一化任一发生即 true，供统计收口。 */
    val clamped: Boolean
        get() = alphaClamped || angleNormalized

    companion object {

        /** 宽高非法时回落的默认纹样宽（px）。 */
        const val DEFAULT_WIDTH: Float = 64f

        /** 宽高非法时回落的默认纹样高（px）。 */
        const val DEFAULT_HEIGHT: Float = 64f

        /** 默认纹样间距（px）。 */
        const val DEFAULT_SPACING: Float = 16f

        /** 可注入最小间距缺省值：低于此值相邻纹样叠成一片，高密度屏上形成摩尔纹。 */
        const val MIN_SPACING: Float = 8f

        /** 默认透明度：极淡可辨，不抢正文。 */
        const val DEFAULT_ALPHA: Float = 0.08f

        /** 默认倾角：正铺。 */
        const val DEFAULT_ANGLE: Float = 0f

        /** 角度归一化的判零容差：浮点残留不足千分之一度视为未改。 */
        private const val ANGLE_EPS: Float = 1e-6f

        /**
         * 构造并裁决纹样单元。
         *
         * @param widthPx 单元宽（px）；≤0 判 invalid 并回落 [DEFAULT_WIDTH]。
         * @param heightPx 单元高（px）；≤0 判 invalid 并回落 [DEFAULT_HEIGHT]。
         * @param angleDeg 倾角；归一到 (−90, 90]，超出即标 angleNormalized。
         * @param spacingPx 单元间距；低于 [minSpacingPx] 钳到下限并标 tooDense。
         * @param alpha 透明度；越 [0,1] 钳制并标 alphaClamped。
         * @param minSpacingPx 可注入最小间距；负值按 0 钳制。
         */
        fun of(
            widthPx: Float,
            heightPx: Float,
            angleDeg: Float,
            spacingPx: Float,
            alpha: Float,
            minSpacingPx: Float = MIN_SPACING,
        ): Tile {
            val invalid = widthPx <= 0f || heightPx <= 0f
            val effWidth = if (invalid) DEFAULT_WIDTH else widthPx
            val effHeight = if (invalid) DEFAULT_HEIGHT else heightPx

            val safeMinSpacing = minSpacingPx.coerceAtLeast(0f)
            val tooDense = spacingPx < safeMinSpacing
            val effSpacing = spacingPx.coerceAtLeast(safeMinSpacing)

            val alphaClamped = alpha < 0f || alpha > 1f || alpha.isNaN()
            val effAlpha = when {
                alpha.isNaN() -> 0f
                else -> alpha.coerceIn(0f, 1f)
            }

            val (effAngle, angleNormalized) = normalizeAngle(angleDeg)

            return Tile(
                widthPx = effWidth,
                heightPx = effHeight,
                angleDeg = effAngle,
                spacingPx = effSpacing,
                alpha = effAlpha,
                invalid = invalid,
                tooDense = tooDense,
                alphaClamped = alphaClamped,
                angleNormalized = angleNormalized,
            )
        }

        /** 角度归一：mod 180 后折到 (−90, 90]；90° 保留，180° 回 0°。 */
        private fun normalizeAngle(deg: Float): Pair<Float, Boolean> {
            val wrapped = ((deg % 180f) + 180f) % 180f
            val mapped = if (wrapped > 90f) wrapped - 180f else wrapped
            val normalized = abs(mapped - deg) > ANGLE_EPS
            return mapped to normalized
        }
    }
}
