package io.legado.app.core.text.layout.shadow

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 一套层级投影：接触影 + 环境影双影叠放。
 * 接触影贴层、紧而短，模拟物体压在纸面上的近影；环境影远而散，模拟整体浮起的柔光。
 * 本件只算两层参数，不画；层级规格归 [Elevation]，单层参数归 [ShadowLayer]。
 *
 * 〔密度口径〕densityScale ≤0（含非有限值）钳到 1.0 并置 [densityClamped]：
 * 投影半径 / 偏移随屏幕密度联动，密度缺失时退回 1x，不让零密度把影缩没。
 *
 * 〔光向口径〕keyLightDeg 为主光方位角（度，数学约定 0° 指向 +x 右方，逆时针为正）；
 * 影向与光向相反，环境影方向向量 = (−cosθ, −sinθ)。接触影取重力正下方，不随光向偏。
 *
 * 〔透明度口径〕层级越高越淡越散，但本件只压不抬：单层透明度 = 上限 × 层级比，
 * 再按环境影折让；上限可注入，缺省 [DEFAULT_ALPHA_CAP]，两层透明度都不超过上限。
 *
 * @property requestedLevel 调用方原始请求层级（未钳制，留痕对账用）。
 * @property contact 接触影（近、紧、短）。
 * @property ambient 环境影（远、散、随光向偏）。
 * @property densityClamped 密度缩放被钳回 1.0。
 * @property alphaCapApplied 实际生效的透明度上限（已兜 [0,1]）。
 */
data class StackShadow(
    val requestedLevel: Int,
    val contact: ShadowLayer,
    val ambient: ShadowLayer,
    val densityClamped: Boolean,
    val alphaCapApplied: Double,
) {

    /** 双影顺序：先接触后环境，叠加时环境影在下、接触影在上。 */
    val layers: List<ShadowLayer>
        get() = listOf(contact, ambient)

    companion object {

        /** 透明度缺省上限：双层叠加不至于压成黑块的单影峰值。 */
        const val DEFAULT_ALPHA_CAP: Double = 0.45

        /** 缺省投影色：近黑墨色，脏黑纠偏由 [TintShadow] 再偏。 */
        val DEFAULT_TINT_ARGB: Int = (0xFF shl 24) // alpha 满，RGB 全零即不透明黑

        /** 接触影偏移相对层级偏移的折让：近影贴层不拖长。 */
        private const val CONTACT_OFFSET_SCALE: Double = 1.0

        /** 接触影模糊相对层级模糊的折让：近影边实。 */
        private const val CONTACT_BLUR_SCALE: Double = 0.5

        /** 环境影偏移相对层级偏移的放大：远影离层更远。 */
        private const val AMBIENT_OFFSET_SCALE: Double = 1.6

        /** 环境影模糊相对层级模糊的放大：远影边散。 */
        private const val AMBIENT_BLUR_SCALE: Double = 1.8

        /** 环境影透明度相对接触影的折让：远影更淡。 */
        private const val AMBIENT_ALPHA_SCALE: Double = 0.65

        /**
         * 由层级规格拼双影。densityScale ≤0 钳 1；环境影偏移按 keyLightDeg 分解；
         * 透明度随层级单调递增且不超过注入上限。level 0（flat）两层皆空。
         */
        fun stack(
            level: Int,
            elevation: Elevation,
            densityScale: Double,
            keyLightDeg: Double,
            alphaCap: Double = DEFAULT_ALPHA_CAP,
            tintArgb: Int = DEFAULT_TINT_ARGB,
        ): StackShadow {
            val densityClamped = !densityScale.isFinite() || densityScale <= 0.0
            val safeDensity = if (densityClamped) 1.0 else densityScale

            val safeCap = when {
                !alphaCap.isFinite() -> DEFAULT_ALPHA_CAP
                alphaCap < 0.0 -> 0.0
                alphaCap > 1.0 -> 1.0
                else -> alphaCap
            }
            val levelRatio = elevation.level.toDouble() / Elevation.MAX_LEVEL
            val levelAlpha = safeCap * levelRatio

            // 接触影：重力正下方，偏移与模糊按近影折让。
            val contactDx = 0.0
            val contactDy = elevation.offsetPx * CONTACT_OFFSET_SCALE * safeDensity
            val contactBlur = (elevation.blurPx * CONTACT_BLUR_SCALE).roundToInt()

            // 环境影：方向背离主光；光向角转弧度后取反向量。
            val radians = keyLightDeg * PI / 180.0
            val dirX = -cos(radians)
            val dirY = -sin(radians)
            val ambientOffset = elevation.offsetPx * AMBIENT_OFFSET_SCALE * safeDensity
            val ambientDx = dirX * ambientOffset
            val ambientDy = dirY * ambientOffset
            val ambientBlur = (elevation.blurPx * AMBIENT_BLUR_SCALE).roundToInt()

            val contact = ShadowLayer.of(
                dx = contactDx,
                dy = contactDy,
                blurPx = contactBlur,
                alpha = levelAlpha,
                tintArgb = tintArgb,
            )
            val ambient = ShadowLayer.of(
                dx = ambientDx,
                dy = ambientDy,
                blurPx = ambientBlur,
                alpha = levelAlpha * AMBIENT_ALPHA_SCALE,
                tintArgb = tintArgb,
            )

            return StackShadow(
                requestedLevel = level,
                contact = contact,
                ambient = ambient,
                densityClamped = densityClamped,
                alphaCapApplied = safeCap,
            )
        }
    }
}
