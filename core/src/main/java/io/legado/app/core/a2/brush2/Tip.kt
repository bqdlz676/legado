package io.legado.app.core.a2.brush2

import kotlin.math.coerceIn

/**
 * 单点笔锋回执。
 *
 * @param width 最终笔宽；hairline 时落到发丝下限，不把线抹成不可见
 * @param speed 归一后的运笔速度 0..1
 * @param pressure 归一后的按笔压力 0..1
 * @param clamped true＝速度或压力原始值越界，已钳到 0..1
 * @param hairline true＝原始笔宽低于发丝阈值，提笔将尽
 */
data class TipWidth(
    val width: Double,
    val speed: Double,
    val pressure: Double,
    val clamped: Boolean,
    val hairline: Boolean,
)

/**
 * 笔锋粗细：快则细、压则粗。
 *
 * 为什么速度只做衰减而压力做增益：提按是笔毛开合的主因，压力直接决定着墨宽度；
 * 速度快只是墨汁来不及洇开，属于二次收窄，所以压为主、速为辅，避免快笔把宽度压成零。
 */
object Tip {

    /** 发丝下限：再细也留出一线可见，供上层按线宽兜底描边。 */
    const val HAIRLINE_FLOOR = 0.05

    /** 发丝阈值：原始笔宽低于此值视为提笔将尽，转交发丝支路。 */
    const val HAIRLINE_LIMIT = 0.2

    private const val BASE_WIDTH = 0.12
    private const val PRESSURE_GAIN = 0.68
    private const val SPEED_RETRACT = 0.55

    /**
     * 按速度与压力求笔宽。速度、压力越界先钳 0..1 并标 clamped；
     * 笔宽低于 [HAIRLINE_LIMIT] 标 hairline 并落到 [HAIRLINE_FLOOR]。
     */
    fun width(speed: Double, pressure: Double): TipWidth {
        val normSpeed = speed.coerceIn(0.0, 1.0)
        val normPressure = pressure.coerceIn(0.0, 1.0)
        val clamped = speed !in 0.0..1.0 || pressure !in 0.0..1.0

        val raw = BASE_WIDTH + PRESSURE_GAIN * normPressure * (1.0 - SPEED_RETRACT * normSpeed)
        val inRange = raw.coerceIn(0.0, 1.0)
        val hairline = inRange < HAIRLINE_LIMIT
        val finalWidth = if (hairline) HAIRLINE_FLOOR else inRange

        return TipWidth(
            width = finalWidth,
            speed = normSpeed,
            pressure = normPressure,
            clamped = clamped,
            hairline = hairline,
        )
    }
}
