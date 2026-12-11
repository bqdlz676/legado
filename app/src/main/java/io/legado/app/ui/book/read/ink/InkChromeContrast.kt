package io.legado.app.ui.book.read.ink

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 页眉页脚文字对比度纯函数（WCAG 2.x 相对亮度 / 对比度，纯 JVM 可离线单测）。
 *
 * 用途：槽位文字色在给定底色上的可读性裁决——`pickReadableOn` 在首选色不达标时
 * 回退保底色，供 H5 暗色保底接线使用。本件不读 View / Context / 主题，ARGB 以 Int 入参。
 *
 * 口径约定：
 *  - **alpha 忽略**：入参 ARGB 的 alpha 字节不参与亮度计算；alpha < 0xFF 一律按不透明处理
 *  （透明色直接取其 RGB 当作实色），不做 alpha 混合、不叠底图。
 *  - **0 输入不崩**：ARGB = 0（全零）按黑色处理，通道值 0..255 直取，无除零 / 无越界。
 *  - **结果夹取**：对比度结果夹在 `1..21`（WCAG 理论区间），不越界输出。
 *  - sRGB 通道线性化：`c ≤ 0.03928` → `c / 12.92`；否则 `((c + 0.055) / 1.055)^2.4`。
 */
object InkChromeContrast {

    /** WCAG 相对亮度下限（同色对比度）。 */
    const val MIN_CONTRAST: Double = 1.0

    /** WCAG 相对亮度上限（黑白对比度）。 */
    const val MAX_CONTRAST: Double = 21.0

    /** sRGB 线性化阈值。 */
    private const val SRGB_THRESHOLD = 0.03928

    /**
     * 算 WCAG 相对亮度（0.0 = 纯黑，1.0 = 纯白）。
     *
     * @param argb 颜色 ARGB；alpha 忽略，按不透明处理。
     */
    fun relativeLuminance(argb: Int): Double {
        val r = channel(argb, 16)
        val g = channel(argb, 8)
        val b = channel(argb, 0)
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    /**
     * 前景 / 背景对比度 `(L1 + 0.05) / (L2 + 0.05)`，L1 为较亮者；结果夹在 [MIN_CONTRAST, MAX_CONTRAST]。
     *
     * 对比度对称：`contrastRatio(fg, bg) == contrastRatio(bg, fg)`。
     */
    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val light = max(relativeLuminance(fgArgb), relativeLuminance(bgArgb))
        val dark = min(relativeLuminance(fgArgb), relativeLuminance(bgArgb))
        val ratio = (light + 0.05) / (dark + 0.05)
        return ratio.coerceIn(MIN_CONTRAST, MAX_CONTRAST)
    }

    /**
     * 在底色上挑可读色：首选色对比度 ≥ [minRatio] 用首选色，否则回退保底色。
     *
     * @param bgArgb 底色 ARGB。
     * @param preferredArgb 首选文字色 ARGB。
     * @param fallbackArgb 首选色不达标时的保底文字色 ARGB。
     * @param minRatio 最低对比度阈值；非法值夹回 `1..21`，缺省 3.0（大字 / 槽位文本口径）。
     */
    fun pickReadableOn(
        bgArgb: Int,
        preferredArgb: Int,
        fallbackArgb: Int,
        minRatio: Double = 3.0,
    ): Int {
        val threshold = minRatio.coerceIn(MIN_CONTRAST, MAX_CONTRAST)
        return if (contrastRatio(preferredArgb, bgArgb) >= threshold) preferredArgb else fallbackArgb
    }

    /** 取某通道 0..1 浮点；alpha 字节（shift 24）不读取。 */
    private fun channel(argb: Int, shift: Int): Double =
        ((argb ushr shift) and 0xFF) / 255.0

    /** sRGB 通道线性化。 */
    private fun linearize(channel: Double): Double =
        if (channel <= SRGB_THRESHOLD) channel / 12.92
        else ((channel + 0.055) / 1.055).pow(2.4)
}
