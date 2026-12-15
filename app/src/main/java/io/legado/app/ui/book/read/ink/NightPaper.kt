package io.legado.app.ui.book.read.ink

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 落文 · 夜纸派生（长计划 N-037 的纯逻辑核心）。
 *
 * 为什么不是「把日纸反色」：反色会把朱砂变成青绿、把宣纸的暖黄变成冷紫，
 * 用户看到的是「另一个 App」而不是「同一本书在夜里」。所以夜纸必须是同色相、只降明度的派生，
 * 且必须过对比度门槛（正文与纸底 ≥7:1，次要文字 ≥4.5:1，朱砂这类强调 ≥3:1）。
 *
 * 为什么能算而不是"自拟色"：全部输出都由日纸的两个入参（纸底、墨色）按固定算式推出，
 * 没有一处是手挑的 hex。视觉线给出最终纸底与墨色后，这里出的是同一个值，不会分叉。
 *
 * 算式口径：WCAG 2.x 相对亮度与对比度；HSL 只用来保色相与饱和度，明度由对比度反解。
 *
 * 精度口径：HSL 链路（argbToHsl / 抬明度二分 / hslToArgb）全程 Double，与 core/ColorDerive
 * 的换算口径一致；回 RGB 通道保留 floor 截断（`.toInt()`）。为什么不用 Float：日纸通道在 HSL
 * 重构后贴着整数边界（如墨 R≈239.0、强调 R≈212.0 / B≈74.0），32 位浮点误差会把 raw 通道
 * 推过取整线，floor 后相邻字节偏 1 LSB；Double 算术与规格基线（64 位复刻实算）逐字节对齐。
 * 为什么通道不四舍五入：纸底 G 20.55→20、B 8.65→8 基线本身就是 floor，half-up 会把纸底抬偏。
 */
data class NightPalette(
    /** 夜纸底色（同色相、低明度）。 */
    val paper: Long,
    /** 正文墨色（对夜纸 ≥7:1）。 */
    val ink: Long,
    /** 次要文字（对夜纸 ≥4.5:1）。 */
    val secondary: Long,
    /** 强调色（朱砂系，对夜纸 ≥3:1，色相保留）。 */
    val accent: Long,
    /** 夜纸颗粒强度：必须低于日纸（夜里颗粒更显脏）。 */
    val grainAlpha: Float,
)

object NightPaper {

    /** 夜纸目标明度：0.07（近黑但留一点纸的呼吸，派生结果落在近黑暖色量级）。 */
    const val NIGHT_PAPER_LIGHTNESS = 0.07

    /** 夜纸颗粒强度上限：日纸 0.05 的六成。 */
    const val NIGHT_GRAIN_ALPHA = 0.03f

    /**
     * 由日纸纸底与墨色派生夜纸四色。
     *
     * @param dayPaper 日纸纸底色（如 #F7F1E6）
     * @param dayInk 日纸正文墨色（如 #1A1410）
     * @param accentHint 强调色提示（如朱砂 #C23B2E）；0 表示不派生强调色，返回同色相默认红
     */
    fun derive(dayPaper: Long, dayInk: Long, accentHint: Long = 0L): NightPalette {
        val paperHsl = argbToHsl(dayPaper)
        // 夜纸：同色相同饱和，只把明度压到 NIGHT_PAPER_LIGHTNESS——保住「这是同一张纸」。
        val paper = hslToArgb(paperHsl.h, paperHsl.s, NIGHT_PAPER_LIGHTNESS)

        // 正文：从日纸墨色出发，先反相成浅色，再按需抬亮度直到对夜纸达到 7:1。
        val inkBase = argbToHsl(dayInk)
        val inkLight = 1.0 - inkBase.l
        val ink = liftToContrast(
            hue = inkBase.h,
            saturation = min(inkBase.s, 0.25),
            startLightness = inkLight.coerceIn(0.55, 0.98),
            against = paper,
            target = 7.0,
        )

        // 次要文字：同墨色相、明度略低，目标 4.5:1。
        val secondary = liftToContrast(
            hue = inkBase.h,
            saturation = min(inkBase.s, 0.20),
            startLightness = 0.55,
            against = paper,
            target = 4.5,
        )

        // 强调：保留朱砂色相，只抬亮度到对夜纸 ≥3:1。
        val hint = if (accentHint != 0L) accentHint else DEFAULT_ACCENT
        val accentHsl = argbToHsl(hint)
        val accent = liftToContrast(
            hue = accentHsl.h,
            saturation = max(accentHsl.s, 0.45),
            startLightness = accentHsl.l,
            against = paper,
            target = 3.0,
        )

        return NightPalette(
            paper = paper,
            ink = ink,
            secondary = secondary,
            accent = accent,
            grainAlpha = NIGHT_GRAIN_ALPHA,
        )
    }

