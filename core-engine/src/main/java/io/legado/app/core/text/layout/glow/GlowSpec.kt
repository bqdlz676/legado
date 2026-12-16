package io.legado.app.core.text.layout.glow

/**
 * 暖金辉光塔规格（不可变纯数据）：亮度提取阈值、基底半径、级数、屏幕密度缩放。
 * 本件只做参数钳制与留痕，不做卷积、不持有绘制对象；塔层几何归 [GlowTower]，
 * 亮度过门归 [LumaGate]，多级叠加归 [GlowBlend]，计数回放归 [GlowStats]。
 *
 * 〔钳制口径〕levels <1 钳 1、>6 钳 6；thresholdLum 越 [0,1]（含非有限）钳回端点；
 * densityScale ≤0 或非有限钳 1；baseRadiusPx <0 钳 0（半径不能为负，属兜底口径）。
 * 任一输入被收即置 [clamped]，留痕供统计层辨认「申请值被收」，钳后值不回写用户偏好。
 *
 * @property thresholdLum 亮度提取阈值（[0,1]）：低于过门下沿的样本不进辉光。
 * @property baseRadiusPx 最内层辉光基底半径（≥0，px）。
 * @property levels 辉光级数（[1,6]）：层数越多远近光晕越分层，但越外越吃帧。
 * @property densityScale 屏幕密度缩放（>0）：半径随密度等比放大，1 为不缩放。
 * @property clamped 级数 / 阈值 / 半径 / 密度任一被钳制过。
 */
data class GlowSpec(
    val thresholdLum: Double,
    val baseRadiusPx: Int,
    val levels: Int,
    val densityScale: Double,
    val clamped: Boolean,
) {

    companion object {

        /** 级数下限：至少一层紧光晕，空塔无意义。 */
        const val MIN_LEVELS: Int = 1

        /** 级数上限：外层级数再多分辨率也压到一格，徒增叠加成本。 */
        const val MAX_LEVELS: Int = 6

        /**
         * 由请求值拼规格：先钳级数、阈值、半径、密度，再汇总 [clamped]。
         * 非有限值在 coerceIn 里会原样漏过：+Inf 落上端点，−Inf / NaN 落 0，不让 NaN 进乘法。
         */
        fun of(
            thresholdLum: Double,
            baseRadiusPx: Int,
            levels: Int,
            densityScale: Double,
        ): GlowSpec {
            val levelClamped = levels !in MIN_LEVELS..MAX_LEVELS
            val safeLevels = levels.coerceIn(MIN_LEVELS, MAX_LEVELS)

            val lumClamped = !thresholdLum.isFinite() || thresholdLum !in 0.0..1.0
            val safeLum = when {
                !thresholdLum.isFinite() -> if (thresholdLum > 1.0) 1.0 else 0.0
                thresholdLum < 0.0 -> 0.0
                thresholdLum > 1.0 -> 1.0
                else -> thresholdLum
            }

            val radiusClamped = baseRadiusPx < 0
            val safeRadius = baseRadiusPx.coerceAtLeast(0)

            val densityClamped = !densityScale.isFinite() || densityScale <= 0.0
            val safeDensity = if (densityClamped) 1.0 else densityScale

            return GlowSpec(
                thresholdLum = safeLum,
                baseRadiusPx = safeRadius,
                levels = safeLevels,
                densityScale = safeDensity,
                clamped = levelClamped || lumClamped || radiusClamped || densityClamped,
            )
        }
    }
}
