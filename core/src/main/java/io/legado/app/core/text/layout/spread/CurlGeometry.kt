package io.legado.app.core.text.layout.spread

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

/**
 * 卷曲折线：两个端点——固定铰链在页边起始位，活动端在当前页角落点。
 * 折线只给两点，弧面与填充由渲染层另算，本件不出路径。
 */
data class CurlSegment(val hinge: CornerPoint, val tip: CornerPoint)

/**
 * 卷曲几何：由页角落点推折痕折线与阴影带宽。
 *
 * 〔平摊口径〕页角仍在起始位时折线退化为同一点，[isFlat] 为 `true`，
 * 阴影带宽记 0——没有折痕就不投折痕影。
 *
 * 〔阴影衰减口径〕翻起角越大，折痕越贴向纸面，可见阴影带越窄；带宽按
 * `maxShadowWidth × cos(angle)` 衰减，角度 0 取满宽，角度归到 π/2 取 0。
 * 衰减曲线集中在本件，渲染层不得另写一套比例。
 */
data class CurlGeometry(
    val isFlat: Boolean,
    val segment: CurlSegment,
    /** 阴影带宽（单位同页面）；平摊记 0。 */
    val shadowWidth: Float,
    /** 翻起角（弧度，0..π/2）。 */
    val angle: Float,
) {

    companion object {

        /** 落点与起始位的距离小于此值视为未拖动（浮点容差）。 */
        const val EPSILON = 1e-6f

        /**
         * 由起始页角与当前页角算卷曲几何。
         *
         * @param rest 页角起始位（未拖动时的落点）。
         * @param corner 当前页角落点。
         * @param maxShadowWidth 阴影带宽上限；负值按 0 钳制。
         */
        fun from(rest: CornerPoint, corner: CornerPoint, maxShadowWidth: Float): CurlGeometry {
            val dx = corner.x - rest.x
            val dy = corner.y - rest.y
            val pull = hypot(dx, dy)
            val maxShadow = maxShadowWidth.coerceAtLeast(0f)

            if (pull <= EPSILON) {
                return CurlGeometry(
                    isFlat = true,
                    segment = CurlSegment(rest, rest),
                    shadowWidth = 0f,
                    angle = 0f,
                )
            }

            // 翻起角：拖拽向量相对页边（向下）的侧向偏角，钳到 0..π/2。
            // 三角库回 Double，落回本件 Float 口径，避免 Float/Double 混算。
            val angle = atan2(abs(dx.toDouble()), abs(dy.toDouble())).coerceIn(0.0, PI / 2).toFloat()
            val shadow = (maxShadow * cos(angle.toDouble())).toFloat()
            return CurlGeometry(
                isFlat = false,
                segment = CurlSegment(rest, corner),
                shadowWidth = shadow,
                angle = angle,
            )
        }
    }
}
