package io.legado.app.ui.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WB277 · 文字前景对比度阈值判定与回退选色解析器（纯函数状态机，零平台依赖、不持有可变状态、
 * 同输入幂等）。
 *
 * 为什么存在：把 [ThemeContrastState] 各终态之间的编排规则从接线层抽成可单测纯逻辑：入口先显式
 * 拒绝阈值非法 / 挡位未知 / alpha 非不透明 / 通道越界 / 双色相同；合法输入按 WCAG sRGB 相对亮度
 * 算对比度比，首对达标直出；不足则前景三通道补色取反压原底色重试；两试皆不足落端点墨色 / 纸白
 * 确定序回退。
 *
 * 确定性口径：端点方案并列时固定 [ThemeTerminalScheme.INK_ON_PAPER] 在先；同一输入两次调用逐字段
 * 一致；入参不被修改，输出快照不可变；不读时钟、不抛业务运行时异常；不 import `android.*` / `androidx.*`。
 */
object ThemeContrastResolver {

    /**
     * 判定入口：前景色 + 底色 + 字号挡位 → 判定终态。
     *
     * @param foreground 前景文字色；通道越界落 [ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE]。
     * @param background 底色；同上。
     * @param tier 字号挡位；null 落 [ThemeContrastRejectReason.TIER_UNKNOWN]。
     * @param foregroundAlpha 前景 alpha；非全不透明落 [ThemeContrastRejectReason.ALPHA_NOT_OPAQUE]。
     * @param backgroundAlpha 底色 alpha；同上。
     * @param explicitThreshold 显式阈值覆盖；null 按挡位取默认下限；非正 / 非有限落
     * [ThemeContrastRejectReason.THRESHOLD_INVALID]。
     * @return [ThemeContrastState.Accepted] / [ThemeContrastState.FallbackTerminal] /
     * [ThemeContrastState.Rejected] 之一。
     */
    fun resolve(
        foreground: ThemeContrastRgb,
        background: ThemeContrastRgb,
        tier: ThemeFontSizeTier?,
        foregroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        backgroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        explicitThreshold: Double? = null,
    ): ThemeContrastState {
        // ① 阈值非正 / 非有限：会沿对比链污染整次判定，入口即拒，不夹取到端点下限。
        if (explicitThreshold != null) {
            if (!explicitThreshold.isFinite() || explicitThreshold <= 0.0) {
                return ThemeContrastState.Rejected(
                    ThemeContrastRejectReason.THRESHOLD_INVALID,
                    "显式对比度下限非法：$explicitThreshold；须为有限正值，不就近夹取",
                )
            }
        }
        // ② 挡位未知：不猜正文 / 大字默认档，留痕拒绝。
        if (tier == null) {
            return ThemeContrastState.Rejected(
                ThemeContrastRejectReason.TIER_UNKNOWN,
                "字号挡位未知（null）；须显式传入 ThemeFontSizeTier.BODY / LARGE 之一",
            )
        }
        // ③ alpha 非全不透明：本件按不透明口径计算，半透明叠合归视觉层另单，不静默忽略 alpha。
        if (foregroundAlpha != ThemeContrastLimits.OPAQUE_ALPHA ||
            backgroundAlpha != ThemeContrastLimits.OPAQUE_ALPHA
        ) {
            return ThemeContrastState.Rejected(
                ThemeContrastRejectReason.ALPHA_NOT_OPAQUE,
                "alpha 非全不透明：前景 alpha=$foregroundAlpha，底色 alpha=$backgroundAlpha；" +
                    "本件只按不透明口径判定，半透明叠合归视觉层另单",
            )
        }
        // ④ 通道越界：不就近夹取，显式拒绝并带回三通道实值。
        if (!foreground.inChannelRange() || !background.inChannelRange()) {
            return ThemeContrastState.Rejected(
                ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE,
                "通道越界：前景=(${foreground.red},${foreground.green},${foreground.blue})，" +
                    "底色=(${background.red},${background.green},${background.blue})；须在 " +
                    "${ThemeContrastLimits.CHANNEL_MIN}..${ThemeContrastLimits.CHANNEL_MAX}",
            )
        }
        // ⑤ 双色完全相同：对比度恒为 1:1，无对比可言，显式拒绝。
        if (foreground == background) {
            return ThemeContrastState.Rejected(
                ThemeContrastRejectReason.IDENTICAL_COLORS,
                "前景与底色三通道完全相同（$foreground），对比度恒为 1:1，须先更换一色",
            )
        }

        val threshold = explicitThreshold ?: defaultThreshold(tier)
        val originalRatio = contrastRatio(foreground, background)
        if (isPassed(originalRatio, threshold)) {
            return ThemeContrastState.Accepted(
                foreground = foreground,
                background = background,
                ratio = originalRatio,
                threshold = threshold,
                tier = tier,
                source = ThemePairingSource.ORIGINAL,
            )
        }

        // ⑥ 取反复试：前景三通道按 255−c 补色，底色保持不变；补色后通道仍在 0..255 内。
        val invertedForeground = invert(foreground)
        val invertedRatio = contrastRatio(invertedForeground, background)
        if (isPassed(invertedRatio, threshold)) {
            return ThemeContrastState.Accepted(
                foreground = invertedForeground,
                background = background,
                ratio = invertedRatio,
                threshold = threshold,
                tier = tier,
                source = ThemePairingSource.INVERTED,
            )
        }

        // ⑦ 两试皆不足：端点墨色 / 纸白两方案取较大比值；并列固定 INK_ON_PAPER 在先。
        return resolveTerminal(originalRatio, invertedRatio)
    }

