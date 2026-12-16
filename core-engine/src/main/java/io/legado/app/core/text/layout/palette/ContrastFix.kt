package io.legado.app.core.text.layout.palette

/**
 * 前景 / 底色对比度不足时，沿明度轴逐次加深或提亮前景，直到达标或步进用尽。
 *
 * 〔方向口径〕底色更亮则加深前景，底色更暗则提亮前景；只动明度，色相饱和度保留原值。
 * 〔步进口径〕每次推 [step] 明度档；步进上限用尽仍不达标标 [FixResult.exhausted]，
 * 返回推到端点的最接近色，不硬贴黑白之外的折中。
 * 〔阈值口径〕[minRatio] <1 或 >21 钳到 WCAG 可行域 [1,21] 并标 [FixResult.clamped]。
 */
object ContrastFix {

    /** WCAG 对比度可行域下限。 */
    const val MIN_RATIO_FLOOR: Double = 1.0

    /** WCAG 对比度可行域上限（黑白极值）。 */
    const val MIN_RATIO_CEIL: Double = 21.0

    /** 默认明度步进。 */
    const val DEFAULT_STEP: Double = 0.05

    /** 浮点达标余量，避免尾差误判。 */
    private const val EPS: Double = 1e-9

    /**
     * 修正前景对比度。
     *
     * @param fg 原始前景色。
     * @param bg 底色（不动）。
     * @param minRatio 达标比值；越界钳到 [MIN_RATIO_FLOOR, MIN_RATIO_CEIL]。
     * @param step 单次明度推进量；非正数回落到 [DEFAULT_STEP]。
     */
    fun fix(fg: Argb, bg: Argb, minRatio: Double, step: Double = DEFAULT_STEP): FixResult {
        val clamped = minRatio < MIN_RATIO_FLOOR || minRatio > MIN_RATIO_CEIL
        val target = minRatio.coerceIn(MIN_RATIO_FLOOR, MIN_RATIO_CEIL)
        val safeStep = if (step <= 0.0) DEFAULT_STEP else step.coerceAtMost(1.0)

        val ratioBefore = Argb.contrastRatio(fg, bg)
        if (ratioBefore >= target - EPS) {
            return FixResult(
                original = fg,
                fixed = fg,
                ratioBefore = ratioBefore,
                ratioAfter = ratioBefore,
                adjusted = false,
                exhausted = false,
                clamped = clamped,
            )
        }

        val darken = Argb.luminance(bg) > Argb.luminance(fg)
        val (hue, sat, _) = Argb.hslOf(fg)
        var lightness = Argb.lightnessOf(fg)
        var current = fg
        var currentRatio = ratioBefore
        var exhausted = true

        val iterations = (1.0 / safeStep).toInt().coerceAtLeast(1)
        for (iteration in 0 until iterations) {
            lightness = if (darken) {
                (lightness - safeStep).coerceAtLeast(0.0)
            } else {
                (lightness + safeStep).coerceAtMost(1.0)
            }
            current = Argb.hslArgb(hue, sat, lightness)
            currentRatio = Argb.contrastRatio(current, bg)
            if (currentRatio >= target - EPS) {
                exhausted = false
                break
            }
        }

        return FixResult(
            original = fg,
            fixed = current,
            ratioBefore = ratioBefore,
            ratioAfter = currentRatio,
            adjusted = true,
            exhausted = exhausted,
            clamped = clamped,
        )
    }
}

/**
 * 对比度修正结果（不可变纯数据）。
 *
 * @property original 修正前前景。
 * @property fixed 修正后前景；未调整时与 [original] 相同。
 * @property ratioBefore 修正前比值。
 * @property ratioAfter 修正后比值。
 * @property adjusted 是否相对原值动过明度。
 * @property exhausted 步进上限用尽仍未达标。
 * @property clamped 达标阈值是否越界被钳制。
 */
data class FixResult(
    val original: Argb,
    val fixed: Argb,
    val ratioBefore: Double,
    val ratioAfter: Double,
    val adjusted: Boolean,
    val exhausted: Boolean,
    val clamped: Boolean,
)
