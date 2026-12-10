package io.legado.app.ui.book.read.ink

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.legado.app.ui.components.ComponentPalette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 页面明暗（由主题真值折算，不由系统暗色推断）。
 *
 * 真值来源：`AppConfig.isNightTheme`（AppConfig.kt:196-202，字段 `themeMode` AppConfig.kt:66）：
 * `"1"` → LIGHT（日），`"2"` → DARK（夜），`"3"` → LIGHT（电纸书），其余回落 `sysConfiguration.isNightMode`。
 * 组件层读取该布尔后映射到本枚举；本纯函数不读 SharedPreferences、不碰 View。
 */
enum class PageTone { LIGHT, DARK }

// ─────────────────────────── 参考色（代表性暗底 / 浅字） ───────────────────────────
//
// 取证说明：夜读页底 / 夜态浅墨是 W4-A 复检沿用的代表性代入值，已登记到单源调色板
// [ComponentPalette]（BG_PAGE_DARK / TEXT_PRIMARY_DARK）；纸面 / 暖金两组与 12 色主 token 同值。
// 真机皮肤底色接入后，对比度须按真实 bg / text 复算。

/** 夜读参考页底（ARGB Int），转发自 [ComponentPalette.BG_PAGE_DARK]。 */
val BG_PAGE_DARK: Int = ComponentPalette.BG_PAGE_DARK.toInt()

/** 夜读参考正文墨（浅字，ARGB Int），转发自 [ComponentPalette.TEXT_PRIMARY_DARK]。 */
val TEXT_PRIMARY_DARK: Int = ComponentPalette.TEXT_PRIMARY_DARK.toInt()

/** 纸面参考页底（ARGB Int），转发自 [ComponentPalette.BG_PAGE]。 */
val BG_PAGE_LIGHT: Int = ComponentPalette.BG_PAGE.toInt()

/** 纸面参考正文墨（ARGB Int），转发自 [ComponentPalette.TEXT_PRIMARY]。 */
val TEXT_PRIMARY_LIGHT: Int = ComponentPalette.TEXT_PRIMARY.toInt()

/** 暖金参考（ARGB Int，烛光态偏暖目标色），转发自 [ComponentPalette.BRAND_GOLD]。 */
val BRAND_GOLD_REF: Int = ComponentPalette.BRAND_GOLD.toInt()

// ─────────────────────────── DARK 档混色常量 ───────────────────────────

/**
 * DARK 档向暗底混色比例 `m = 0.25`：带色 RGB = (1−m)·原色 + m·暗底。
 *
 * 依据（方案.md §3 真值表，暗底 #12100E / 浅字 #E8E2D6）：
 *  - 带对暗底（实色）≥ 1.4:1 可见：黄 9.44 / 蓝 5.71 / 绿 7.75；
 *  - 浅字对「带叠暗底复合色」≥ 4.5:1 不糊字：黄 5.96 / 蓝 7.83 / 绿 6.74；
 *  - m 再大（≥0.35）带色贴进暗底，可见度跌破 1.4；m 再小（≤0.20）浅色通道过亮，夜读刺眼。
 */
const val DARK_MIX_TO_BG: Double = 0.25

/**
 * DARK 档带透明度 `0x66` ≈ 0.40（原预置 `0x80` ≈ 0.502）。
 * 压低 alpha 以免半透明色盖住夜读浅字；原色相的 25% 压进暗底由 [DARK_MIX_TO_BG] 完成。
 */
const val DARK_BAND_ALPHA: Int = 0x66

// ─────────────────────────── 烛光档常量 ───────────────────────────

/**
 * 烛光态向暖金 `BRAND_GOLD_REF` 偏暖比例 `w = 0.18`：G 通道自由插值，
 * R 通道只上不下（红不减）、B 通道只下不上（蓝不增），保证整体偏暖黄。
 */
const val CANDLE_MIX_TO_GOLD: Double = 0.18

/** 烛光态带透明度 `0x66` ≈ 0.40（同 DARK 档，低于原预置 0.502）。 */
const val CANDLE_BAND_ALPHA: Int = 0x66

// ══════════════════════════ Int 位运算核心（纯 JVM 可测） ══════════════════════════

/** 取 ARGB 的 R 通道（0..255）。 */
internal fun channelR(argb: Int): Int = (argb ushr 16) and 0xFF

/** 取 ARGB 的 G 通道（0..255）。 */
internal fun channelG(argb: Int): Int = (argb ushr 8) and 0xFF

/** 取 ARGB 的 B 通道（0..255）。 */
internal fun channelB(argb: Int): Int = argb and 0xFF

/** 取 ARGB 的 alpha 通道（0..255）。 */
internal fun channelA(argb: Int): Int = (argb ushr 24) and 0xFF

/**
 * sRGB 单通道线性化（WCAG 2.1 §1.4.11 公式口径）：
 * 通道归一到 [0,1] 后，`c ≤ 0.03928` 分段取 `c / 12.92`，否则 `((c + 0.055) / 1.055)^2.4`。
 */
