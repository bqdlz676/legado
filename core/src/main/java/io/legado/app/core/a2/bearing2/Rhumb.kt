package io.legado.app.core.a2.bearing2

/**
 * 真北方位换算结果。
 *
 * 角度口径：正北 0°、顺时针为正、范围 [0,360)；磁差东偏为正、西偏为负。
 *
 * @param trueBearing 合成后的真北方位角 [0,360)
 * @param clamped 磁差越界被钳到 ±30° 以内
 * @param invalid 磁差越界（超出 ±30°），输入不可信
 * @param wrapped 合成角度越界，已包回 [0,360)
 * @param appliedVariation 实际参与合成的磁差（越界时为钳制后的值）
 */
data class RhumbResult(
    val trueBearing: Double,
    val clamped: Boolean,
    val invalid: Boolean,
    val wrapped: Boolean,
    val appliedVariation: Double,
)

/**
 * 两方位最短弧结果。
 *
 * @param arc 最短弧长，符号顺逆时针为正，范围 [-180,180)
 * @param wrapped 原始差值超出 [-180,180)，已按最短弧归一
 */
data class ArcResult(
    val arc: Double,
    val wrapped: Boolean,
)

/**
 * 罗经方位角换算器：磁方位与磁差合成真北方位，并求两方位最短弧。
 *
 * 为什么磁差硬顶 ±30°：正常地磁偏角远小于此值，越界多半是录入单位错（弧度当度）
 * 或符号反了；不直接丢弃而钳制兜底，是为了上层仍能拿到一个可绘的方位，越界事实
 * 由 invalid / clamped 两个标记外露交对账层处置。
 */
object RhumbConverter {

    /** 磁差合法硬顶（度）；外露常量避免各层各写魔数。 */
    const val VARIATION_LIMIT: Double = 30.0

    /** 半周角；最短弧归一的边界。 */
    private const val HALF_TURN: Double = 180.0

    /** 把角度包回 [0,360)。 */
    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /**
     * 磁方位 [magneticBearing] 加磁差 [variation] 求真北方位。
     *
     * 口径：磁差越界先钳到 [-30,30] 并标 clamped + invalid；合成角越界包回
     * [0,360) 并标 wrapped。
     */
    fun trueBearing(magneticBearing: Double, variation: Double): RhumbResult {
        val invalid = variation < -VARIATION_LIMIT || variation > VARIATION_LIMIT
        val clamped = invalid
        val applied = if (invalid) variation.coerceIn(-VARIATION_LIMIT, VARIATION_LIMIT) else variation

        val raw = magneticBearing + applied
        val wrapped = raw < 0.0 || raw >= 360.0
        return RhumbResult(
            trueBearing = wrap360(raw),
            clamped = clamped,
            invalid = invalid,
            wrapped = wrapped,
            appliedVariation = applied,
        )
    }

    /**
     * 求 [from] 到 [to] 的最短弧；差值按 ±180° 归一，越界标 wrapped。
     *
     * 为什么走最短弧：罗盘转向只关心最近的那圈，绕远半周在绘制与读数上都是错的；
     * 归一到 [-180,180) 后正负号即顺逆方向。
     */
    fun shortestArc(from: Double, to: Double): ArcResult {
        val raw = wrap360(to) - wrap360(from)
        val wrapped = raw < -HALF_TURN || raw >= HALF_TURN
        var arc = raw
        while (arc < -HALF_TURN) arc += 360.0
        while (arc >= HALF_TURN) arc -= 360.0
        return ArcResult(arc = arc, wrapped = wrapped)
    }
}
