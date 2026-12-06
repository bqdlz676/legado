package io.legado.app.core.a11y.guard

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 字号 / 行距 / 配色可读性守卫：按 WCAG 相对亮度算前后景对比度，不达标时给替代前景色建议。
 *
 * 为什么需要它：无障碍设置必须在渲染前拦住「字太小、行距太挤、前后景糊成一团」的组合；本件
 * 只做纯计算——输入字号、行距倍数与 0xAARRGGBB 长整型色值，出对比度比值、达标判定与建议色，
 * 不依赖 android 颜色类、不绘制、不读主题皮肤、不碰 IO / 时钟 / 随机。
 *
 * 〔对比度口径〕sRGB 线性化后按 0.2126 / 0.7152 / 0.0722 加权得相对亮度，比值 =
 * (亮者 + 0.05) / (暗者 + 0.05)，区间 [1, 21]。阈值按字号分流：≥ [LARGE_TEXT_MIN_SP] 走
 * 大字档 [LARGE_RATIO]，否则走正文档 [BODY_RATIO]；达标判定留 [EPS] 浮点余量。
 *
 * 〔边界口径〕字号 / 行距非正或非有限、阈值越界落 [GuardResult.Invalid]，不夹取兜底；
 * 前景含 alpha 先叠合到底色得等效不透明色。建议色沿黑 / 白端点步进，首个达标档即返回；
 * 抵端点仍不足回端点色并标 [Suggestion.reachedEndpoint]，交上层换色相。
 */
object ReadabilityGuard {

    /** 正文档对比度下限：WCAG AA 正文 4.5:1。 */
    const val BODY_RATIO: Double = 4.5

    /** 大字 / 图形档对比度下限：WCAG AA 大字 3.0:1。 */
    const val LARGE_RATIO: Double = 3.0

    /** 大字号分界（sp）：达到即按大字档取较低阈值。 */
    const val LARGE_TEXT_MIN_SP: Double = 18.0

    /** 合法行距倍数下限：低于此行距过挤，标行距不达标。 */
    const val MIN_LINE_SPACING: Double = 1.0

    /** 合法行距倍数上限：高于此值行块松散，标行距不达标。 */
    const val MAX_LINE_SPACING: Double = 2.0

    /** 字号可读下限（sp）：低于此值标字号不达标。 */
    const val MIN_TEXT_SP: Double = 8.0

    /** 浮点比较余量：达标判定共用，避免 4.5000000001 类尾差误判。 */
    const val EPS: Double = 1e-9

    /** 建议色扫描步数：向端点逐档推进，步内重算对比。 */
    private const val SUGGEST_STEPS: Int = 24

    /** 建议方向：底色亮则前景压暗，底色暗则前景提亮。 */
    enum class SuggestDirection { DARKEN, LIGHTEN }

    /**
     * 对比度建议（不可变）。
     * @param foreground 建议替代前景色，0xFFRRGGBB 不透明长整型。
     * @param achievedRatio 按建议色复算的对比度。
     * @param direction 调整方向。
     * @param reachedEndpoint 是否抵端点仍未达标；true 表示明度轴无解，须换色相。
     */
    data class Suggestion(
        val foreground: Long,
        val achievedRatio: Double,
        val direction: SuggestDirection,
        val reachedEndpoint: Boolean,
    )

    /**
     * 守卫裁决（不可变）。
     * @param passed 对比度达标且字号 / 行距均在可读区间。
     * @param ratio 实算对比度。
     * @param threshold 命中阈值。
     * @param large 是否按大字档判级。
     * @param lineSpacingOk 行距倍数是否在合法区间。
     * @param fontSizeOk 字号是否达到可读下限。
     * @param suggestion 不达标时的替代前景色建议；达标为 null。
     */
    data class Verdict(
        val passed: Boolean,
        val ratio: Double,
        val threshold: Double,
        val large: Boolean,
        val lineSpacingOk: Boolean,
        val fontSizeOk: Boolean,
        val suggestion: Suggestion?,
    )

    /** 守卫封闭结果：就绪 / 非法输入两态互斥，禁 `null`。 */
    sealed class GuardResult {

        /** 就绪：裁决与建议留痕。 */
        data class Ready(val verdict: Verdict) : GuardResult()

        /** 非法输入：字号 / 行距 / 阈值越界或非有限；不就近夹取，交上层纠正入参。 */
        data class Invalid(val reason: String) : GuardResult()
    }

    private data class Argb(val alpha: Int, val r: Int, val g: Int, val b: Int)

