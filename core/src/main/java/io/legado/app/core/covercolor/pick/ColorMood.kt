package io.legado.app.core.covercolor.pick

import io.legado.app.core.quotecanvas.palette.rgbToHsl

/**
 * 色彩情绪三档：暖 / 冷 / 中性，供封面 tint 与 UI 氛围分组使用。
 * 适用条件：纯 JVM；低饱和与绿色区间归入中性，避免强行二分造成误判。
 */
enum class ColorMood { WARM, COOL, NEUTRAL }

/**
 * 情绪判定器：先看饱和度，低饱和直接中性；再按色相区间划分冷暖。
 * 规则：WARM 色相 [0,50) 或 [320,360)；COOL 色相 [170,290)；其余 NEUTRAL。
 * 命名说明：object 与 enum 不能同名（同包符号冲突、JVM 类名撞车），故解析器独立命名。
 */
object ColorMoodResolver {

    /** 按 ARGB 判定情绪；alpha 不参与色相计算。 */
    fun of(argb: Int): ColorMood {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val sat = maxOf(r, g, b) - minOf(r, g, b)
        if (sat < 24) return ColorMood.NEUTRAL
        // 复用 Palette 的 ARGB→HSL：rgbToHsl 返回 0..1 色相分量，乘 360 还原为 0..360 度。
        val h = rgbToHsl(argb).first * 360f
        return when {
            h < 50f || h >= 320f -> ColorMood.WARM
            h >= 170f && h < 290f -> ColorMood.COOL
            else -> ColorMood.NEUTRAL
        }
    }
}
