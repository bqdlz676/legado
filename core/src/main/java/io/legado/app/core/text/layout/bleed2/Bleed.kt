package io.legado.app.core.text.layout.bleed2

/**
 * 墨洇散参数：洇出半径、扩散铺展、色相偏移。
 *
 * 口径：
 *  - [radiusPx] <0 或非有限 → [invalid]：半径钳 0，标 [clamped]；
 *  - [spread] 越 [0,1] → [invalid]：钳回区间，标 [clamped]；
 *  - [hueShift] 非有限 → [invalid]：归 0，标 [clamped]。
 * 本件只收参数与留痕，不算半径、不画洇边。
 */
data class Bleed(
    val radiusPx: Double,
    val spread: Double,
    val hueShift: Double,
    val invalid: Boolean = false,
    val clamped: Boolean = false,
) {
    companion object {
        /** 扩散铺展合法区间：0 不铺，1 满铺。 */
        const val SPREAD_MIN: Double = 0.0
        const val SPREAD_MAX: Double = 1.0

        /**
         * 构造入口：三类非法输入各自钳回合法域并留 [invalid] / [clamped] 痕，不抛。
         */
        fun create(radiusPx: Double, spread: Double, hueShift: Double): Bleed {
            val radiusBad = !radiusPx.isFinite() || radiusPx < 0.0
            val r = if (radiusBad) 0.0 else radiusPx

            val spreadBad = !spread.isFinite() || spread < SPREAD_MIN || spread > SPREAD_MAX
            val s = if (!spread.isFinite()) SPREAD_MIN else spread.coerceIn(SPREAD_MIN, SPREAD_MAX)

            val hueBad = !hueShift.isFinite()
            val h = if (hueBad) 0.0 else hueShift

            return Bleed(
                radiusPx = r,
                spread = s,
                hueShift = h,
                invalid = radiusBad || spreadBad || hueBad,
                clamped = radiusBad || spreadBad || hueBad,
            )
        }
    }
}
