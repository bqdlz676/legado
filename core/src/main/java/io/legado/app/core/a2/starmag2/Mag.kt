package io.legado.app.core.a2.starmag2

import kotlin.math.pow

/**
 * 星等到相对亮度换算（纯 JVM 内核，零平台依赖）。
 *
 * 为什么亮度换算收口在本件：Pogson 等差幂是纯数值口径，渲染层只拿亮度回执；
 * 本件不读星表、不绑着色类型，换基准星等只改这一件。
 */
object Mag {

    /** 肉眼极限星等：6 等作为相对亮度基准 1.0。 */
    const val LIMIT_MAGNITUDE: Double = 6.0

    /** Pogson 比值：星等差 1 等，亮度比为 2.512（约 2.512^5 ≈ 100）。 */
    const val POGSON_RATIO: Double = 2.512

    /** 可用星等下限：亮于 -1.5 超出常模亮星范围。 */
    private const val MIN_MAGNITUDE = -1.5

    /** 可用星等上限：暗于 7 等超出肉眼与常模观测范围。 */
    private const val MAX_MAGNITUDE = 7.0

    /**
     * 亮度回执（不可变纯数据）。
     *
     * @param magnitude 生效星等；越界时为被钳回的端点值
     * @param brightness 相对 6 等星的亮度倍数；invalid 时为 0
     * @param clamped 星等越界被钳到端点
     * @param invalid 星等非有限（NaN / 无穷），无可换算口径
     */
    data class Result(
        val magnitude: Double,
        val brightness: Double,
        val clamped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 星等 m 换算相对亮度：brightness = 2.512^(6 − m)。
     *
     * 口径：
     * 1. 星等非有限 → invalid，亮度归零；
     * 2. m < -1.5 或 m > 7 判越界，钳到端点并标 clamped；
     * 3. 有效星等按 2.512 的等差幂出亮度：6 等为 1.0，越亮（m 越小）倍数越大。
     */
    fun resolve(magnitude: Double): Result {
        if (!magnitude.isFinite()) {
            return Result(0.0, 0.0, clamped = false, invalid = true)
        }

        var eff = magnitude
        var clamped = false
        when {
            magnitude < MIN_MAGNITUDE -> {
                eff = MIN_MAGNITUDE
                clamped = true
            }
            magnitude > MAX_MAGNITUDE -> {
                eff = MAX_MAGNITUDE
                clamped = true
            }
        }

        val brightness = POGSON_RATIO.pow(LIMIT_MAGNITUDE - eff)
        return Result(eff, brightness, clamped = clamped, invalid = false)
    }
}
