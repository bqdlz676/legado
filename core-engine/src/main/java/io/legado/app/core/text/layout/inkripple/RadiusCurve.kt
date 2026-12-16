package io.legado.app.core.text.layout.inkripple

import kotlin.math.pow

/**
 * 半径推进曲线：半径随寿命进度按幂律外扩，默认平方根（progress^0.5）。
 *
 * 口径：
 *  - 真实水波前快后缓：sqrt 曲线起步猛、外缘趋缓；线性半径会越扩越快，观感发假；
 *  - nowMs 早于 bornMs 时半径返 0 并标 [RadiusResult.clamped]：出生前不冒头；
 *  - 指数越 (0,1] 钳到边界并标 `clamped`；非法波纹进度按 0，半径收口 0。
 */
object RadiusCurve {

    /** 默认外扩指数：0.5 即平方根律。 */
    const val DEFAULT_EXPONENT: Double = 0.5

    /**
     * @param ripple 波纹快照。
     * @param nowMs 当前时刻（毫秒）。
     * @param exponent 外扩指数 ∈ (0,1]；越界钳制。
     */
    fun radiusAt(
        ripple: Ripple,
        nowMs: Long,
        exponent: Double = DEFAULT_EXPONENT,
    ): RadiusResult {
        val expBad = !exponent.isFinite() || exponent <= 0.0 || exponent > 1.0
        val exp = if (expBad) exponent.coerceIn(0.0, 1.0) else exponent

        if (nowMs < ripple.bornMs) {
            // 出生前：环尚未起爆，半径收口 0，不把负进度送进幂律。
            return RadiusResult(0.0, clamped = true)
        }
        val progress = ripple.progressAt(nowMs)
        val radius = progress.pow(exp) * ripple.maxRadiusPx
        return RadiusResult(radius, clamped = expBad)
    }
}

/**
 * @param radiusPx 当前半径（坐标单位）。
 * @param clamped 指数越界被钳制，或出生前半径收口时为真。
 */
data class RadiusResult(
    val radiusPx: Double,
    val clamped: Boolean,
)
