package io.legado.app.core.skin.color

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 由基色派生：抬高 / 压低明度、降饱和、加暖金偏移，越界一律钳回。
 *
 * 为什么走 HSL 轴调明度 / 饱和：沿饱和度、明度轴走档比逐通道加减更稳，色相不漂；
 * 本件自带 RGB↔HSL 换算，不引色彩库。所有偏移量先钳到合法区间，回 RGB 时通道再钳 0..255，
 * 绝不产生溢出通道。alpha 原样保留，派生不动透明档。
 */
object ColorDerive {

    /** 暖金基准（绢金一档）：暖金偏移向它混，来源对齐内置墨金套 accent 色。 */
    const val WARM_GOLD: Long = 0xFFD9B45CL

    /** 抬高明度：step ∈ [0,1]，正偏移；越界钳回 [0,1] 明度轴。 */
    fun raiseLightness(color: Long, step: Double): Long = shiftLightness(color, step)

    /** 压低明度：step ∈ [0,1]，负偏移；越界钳回 [0,1] 明度轴。 */
    fun lowerLightness(color: Long, step: Double): Long = shiftLightness(color, -step)

    /**
     * 明度偏移：delta 正抬浅、负压深，先钳到 [-1,1]，结果明度再钳 [0,1]。
     */
    fun shiftLightness(color: Long, delta: Double): Long {
        val (h, s, l) = toHsl(color)
        val nextL = (l + delta.coerceIn(-1.0, 1.0)).coerceIn(0.0, 1.0)
        return fromHsl(color, h, s, nextL)
    }

    /**
     * 降饱和：amount ∈ [0,1]，1 = 去色为灰；越界钳回 0..1。色相与明度不动。
     */
    fun desaturate(color: Long, amount: Double): Long {
        val (h, s, l) = toHsl(color)
        val nextS = (s * (1.0 - amount.coerceIn(0.0, 1.0))).coerceIn(0.0, 1.0)
        return fromHsl(color, h, nextS, l)
    }

    /**
     * 暖金偏移：向 [WARM_GOLD] 混 amount ∈ [0,1]；amount=1 得纯金，越界钳回 0..1。
     */
    fun warmGoldTint(color: Long, amount: Double): Long =
        ColorMix.mix(color, WARM_GOLD, amount)

    private fun toHsl(argb: Long): Triple<Double, Double, Double> {
        val c = ArgbColor.of(argb)
        val r = c.red / 255.0
        val g = c.green / 255.0
        val b = c.blue / 255.0
        val mx = max(max(r, g), b)
        val mn = min(min(r, g), b)
        val d = mx - mn
        val l = (mx + mn) / 2.0
        val s = if (d == 0.0) 0.0 else d / (1.0 - abs(2.0 * l - 1.0))
        val h = when {
            d == 0.0 -> 0.0
            mx == r -> 60.0 * (((g - b) / d) % 6.0)
            mx == g -> 60.0 * ((b - r) / d + 2.0)
            else -> 60.0 * ((r - g) / d + 4.0)
        }
        val hNorm = (h + 360.0) % 360.0
        return Triple(hNorm, s.coerceIn(0.0, 1.0), l.coerceIn(0.0, 1.0))
    }

    private fun fromHsl(original: Long, h: Double, s: Double, l: Double): Long {
        val c = (1.0 - abs(2.0 * l - 1.0)) * s
        val x = c * (1.0 - abs(((h / 60.0) % 2.0) - 1.0))
        val m = l - c / 2.0
        val (r1, g1, b1) = when {
            h < 60.0 -> Triple(c, x, 0.0)
            h < 120.0 -> Triple(x, c, 0.0)
            h < 180.0 -> Triple(0.0, c, x)
            h < 240.0 -> Triple(0.0, x, c)
            h < 300.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val r = ((r1 + m) * 255).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255).roundToInt().coerceIn(0, 255)
        return ArgbColor.pack(ArgbColor.of(original).alpha, r, g, b)
    }
}
