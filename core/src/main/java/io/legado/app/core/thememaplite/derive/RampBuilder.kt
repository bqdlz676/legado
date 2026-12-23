package io.legado.app.core.thememaplite.derive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 主色明度阶派生：沿 HSL 明度轴单向抬浅 / 压深，逐阶出表。
 *
 * 为什么走 HSL 明度轴：逐通道加减会漂色相，沿 S/L 轴走档色相稳定；
 * 本件自带 RGB↔HSL 换算，不引色彩库与平台 Color。
 *
 * 边界口径：阶数 ≤0、步长非正 / 非有限落空表；明度越界钳回 [0,1]；通道四舍五入钳 0..255；
 * alpha 原样保留，派生不动透明档。纯函数，同输入两次成表逐枚相等。
 */
object RampBuilder {

    /** 四字节掩码：全 1 位，清 Int 高位脏位；-1 是合法常量表达式。 */
    private const val ARGB_MASK: Int = -1

    /**
     * 派生明度阶序列。
     *
     * @param baseArgb 基色 0xAARRGGBB
     * @param levels 阶数（含基色阶）；≤0 落空表
     * @param step 相邻阶明度步长 ∈ (0,1]；非正 / 非有限落空表
     * @param direction LIGHTEN 向白 / DARKEN 向黑
     */
    fun ramp(baseArgb: Int, levels: Int, step: Double, direction: StepDirection): List<LightStep> {
        if (levels <= 0 || step <= 0.0 || !step.isFinite()) return emptyList()
        val base = baseArgb and ARGB_MASK
        val (h, s, l0) = toHsl(base)
        val out = ArrayList<LightStep>(levels)
        repeat(levels) { level ->
            val delta = level * step * if (direction == StepDirection.LIGHTEN) 1.0 else -1.0
            val l = (l0 + delta).coerceIn(0.0, 1.0)
            out += LightStep(level, direction, l, fromHsl(base, h, s, l))
        }
        return out
    }

    // ---- 私有换算：sRGB ↔ HSL，与平台颜色类零依赖 ----

    /** sRGB(0–255) → HSL；H ∈ [0,360)，S / L ∈ [0,1]。纯换算，不依赖平台颜色类。 */
    private fun toHsl(argb: Int): Triple<Double, Double, Double> {
        val rn = ((argb ushr 16) and 0xFF) / 255.0
        val gn = ((argb ushr 8) and 0xFF) / 255.0
        val bn = (argb and 0xFF) / 255.0
        val mx = max(rn, max(gn, bn))
        val mn = min(rn, min(gn, bn))
        val l = (mx + mn) / 2.0
        val d = mx - mn
        val h = when {
            d <= 1e-9 -> 0.0
            mx == rn -> 60.0 * (((gn - bn) / d) % 6.0)
            mx == gn -> 60.0 * ((bn - rn) / d + 2.0)
            else -> 60.0 * ((rn - gn) / d + 4.0)
        }
        val hNorm = (h + 360.0) % 360.0
        val denom = 1.0 - abs(2.0 * l - 1.0)
        val s = if (d <= 1e-9 || denom <= 1e-9) 0.0 else d / denom
        return Triple(hNorm, s.coerceIn(0.0, 1.0), l.coerceIn(0.0, 1.0))
    }

    /** HSL → sRGB(0–255)；alpha 取基色原值，通道钳 0..255。 */
    private fun fromHsl(original: Int, h: Double, s: Double, l: Double): Int {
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
        val a = (original ushr 24) and 0xFF
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