internal fun srgbLinearize(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
}

/**
 * WCAG 相对亮度（纯算术，忽略 alpha）：
 * `L = 0.2126·R + 0.7152·G + 0.0722·B`，R/G/B 先经 [srgbLinearize] 线性化。
 * 半透明带色的可读性判定须先 [compositeOverInt] 叠到目标底色上，再算亮度。
 */
fun relativeLuminanceInt(argb: Int): Double {
    val r = srgbLinearize(channelR(argb))
    val g = srgbLinearize(channelG(argb))
    val b = srgbLinearize(channelB(argb))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/**
 * WCAG 2.1 对比度：`(L1 + 0.05) / (L2 + 0.05)`，L1 ≥ L2；对称，下界 1.0（两色相同）。
 */
fun contrastRatioInt(a: Int, b: Int): Double {
    val la = relativeLuminanceInt(a)
    val lb = relativeLuminanceInt(b)
    val hi = max(la, lb)
    val lo = min(la, lb)
    return (hi + 0.05) / (lo + 0.05)
}

/**
 * 把半透明带色 [band] 按其 alpha 叠到不透明底色 [bg] 上（Source-over，RGB 合成）。
 * 输出为不透明 ARGB；bg 自身 alpha 忽略（参考色均为 0xFF）。
 */
fun compositeOverInt(band: Int, bg: Int): Int {
    val ba = channelA(band)
    if (ba == 0) return bg
    val t = ba / 255.0
    val r = blendChannel(channelR(band), channelR(bg), t)
    val g = blendChannel(channelG(band), channelG(bg), t)
    val b = blendChannel(channelB(band), channelB(bg), t)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun blendChannel(fg: Int, bg: Int, t: Double): Int =
    (t * fg + (1.0 - t) * bg).roundToInt().coerceIn(0, 255)

/**
 * DARK 档 Int 核心：向暗底混色 [DARK_MIX_TO_BG]，alpha 压到 [DARK_BAND_ALPHA]。
 * `fill == 0`（无填充）原样透传 0；LIGHT 档原样返回原色（保持现状，避免纸面回归）。
 */
fun bandColorOnInt(tone: PageTone, fill: Int): Int {
    if (fill == 0) return 0
    if (tone == PageTone.LIGHT) return fill

    val bgR = channelR(BG_PAGE_DARK)
    val bgG = channelG(BG_PAGE_DARK)
    val bgB = channelB(BG_PAGE_DARK)
    val m = DARK_MIX_TO_BG
    val r = ((1 - m) * channelR(fill) + m * bgR).roundToInt()
    val g = ((1 - m) * channelG(fill) + m * bgG).roundToInt()
    val b = ((1 - m) * channelB(fill) + m * bgB).roundToInt()
    return (DARK_BAND_ALPHA shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * 烛光态 Int 核心：向暖金 [BRAND_GOLD_REF] 偏暖 [CANDLE_MIX_TO_GOLD]，alpha 取 [CANDLE_BAND_ALPHA]。
 * R 通道 `max(原值, 插值)`（红不减），B 通道 `min(原值, 插值)`（蓝不增），G 通道自由插值。
 * `fill == 0` 透传 0。
 */
fun bandColorCandleInt(fill: Int): Int {
    if (fill == 0) return 0

    val r0 = channelR(fill)
    val g0 = channelG(fill)
    val b0 = channelB(fill)
    val w = CANDLE_MIX_TO_GOLD
    val goldR = channelR(BRAND_GOLD_REF)
    val goldG = channelG(BRAND_GOLD_REF)
    val goldB = channelB(BRAND_GOLD_REF)

    val rOut = max(r0, (r0 + w * (goldR - r0)).roundToInt())
    val gOut = (g0 + w * (goldG - g0)).roundToInt()
    val bOut = min(b0, (b0 + w * (goldB - b0)).roundToInt())
    return (CANDLE_BAND_ALPHA shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
}

// ══════════════════════════ Compose Color 薄包装 ══════════════════════════

/**
 * 把样式填充色 [fill]（ARGB Int）折算成该 [tone] 下可用的带色：
 *  - [PageTone.LIGHT]：原色直出（保持现状，避免回归）；
 *  - [PageTone.DARK]：向暗底混色并压低 alpha，使带对暗底有存在感、又不盖住字。
 */
fun bandColorOn(tone: PageTone, fill: Int): Color = Color(bandColorOnInt(tone, fill))

/** 烛光态：进一步降饱和 + 向暖金偏暖；返回带 [CANDLE_BAND_ALPHA] 的带色。 */
fun bandColorCandle(fill: Int): Color = Color(bandColorCandleInt(fill))

/** WCAG 相对亮度（包装 [relativeLuminanceInt]）。 */
fun relativeLuminance(color: Color): Double = relativeLuminanceInt(color.toArgb())

/** WCAG 2.1 对比度（包装 [contrastRatioInt]），对称、下界 1.0。 */
fun contrastRatio(a: Color, b: Color): Double = contrastRatioInt(a.toArgb(), b.toArgb())