    private const val DEFAULT_ACCENT = 0xFFC23B2EL

    /**
     * 固定色相与饱和度，二分抬明度直到对 [against] 达到 [target] 对比度。
     * 二分而不是线性加：对比度对明度是非线性的（相对亮度做了 gamma 2.2 近似），线性加必过冲。
     */
    private fun liftToContrast(
        hue: Double,
        saturation: Double,
        startLightness: Double,
        against: Long,
        target: Double,
    ): Long {
        var lo = startLightness.coerceIn(0.0, 0.99)
        var hi = 1.0
        // 连起手都不够就直接给白（白对任何深底都是最大对比，兜底不失败）。
        if (contrastRatio(hslToArgb(hue, saturation, lo), against) >= target) {
            return hslToArgb(hue, saturation, lo)
        }
        repeat(24) {
            val mid = (lo + hi) / 2.0
            if (contrastRatio(hslToArgb(hue, saturation, mid), against) >= target) {
                hi = mid
            } else {
                lo = mid
            }
        }
        return hslToArgb(hue, saturation, hi)
    }

    /** WCAG 相对亮度（0..1）。 */
    fun relativeLuminance(argb: Long): Double {
        fun channel(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = channel(((argb shr 16) and 0xFF).toInt())
        val g = channel(((argb shr 8) and 0xFF).toInt())
        val b = channel((argb and 0xFF).toInt())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG 对比度（1..21）。 */
    fun contrastRatio(foreground: Long, background: Long): Double {
        val a = relativeLuminance(foreground)
        val b = relativeLuminance(background)
        val hi = max(a, b)
        val lo = min(a, b)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** 色相差（0..0.5，环形取最近）。 */
    fun hueDistance(a: Long, b: Long): Double {
        val ha = argbToHsl(a).h
        val hb = argbToHsl(b).h
        val d = abs(ha - hb)
        return min(d, 1.0 - d)
    }

    data class Hsl(val h: Double, val s: Double, val l: Double)

    /** ARGB → HSL（h/s/l 均 0..1）。 */
    fun argbToHsl(argb: Long): Hsl {
        val r = ((argb shr 16) and 0xFF).toInt() / 255.0
        val g = ((argb shr 8) and 0xFF).toInt() / 255.0
        val b = (argb and 0xFF).toInt() / 255.0
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val l = (maxC + minC) / 2.0
        if (maxC == minC) return Hsl(0.0, 0.0, l)
        val d = maxC - minC
        val s = if (l > 0.5) d / (2.0 - maxC - minC) else d / (maxC + minC)
        val h = when (maxC) {
            r -> ((g - b) / d + if (g < b) 6.0 else 0.0) / 6.0
            g -> ((b - r) / d + 2.0) / 6.0
            else -> ((r - g) / d + 4.0) / 6.0
        }
        return Hsl(h.coerceIn(0.0, 1.0), s.coerceIn(0.0, 1.0), l.coerceIn(0.0, 1.0))
    }

    /** HSL → ARGB（h/s/l 均 0..1，越界夹取）。 */
    fun hslToArgb(hue: Double, saturation: Double, lightness: Double): Long {
        val h = hue.coerceIn(0.0, 1.0)
        val s = saturation.coerceIn(0.0, 1.0)
        val l = lightness.coerceIn(0.0, 1.0)
        if (s == 0.0) {
            val v = (l * 255.0).toInt().coerceIn(0, 255)
            return (0xFFL shl 24) or (v.toLong() shl 16) or (v.toLong() shl 8) or v.toLong()
        }
        val q = if (l < 0.5) l * (1.0 + s) else l + s - l * s
        val p = 2.0 * l - q
        fun hue2rgb(t0: Double): Double {
            var t = t0
            if (t < 0.0) t += 1.0
            if (t > 1.0) t -= 1.0
            return when {
                t < 1.0 / 6.0 -> p + (q - p) * 6.0 * t
                t < 1.0 / 2.0 -> q
                t < 2.0 / 3.0 -> p + (q - p) * (2.0 / 3.0 - t) * 6.0
                else -> p
            }
        }
        val r = (hue2rgb(h + 1.0 / 3.0) * 255.0).toInt().coerceIn(0, 255)
        val g = (hue2rgb(h) * 255.0).toInt().coerceIn(0, 255)
        val b = (hue2rgb(h - 1.0 / 3.0) * 255.0).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
