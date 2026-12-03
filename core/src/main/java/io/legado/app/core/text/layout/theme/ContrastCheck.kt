package io.legado.app.core.text.layout.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 对比度校验：相对亮度、比值、字号分档阈值与不达标建议色。
 *
 * 〔依据〕阈值取自 WCAG 2.1 AA：常规正文 4.5:1，大字号 3:1；大字号分界取 18sp。
 * 比值 = (亮者亮度 + 0.05) / (暗者亮度 + 0.05)，理论区间 [1, 21]。
 */
object ContrastCheck {

    /** 常规正文档下限：WCAG AA 正文 4.5:1。 */
    const val BODY_RATIO: Double = 4.5

    /** 大字号 / 图形档下限：WCAG AA 大字 3.0:1；字号越大笔画越粗，可读所需对比越低。 */
    const val LARGE_RATIO: Double = 3.0

    /** 大字号分界（sp）：达到即按大字档取较低阈值；WCAG 原文为 18pt 常规 / 14pt 粗体，此处统一取 18sp。 */
    const val LARGE_TEXT_MIN_SP: Double = 18.0

    /** 浮点比较余量：达标判定用，避免 4.5000000001 类尾差误判。 */
    const val EPS: Double = 1e-9

    /** 建议色扫描步数：向黑 / 白端点逐档推进，步内重算对比；步数集中一处防散落。 */
    private const val SUGGEST_STEPS: Int = 24

    /** 单通道 sRGB 线性化：≤0.03928 除 12.92，否则 gamma 2.4；亮度只认线性空间。 */
    private fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG 相对亮度：线性通道按 0.2126 / 0.7152 / 0.0722 加权，闭区间 [0,1]。 */
    fun luminance(color: ColorToken): Double {
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 对比度比值：亮者加 0.05 作分子；同色比值恒为 1，黑白极值 21。 */
    fun ratio(fg: ColorToken, bg: ColorToken): Double {
        val light = max(luminance(fg), luminance(bg))
        val dark = min(luminance(fg), luminance(bg))
        return (light + 0.05) / (dark + 0.05)
    }

    /** 按字号取阈值：大字号阈值低于常规正文。 */
    fun thresholdFor(textSizeSp: Double): Double =
        if (textSizeSp >= LARGE_TEXT_MIN_SP) LARGE_RATIO else BODY_RATIO

    /** 裁决结果：比值、命中阈值、是否达标、是否按大字档。 */
    data class Verdict(
        val ratio: Double,
        val threshold: Double,
        val passed: Boolean,
        val large: Boolean,
    )

    /** 按字号裁决：比值 ≥ 阈值（留 EPS 余量）即达标。 */
    fun verdict(ratio: Double, textSizeSp: Double): Verdict {
        val large = textSizeSp >= LARGE_TEXT_MIN_SP
        val threshold = if (large) LARGE_RATIO else BODY_RATIO
        return Verdict(
            ratio = ratio,
            threshold = threshold,
            passed = ratio >= threshold - EPS,
            large = large,
        )
    }

    /** 建议方向：底色亮则前景向黑加深，底色暗则前景向白减淡。 */
    enum class Direction { DARKEN, LIGHTEN }

    /** 建议色：调整后的等效色、复算比值、推进方向；端点仍不足也回端点值，不静默兜底。 */
    data class SuggestedColor(
        val color: ColorToken,
        val achievedRatio: Double,
        val direction: Direction,
        val reachedEndpoint: Boolean,
    )

    /**
     * 不达标调整建议：底色亮则前景向黑、底色暗则前景向白，逐档插值取第一档达标的色；
     * 走完端点仍不足，回端点色并标 [SuggestedColor.reachedEndpoint]，交上层换色相。
     */
    fun suggest(fg: ColorToken, bg: ColorToken, textSizeSp: Double): SuggestedColor {
        val threshold = thresholdFor(textSizeSp)
        val darkening = luminance(bg) > luminance(fg)
        val direction = if (darkening) Direction.DARKEN else Direction.LIGHTEN
        val endpoint = if (darkening) ColorToken.BLACK else ColorToken.WHITE
        var best = fg
        var bestRatio = ratio(fg, bg)
        if (bestRatio >= threshold - EPS) {
            return SuggestedColor(best, bestRatio, direction, reachedEndpoint = false)
        }
        for (step in 1..SUGGEST_STEPS) {
            val t = step.toDouble() / SUGGEST_STEPS
            val mixed = mix(fg, endpoint, t)
            val mixedRatio = ratio(mixed, bg)
            if (mixedRatio >= bestRatio) {
                best = mixed
                bestRatio = mixedRatio
            }
            if (mixedRatio >= threshold - EPS) {
                return SuggestedColor(best, bestRatio, direction, reachedEndpoint = false)
            }
        }
        return SuggestedColor(endpoint, bestRatio, direction, reachedEndpoint = true)
    }

    /** 通道线性插值：[from] 向 [to] 推进 t∈[0,1]，四舍五入取整。 */
    private fun mix(from: ColorToken, to: ColorToken, t: Double): ColorToken {
        fun channel(f: Int, u: Int): Int =
            Math.round(f + (u - f) * t).toInt().coerceIn(0, 255)
        return ColorToken.packArgb(
            255,
            channel(from.red, to.red),
            channel(from.green, to.green),
            channel(from.blue, to.blue),
        )
    }
}
