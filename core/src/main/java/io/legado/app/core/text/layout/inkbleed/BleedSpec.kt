package io.legado.app.core.text.layout.inkbleed

/**
 * 墨洇规格：扩散半径、纤维各向异性系数、浓墨 / 淡墨权重。
 *
 * 口径：
 *  - [radiusPx] ≤0 或非有限 → [invalid]：不扩散，上游原样取场，不抛；
 *  - [anisotropy] 越 [1,4] 钳制并标 [clamped]：1 为各向同性，越大越沿 x（纤维）方向拉长；
 *  - [dryWeight] / [wetWeight] 越 [0,1] 钳制；
 *  - [radiusFor] 按墨量分级半径：ink 越界钳 0..1 标 clamped；浓墨（ink ≥ dryWeight）压 0 标 dry；
 *    淡墨半径 = radiusPx × (1 − ink)，因子 ≤1，天然不超 radiusPx。
 */
data class BleedSpec(
    val radiusPx: Double,
    val anisotropy: Double,
    val dryWeight: Double,
    val wetWeight: Double,
    val clamped: Boolean = false,
) {
    /** 半径非正即非法：负半径语义不成立，入口先拦，不拖进核形与卷积。 */
    val invalid: Boolean get() = !radiusPx.isFinite() || radiusPx <= 0.0

    companion object {
        /** 各向异性合法区间：1 各向同性，4 为沿纤维方向拉长的上界。 */
        const val ANISOTROPY_MIN: Double = 1.0
        const val ANISOTROPY_MAX: Double = 4.0

        /**
         * 构造入口：anisotropy / dryWeight / wetWeight 越界钳入合法域并留 [clamped] 痕；
         * radiusPx 不钳（≤0 直接走 [invalid] 分支，由上游原样取场）。
         */
        fun create(
            radiusPx: Double,
            anisotropy: Double = ANISOTROPY_MIN,
            dryWeight: Double = 0.5,
            wetWeight: Double = 0.5,
        ): BleedSpec {
            val aniBad = !anisotropy.isFinite() || anisotropy < ANISOTROPY_MIN || anisotropy > ANISOTROPY_MAX
            val ani = if (!anisotropy.isFinite()) ANISOTROPY_MIN
            else anisotropy.coerceIn(ANISOTROPY_MIN, ANISOTROPY_MAX)

            val dryBad = !dryWeight.isFinite() || dryWeight < 0.0 || dryWeight > 1.0
            val dry = if (!dryWeight.isFinite()) 0.0 else dryWeight.coerceIn(0.0, 1.0)

            val wetBad = !wetWeight.isFinite() || wetWeight < 0.0 || wetWeight > 1.0
            val wet = if (!wetWeight.isFinite()) 0.0 else wetWeight.coerceIn(0.0, 1.0)

            return BleedSpec(radiusPx, ani, dry, wet, clamped = aniBad || dryBad || wetBad)
        }
    }

    /**
     * 按墨量取分级半径。
     *
     * @param ink 覆盖率 0..1；越界钳入并标 [RadiusForResult.clamped]；非有限按 0 收口。
     * @return [RadiusForResult.radiusPx] 分级半径；浓墨收口 0 标 [RadiusForResult.dry]。
     */
    fun radiusFor(ink: Double): RadiusForResult {
        if (invalid) return RadiusForResult(0.0, dry = false, clamped = false)

        val inkBad = !ink.isFinite() || ink < 0.0 || ink > 1.0
        val i = if (!ink.isFinite()) 0.0 else ink.coerceIn(0.0, 1.0)

        if (i >= dryWeight) {
            // 浓墨积在笔心几乎不洇：半径收口 0，不向外铺核。
            return RadiusForResult(0.0, dry = true, clamped = inkBad)
        }
        val radius = radiusPx * (1.0 - i)
        return RadiusForResult(radius, dry = false, clamped = inkBad)
    }
}

/**
 * @param radiusPx 分级半径（坐标单位）；[BleedSpec.invalid] 时恒 0。
 * @param dry 浓墨分支：半径压 0 时为真。
 * @param clamped ink 越界被钳制时为真。
 */
data class RadiusForResult(
    val radiusPx: Double,
    val dry: Boolean,
    val clamped: Boolean,
)
