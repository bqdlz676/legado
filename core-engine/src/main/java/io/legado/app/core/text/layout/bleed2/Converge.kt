package io.legado.app.core.text.layout.bleed2

import kotlin.math.max

/**
 * 洇散收敛判定：半径大到把笔画间隙吃掉时压回安全半径，避免糊成一团。
 *
 * 口径：
 *  - 剩余间隙 = charSizePx − 2×radius；间隙 < minStrokePx 标 [smear]，
 *    安全半径 = (charSizePx − minStrokePx)/2，两侧各让一半，保证不糊；
 *  - minStrokePx ≤0 判 [invalid]，回落字号的 0.08 标 [assumed]；
 *  - charSizePx ≤0 判 [invalid] 返 0；
 *  - 不糊标 [clean]。
 */
data class ConvergeResult(
    val safeRadiusPx: Double,
    val invalid: Boolean,
    val assumed: Boolean,
    val smear: Boolean,
    val clean: Boolean,
) {
    companion object {
        /** 回落最小笔画宽占字号比例：0.08，minStrokePx 非法时兜底。 */
        const val FALLBACK_STROKE_RATIO: Double = 0.08

        /**
         * @param radius 当前洇散半径（坐标单位）。
         * @param charSizePx 字号（坐标单位）。
         * @param minStrokePx 笔画间需保留的最小间隙（坐标单位）。
         */
        fun converge(radius: Double, charSizePx: Double, minStrokePx: Double): ConvergeResult {
            if (!charSizePx.isFinite() || charSizePx <= 0.0) {
                return ConvergeResult(0.0, invalid = true, assumed = false, smear = false, clean = false)
            }

            val strokeBad = !minStrokePx.isFinite() || minStrokePx <= 0.0
            val stroke = if (strokeBad) charSizePx * FALLBACK_STROKE_RATIO else minStrokePx

            val r = if (!radius.isFinite() || radius < 0.0) 0.0 else radius
            val gap = charSizePx - 2.0 * r
            if (gap < stroke) {
                val safe = max(0.0, (charSizePx - stroke) / 2.0)
                return ConvergeResult(
                    safeRadiusPx = safe,
                    invalid = strokeBad,
                    assumed = strokeBad,
                    smear = true,
                    clean = false,
                )
            }
            return ConvergeResult(
                safeRadiusPx = r,
                invalid = strokeBad,
                assumed = strokeBad,
                smear = false,
                clean = true,
            )
        }
    }
}
