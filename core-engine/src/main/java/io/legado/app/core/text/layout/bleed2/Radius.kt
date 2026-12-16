package io.legado.app.core.text.layout.bleed2

import kotlin.math.min

/**
 * 按字号、纸张吸收、墨汁粘度算洇散半径。
 *
 * 口径：
 *  - 半径 = charSizePx × 吸收系数 × 粘度系数；两系数越 [0,1] 钳回标 [clamped]；
 *  - 结果上限 = 字号的 0.12：洇超过一成二，小字会糊成一团，压回上限标 [capped]；
 *  - charSizePx ≤0 判 [invalid] 返 0；
 *  - 结果 <0.1px 标 [invisible]：小于半像素的洇看不见，等于没做。
 */
data class RadiusResult(
    val radiusPx: Double,
    val invalid: Boolean,
    val clamped: Boolean,
    val capped: Boolean,
    val invisible: Boolean,
) {
    companion object {
        /** 半径上限占字号比例：一成二，再大笔画间隙被洇没。 */
        const val RADIUS_CHAR_RATIO_MAX: Double = 0.12
        /** 小于该半径肉眼不可辨，按没洇处理。 */
        const val INVISIBLE_BELOW_PX: Double = 0.1

        /**
         * @param charSizePx 字号（坐标单位）。
         * @param paperAbsorb 纸张吸收系数 0..1。
         * @param inkViscosity 墨汁粘度系数 0..1。
         */
        fun radius(charSizePx: Double, paperAbsorb: Double, inkViscosity: Double): RadiusResult {
            if (!charSizePx.isFinite() || charSizePx <= 0.0) {
                return RadiusResult(0.0, invalid = true, clamped = false, capped = false, invisible = false)
            }

            val absorbBad = !paperAbsorb.isFinite() || paperAbsorb < 0.0 || paperAbsorb > 1.0
            val absorb = if (!paperAbsorb.isFinite()) 0.0 else paperAbsorb.coerceIn(0.0, 1.0)

            val viscosityBad = !inkViscosity.isFinite() || inkViscosity < 0.0 || inkViscosity > 1.0
            val viscosity = if (!inkViscosity.isFinite()) 0.0 else inkViscosity.coerceIn(0.0, 1.0)

            val raw = charSizePx * absorb * viscosity
            val cap = charSizePx * RADIUS_CHAR_RATIO_MAX
            val capped = raw > cap
            val radius = min(raw, cap)
            val invisible = radius < INVISIBLE_BELOW_PX

            return RadiusResult(
                radiusPx = radius,
                invalid = false,
                clamped = absorbBad || viscosityBad,
                capped = capped,
                invisible = invisible,
            )
        }
    }
}
