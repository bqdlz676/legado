package io.legado.app.core.quotecanvas.palette

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 一套引文配色：背景 bg / 正文 fg / 点缀 accent，均为 ARGB 纯 Int 数值。
 * 不调用任何系统颜色 API；对比度按 WCAG 相对亮度公式纯数值计算。
 */
data class Palette(
    val bg: Int,
    val fg: Int,
    val accent: Int
) {
    /**
     * fg 相对 bg 的对比度比值（WCAG 近似）：(L亮+0.05)/(L暗+0.05)，区间约 1..21。
     * 适用条件：达标判定、配色兜底调亮/调暗都复用此数值，不读系统主题。
     */
    fun contrastRatio(): Float {
        val lBg = relativeLuminance(bg)
        val lFg = relativeLuminance(fg)
        val lighter = max(lBg, lFg)
        val darker = min(lBg, lFg)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}

/** 提取 ARGB 某通道 0..255：高位掩码后位移，纯位运算。 */
internal fun channel(argb: Int, shift: Int): Int = (argb ushr shift) and 0xFF

/** WCAG 相对亮度：R/G/B 先做 gamma 线性化，再按 0.2126/0.7152/0.0722 加权。 */
internal fun relativeLuminance(argb: Int): Float {
    val r = linear(channel(argb, 16) / 255f)
    val g = linear(channel(argb, 8) / 255f)
    val b = linear(channel(argb, 0) / 255f)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/** 通道线性化：≤0.03928 分段线性，否则做 2.4 次幂 gamma 校正。 */
private fun linear(c: Float): Float =
    if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

/** HSL→ARGB Int：h/s/l 均取 0..1，结果高位置 FF；纯数值换算，确定性可复现。 */
internal fun hslToRgb(h: Float, s: Float, l: Float): Int {
    val c = (1f - abs(2f * l - 1f)) * s
    val hp = ((h % 1f) * 6f).let { if (it < 0f) it + 6f else it }
    val x = c * (1f - abs(hp % 2f - 1f))
    val (r, g, b) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    val ir = ((r + m) * 255f).roundToInt().coerceIn(0, 255)
    val ig = ((g + m) * 255f).roundToInt().coerceIn(0, 255)
    val ib = ((b + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
}

/** ARGB→HSL：返回 (h, s, l) 均 0..1；供对比度兜底沿明度轴回调 fg。 */
internal fun rgbToHsl(argb: Int): Triple<Float, Float, Float> {
    val r = channel(argb, 16) / 255f
    val g = channel(argb, 8) / 255f
    val b = channel(argb, 0) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-6f)
    val h = when {
        d == 0f -> 0f
        mx == r -> ((g - b) / d) % 6f
        mx == g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f / 360f
    val hn = (h % 1f + 1f) % 1f
    return Triple(hn, s, l)
}