    /**
     * 守卫入口：算对比、判达标、给建议色。
     * @param textSizeSp 字号（sp）；≤ 0 或非有限落 [GuardResult.Invalid]。
     * @param lineSpacing 行距倍数；≤ 0 或非有限落 [GuardResult.Invalid]。
     * @param foreground 前景色 0xAARRGGBB 长整型。
     * @param background 底色 0xAARRGGBB 长整型。
     * @param threshold 阈值覆盖；`null` 按字号分流取默认，传入须在 [1.0, 21.0]。
     */
    fun evaluate(
        textSizeSp: Double,
        lineSpacing: Double,
        foreground: Long,
        background: Long,
        threshold: Double? = null,
    ): GuardResult {
        if (!textSizeSp.isFinite() || textSizeSp <= 0.0) {
            return GuardResult.Invalid(reason = "字号非法：$textSizeSp（须为正有限值）")
        }
        if (!lineSpacing.isFinite() || lineSpacing <= 0.0) {
            return GuardResult.Invalid(reason = "行距倍数非法：$lineSpacing（须为正有限值）")
        }
        if (threshold != null && (!threshold.isFinite() || threshold < 1.0 || threshold > 21.0)) {
            return GuardResult.Invalid(reason = "对比度阈值越界：$threshold（须在 [1.0, 21.0]）")
        }

        val large = textSizeSp >= LARGE_TEXT_MIN_SP
        val baseThreshold = if (large) LARGE_RATIO else BODY_RATIO
        val effectiveThreshold = threshold ?: baseThreshold

        val fg = channels(foreground)
        val bg = channels(background)
        val effectiveFg = blendOver(fg, bg)
        val ratio = contrastRatio(effectiveFg, bg)
        val lineSpacingOk = lineSpacing in MIN_LINE_SPACING..MAX_LINE_SPACING
        val fontSizeOk = textSizeSp >= MIN_TEXT_SP
        val passed = passes(ratio, effectiveThreshold) && lineSpacingOk && fontSizeOk

        val suggestion = if (passed) null else suggest(effectiveFg, bg, effectiveThreshold)
        return GuardResult.Ready(
            Verdict(
                passed = passed,
                ratio = ratio,
                threshold = effectiveThreshold,
                large = large,
                lineSpacingOk = lineSpacingOk,
                fontSizeOk = fontSizeOk,
                suggestion = suggestion,
            ),
        )
    }

    /** 达标判定：比值 ≥ 阈值（留 EPS 余量）；恰好等于阈值判达标。 */
    fun passes(ratio: Double, threshold: Double): Boolean = ratio >= threshold - EPS

    /** 单通道 sRGB 线性化：≤ 0.03928 除 12.92，否则 gamma 2.4 幂次。 */
    private fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG 相对亮度：线性通道按 0.2126 / 0.7152 / 0.0722 加权。 */
    private fun luminance(c: Argb): Double {
        val r = linearize(c.r)
        val g = linearize(c.g)
        val b = linearize(c.b)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 对比度比值：亮者加 0.05 作分子，暗者加 0.05 作分母。 */
    private fun contrastRatio(fg: Argb, bg: Argb): Double {
        val light = max(luminance(fg), luminance(bg))
        val dark = min(luminance(fg), luminance(bg))
        return (light + 0.05) / (dark + 0.05)
    }

    /** alpha 叠合：前景 atop 背景，等效通道 = fg·α/255 + bg·(1−α/255)，四舍五入取整。 */
    private fun blendOver(fg: Argb, bg: Argb): Argb {
        val a = fg.alpha / 255.0
        fun channel(f: Int, b: Int): Int =
            Math.round(f * a + b * (1.0 - a)).toInt().coerceIn(0, 255)
        return Argb(255, channel(fg.r, bg.r), channel(fg.g, bg.g), channel(fg.b, bg.b))
    }

    /** 建议色：底色亮则向黑压暗，底色暗则向白提亮；步进取首个达标档，抵端点回端点留痕。 */
    private fun suggest(fg: Argb, bg: Argb, threshold: Double): Suggestion {
        val darken = luminance(bg) >= luminance(fg)
        val direction = if (darken) SuggestDirection.DARKEN else SuggestDirection.LIGHTEN
        val endpoint = if (darken) Argb(255, 0, 0, 0) else Argb(255, 255, 255, 255)
        var best = fg
        var bestRatio = contrastRatio(fg, bg)

        for (step in 1..SUGGEST_STEPS) {
            val t = step.toDouble() / SUGGEST_STEPS
            val mixed = mix(fg, endpoint, t)
            val mixedRatio = contrastRatio(mixed, bg)
            if (mixedRatio >= bestRatio) {
                best = mixed
                bestRatio = mixedRatio
            }
            if (passes(mixedRatio, threshold)) {
                return Suggestion(pack(mixed), mixedRatio, direction, reachedEndpoint = false)
            }
        }
        return Suggestion(pack(endpoint), bestRatio, direction, reachedEndpoint = true)
    }

    /** 通道线性插值：from 向 to 推进 t∈[0,1]，四舍五入取整。 */
    private fun mix(from: Argb, to: Argb, t: Double): Argb {
        fun channel(f: Int, u: Int): Int =
            Math.round(f + (u - f) * t).toInt().coerceIn(0, 255)
        return Argb(255, channel(from.r, to.r), channel(from.g, to.g), channel(from.b, to.b))
    }

    /** 长整型色值拆通道：alpha / R / G / B，位运算直取，不依赖平台颜色类。 */
    private fun channels(color: Long): Argb = Argb(
        alpha = ((color ushr 24) and 0xFF).toInt(),
        r = ((color ushr 16) and 0xFF).toInt(),
        g = ((color ushr 8) and 0xFF).toInt(),
        b = (color and 0xFF).toInt(),
    )

    /** 打包不透明 ARGB 长整型：0xFFRRGGBB。 */
    private fun pack(c: Argb): Long =
        (0xFFL shl 24) or (c.r.toLong() shl 16) or (c.g.toLong() shl 8) or c.b.toLong()
}
