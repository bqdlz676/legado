package io.legado.app.core.text.layout.frost

/**
 * 磨砂毛玻璃规格（不可变纯数据）：模糊半径、边缘内收边距、颗粒与辉光强度。
 * 本件只算参数与钳制留痕，不做卷积、不持有绘制对象；实际采样表归 [BlurKernel]，
 * 可采样矩形归 [InsetWindow]，颗粒标量归 [Grain]。
 *
 * 〔钳制口径〕模糊半径 <0 钳到 0；内收请求值 <0 钳到 0 后再抬到底线；
 * 颗粒 / 辉光强度越 [0,1]（含非有限值）钳回端点。任一输入被收即置 [clamped]，
 * 留痕供统计层辨认「申请值被收」，钳后值不回写用户偏好。
 *
 * 〔内收底线〕内收边距自动不小于模糊半径的一半（向上取整）：卷积核探出采样区
 * 会取到层外补边，边距不够就透出一圈黑边，故底线随半径联动，小卡片不敢大模糊。
 *
 * @property blurRadiusPx 钳制后模糊半径（≥0，px）。
 * @property insetPx 边缘内收边距（≥ ceil(blurRadiusPx / 2)，px）。
 * @property grainStrength 颗粒强度（[0,1]）。
 * @property glowStrength 辉光强度（[0,1]）。
 * @property clamped 半径 / 内收 / 颗粒 / 辉光任一被钳制过。
 */
data class FrostSpec(
    val blurRadiusPx: Int,
    val insetPx: Int,
    val grainStrength: Double,
    val glowStrength: Double,
    val clamped: Boolean,
) {

    companion object {

        /**
         * 由请求值拼规格：先钳半径 / 内收 / 两类强度，再按半径一半（向上取整）
         * 抬内收底线。非有限强度按越界处理：+Inf 落上端点，−Inf / NaN 落 0，不让 NaN 进乘法。
         */
        fun of(
            blurRadiusPx: Int,
            insetPx: Int,
            grainStrength: Double,
            glowStrength: Double,
        ): FrostSpec {
            val safeRadius = blurRadiusPx.coerceAtLeast(0)
            val floorInset = (safeRadius + 1) / 2 // ceil(r / 2)，整数向上取整
            val safeInset = insetPx.coerceAtLeast(0).coerceAtLeast(floorInset)
            val grainClamped = !grainStrength.isFinite() || grainStrength !in 0.0..1.0
            val glowClamped = !glowStrength.isFinite() || glowStrength !in 0.0..1.0
            // 非有限值在 coerceIn 里会原样漏过：+Inf 落上端点 1.0，−Inf / NaN 落 0.0。
            val safeGrain = when {
                !grainStrength.isFinite() -> if (grainStrength > 1.0) 1.0 else 0.0
                grainStrength < 0.0 -> 0.0
                grainStrength > 1.0 -> 1.0
                else -> grainStrength
            }
            val safeGlow = when {
                !glowStrength.isFinite() -> if (glowStrength > 1.0) 1.0 else 0.0
                glowStrength < 0.0 -> 0.0
                glowStrength > 1.0 -> 1.0
                else -> glowStrength
            }
            val clamped = blurRadiusPx < 0 || insetPx < 0 || grainClamped || glowClamped

            return FrostSpec(
                blurRadiusPx = safeRadius,
                insetPx = safeInset,
                grainStrength = safeGrain,
                glowStrength = safeGlow,
                clamped = clamped,
            )
        }
    }
}