    /**
     * 事件归约：本状态机无内存态，忽略上一态，按事件输入重算；非法输入落拒绝态。
     *
     * @param state 上一态（本件不读取，仅为对齐状态机归约口径保留形参）。
     * @param event 判定事件。
     */
    fun reduce(
        state: ThemeContrastState,
        event: ThemeContrastEvent.Check,
    ): ThemeContrastState = resolve(
        foreground = event.foreground,
        background = event.background,
        tier = event.tier,
        foregroundAlpha = event.foregroundAlpha,
        backgroundAlpha = event.backgroundAlpha,
        explicitThreshold = event.explicitThreshold,
    )

    /** 挡位默认下限：BODY 取 [ThemeContrastLimits.BODY_MIN]，LARGE 取 [ThemeContrastLimits.LARGE_MIN]。 */
    private fun defaultThreshold(tier: ThemeFontSizeTier): Double = when (tier) {
        ThemeFontSizeTier.BODY -> ThemeContrastLimits.BODY_MIN
        ThemeFontSizeTier.LARGE -> ThemeContrastLimits.LARGE_MIN
    }

    /** 达标判定：比值 ≥ 下限 − 浮点容差，尾差不误判。 */
    private fun isPassed(ratio: Double, threshold: Double): Boolean =
        ratio >= threshold - ThemeContrastLimits.RATIO_EPSILON

    /**
     * 端点回退裁决：墨色压纸白 / 纸白压墨色两方案各算比值，取较大者；并列时固定
     * [ThemeTerminalScheme.INK_ON_PAPER] 在先（确定序）。
     */
    private fun resolveTerminal(
        originalRatio: Double,
        invertedRatio: Double,
    ): ThemeContrastState.FallbackTerminal {
        val inkOnPaper = contrastRatio(ThemeContrastLimits.TERMINAL_INK, ThemeContrastLimits.TERMINAL_PAPER)
        val paperOnInk = contrastRatio(ThemeContrastLimits.TERMINAL_PAPER, ThemeContrastLimits.TERMINAL_INK)
        return if (paperOnInk > inkOnPaper) {
            ThemeContrastState.FallbackTerminal(
                foreground = ThemeContrastLimits.TERMINAL_PAPER,
                background = ThemeContrastLimits.TERMINAL_INK,
                ratio = paperOnInk,
                scheme = ThemeTerminalScheme.PAPER_ON_INK,
                originalRatio = originalRatio,
                invertedRatio = invertedRatio,
            )
        } else {
            // 并列（含理论对称相等）落 INK_ON_PAPER，确定序不依赖遍历次序。
            ThemeContrastState.FallbackTerminal(
                foreground = ThemeContrastLimits.TERMINAL_INK,
                background = ThemeContrastLimits.TERMINAL_PAPER,
                ratio = inkOnPaper,
                scheme = ThemeTerminalScheme.INK_ON_PAPER,
                originalRatio = originalRatio,
                invertedRatio = invertedRatio,
            )
        }
    }

    /** 前景补色取反：单通道 255−c；合法通道补色后仍落在 0..255。 */
    fun invert(color: ThemeContrastRgb): ThemeContrastRgb = ThemeContrastRgb(
        red = ThemeContrastLimits.CHANNEL_MAX - color.red,
        green = ThemeContrastLimits.CHANNEL_MAX - color.green,
        blue = ThemeContrastLimits.CHANNEL_MAX - color.blue,
    )

    /** WCAG sRGB 相对亮度：单通道线性化后按 0.2126 / 0.7152 / 0.0722 加权，闭区间 [0,1]。 */
    fun relativeLuminance(color: ThemeContrastRgb): Double {
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * WCAG 对比度比值：较亮者加 0.05 为分子、较暗者加 0.05 为分母；取值 [1, 21]。
     * 公式固定口径见 WCAG 2.1 SC 1.4.11 对比度计算，仓内同式锚点
     * `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:387`。
     */
    fun contrastRatio(
        foreground: ThemeContrastRgb,
        background: ThemeContrastRgb,
    ): Double {
        val light = max(relativeLuminance(foreground), relativeLuminance(background))
        val dark = min(relativeLuminance(foreground), relativeLuminance(background))
        return (light + 0.05) / (dark + 0.05)
    }

    /** 单通道 sRGB 线性化：≤ 0.03928 除 12.92，否则按 gamma 2.4 幂次（WCAG 2.1 公式内联实现）。 */
    private fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
}
