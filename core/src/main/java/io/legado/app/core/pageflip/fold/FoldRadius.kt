package io.legado.app.core.pageflip.fold

/**
 * 卷角半径收口回执。
 *
 * @property radius 收口后可用半径，恒 ≥ [FoldRadius.MIN_RADIUS]
 * @property clampedMin 原半径非正 / 非有限，已退化钳到最小半径
 * @property clampedPage 原半径超过页面短边一半，已按页宽钳回
 * @property illegalPage 页面尺寸非正，无法按页钳制，仅退化兜底
 */
data class RadiusResult(
    val radius: Double,
    val clampedMin: Boolean,
    val clampedPage: Boolean,
    val illegalPage: Boolean,
)

/**
 * 卷角半径策略：退化半径钳到最小，过大半径按页面短边收口。
 *
 * 〔为什么需要本件〕手势抖动或脏数据会给出 0、负、NaN、超大半径；多边形生成前统一
 * 收口，避免弧心跑出页面、顶点退化重合。
 *
 * 〔规则〕
 * - 半径非有限或 ≤0：退化钳到 [MIN_RADIUS]，标 [RadiusResult.clampedMin]。
 * - 页面宽 / 高非正：无法估算短边，只做退化兜底，标 [RadiusResult.illegalPage]。
 * - 半径 > 短边 / 2：钳到短边 / 2，标 [RadiusResult.clampedPage]
 *   （半径过半边，弧会吞掉相邻页边，卷角不再成形）。
 */
object FoldRadius {

    /** 最小半径：小于 1 像素级的卷角无几何意义，钳到该值防退化。 */
    const val MIN_RADIUS: Double = 1.0

    fun resolve(radius: Double, pageW: Double, pageH: Double): RadiusResult {
        if (!radius.isFinite() || radius <= 0.0) {
            return RadiusResult(MIN_RADIUS, clampedMin = true, clampedPage = false, illegalPage = false)
        }
        if (!pageW.isFinite() || !pageH.isFinite() || pageW <= 0.0 || pageH <= 0.0) {
            // 页面尺寸非法：不猜短边，半径先保最小可用，上层再判页面是否成立。
            return RadiusResult(
                radius = radius.coerceAtLeast(MIN_RADIUS),
                clampedMin = false,
                clampedPage = false,
                illegalPage = true,
            )
        }
        val maxByPage = minOf(pageW, pageH) / 2.0
        if (radius > maxByPage) {
            return RadiusResult(maxByPage, clampedMin = false, clampedPage = true, illegalPage = false)
        }
        return RadiusResult(radius, clampedMin = false, clampedPage = false, illegalPage = false)
    }
}
