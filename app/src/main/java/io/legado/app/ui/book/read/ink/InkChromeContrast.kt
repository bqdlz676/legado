package io.legado.app.ui.book.read.ink

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 页眉页脚文字对比度纯函数（WCAG 2.1 相对亮度 / 对比度，纯 JVM 可离线单测）。
 *
 * 用途：槽位文字色在给定底色上的可读性裁决。本件不读 View / Context / 主题，ARGB 以 Int 入参。
 *
 * 口径约定：
 *  - **alpha 忽略**：入参 ARGB 的 alpha 字节不参与亮度计算；alpha < 0xFF 一律按不透明处理
 *    （透明色直接取其 RGB 当作实色），不做 alpha 混合、不叠底图。
 *  - **0 输入不崩**：ARGB = 0（全零）按黑色处理，通道值 0..255 直取，无除零 / 无越界。
 *  - **结果夹取**：对比度结果夹在 `1..21`（WCAG 理论区间），不越界输出。
 *  - sRGB 通道线性化（WCAG 2.1）：`c ≤ 0.04045` → `c / 12.92`；否则 `((c + 0.055) / 1.055)^2.4`。
 *  - 页眉页脚字号 ≤14sp 属正文口径，达标线取 [WcagLevel.AA_NORMAL]（4.5）。
 */
object InkChromeContrast {

    /** WCAG 相对亮度下限（同色对比度）。 */
    const val MIN_CONTRAST: Double = 1.0

    /** WCAG 相对亮度上限（黑白对比度）。 */
    const val MAX_CONTRAST: Double = 21.0

    /** WCAG 2.1 sRGB 线性化阈值。 */
    private const val SRGB_THRESHOLD = 0.04045

    /** adjust 插值步进（64 档，原色到端点的细分粒度）。 */
    private const val ADJUST_STEPS = 64

    /** 纯黑 ARGB（adjust 端点之一）。 */
    private val BLACK_ARGB: Int = 0xFF000000L.toInt()

    /** 纯白 ARGB（adjust 端点之一）。 */
    private val WHITE_ARGB: Int = 0xFFFFFFFFL.toInt()

    /**
     * WCAG 2.1 等级与对比度阈值。
     * - [AA_NORMAL]：正文 / 小字（页眉页脚 ≤14sp 口径），4.5；
     * - [AA_LARGE]：大字 / 非正文图形，3.0；
     * - [AAA_NORMAL]：正文 AAA，7.0。
     */
    enum class WcagLevel(val ratio: Double) {
        AA_NORMAL(4.5),
        AA_LARGE(3.0),
        AAA_NORMAL(7.0),
    }

    /** [ensureReadable] 命中的兜底策略。 */
    enum class ReadableStrategy {
        /** 原色本身达标，未做改动。 */
        AS_IS,

        /** 原色不达标，向黑 / 白端点推到刚好达标。 */
        ADJUSTED,

        /** 黑 / 白两端点都推不到阈值，回退兜底色；策略明确标注，不静默返回不达标色。 */
        FALLBACK,
    }

    /** [ensureReadable] 结果：最终色 + 命中策略。 */
    data class ReadableResult(
        val colorArgb: Int,
        val strategy: ReadableStrategy,
    )

    /**
     * 算 WCAG 相对亮度（0.0 = 纯黑，1.0 = 纯白）。
     *
     * 权重 0.2126 / 0.7152 / 0.0722；alpha 忽略，按不透明处理。
     */
    fun relativeLuminance(argb: Int): Double {
        val r = channel(argb, 16)
        val g = channel(argb, 8)
        val b = channel(argb, 0)
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    /**
     * 前景 / 背景对比度 `(L_light + 0.05) / (L_dark + 0.05)`，L 为较亮者；
     * 结果夹在 [MIN_CONTRAST, MAX_CONTRAST]。
     *
     * 对比度对称：`contrastRatio(fg, bg) == contrastRatio(bg, fg)`，与参数顺序无关。
     */
    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val light = max(relativeLuminance(fgArgb), relativeLuminance(bgArgb))
        val dark = min(relativeLuminance(fgArgb), relativeLuminance(bgArgb))
        val ratio = (light + 0.05) / (dark + 0.05)
        return ratio.coerceIn(MIN_CONTRAST, MAX_CONTRAST)
    }

    /**
     * 是否达到 [level] 的 WCAG 对比度阈值。
     *
     * 页眉页脚 ≤14sp 走 [WcagLevel.AA_NORMAL]（4.5）。
     */
    fun meetsWcag(fgArgb: Int, bgArgb: Int, level: WcagLevel): Boolean =
        contrastRatio(fgArgb, bgArgb) >= level.ratio

    /**
     * 保底可读色：按策略依次尝试，返回最终色 + 命中策略。
     *
     * 1. **AS_IS**：原色与底色对比度 ≥ [level] 阈值 → 原样返回；
     * 2. **ADJUSTED**：原色不达标，朝与底色相反的端点（亮底推黑 / 暗底推白）逐通道插值，
     *    取第一个刚好达标的混合色；
     * 3. **FALLBACK**：黑 / 白两端点各自对底色都达不到阈值 → 返回 [fallbackArgb]，
     *    策略记为 [ReadableStrategy.FALLBACK]（明确标注未能推到达标，不静默返回不达标色）。
     *
     * @param fgArgb 首选文字色 ARGB。
     * @param bgArgb 底色 ARGB。
     * @param fallbackArgb 兜底文字色 ARGB（两端点都推不动时使用）。
     * @param level 达标等级，缺省 [WcagLevel.AA_NORMAL]（页眉页脚正文口径 4.5）。
     */
    fun ensureReadable(
        fgArgb: Int,
        bgArgb: Int,
        fallbackArgb: Int,
        level: WcagLevel = WcagLevel.AA_NORMAL,
    ): ReadableResult {
        val threshold = level.ratio
        if (contrastRatio(fgArgb, bgArgb) >= threshold) {
            return ReadableResult(fgArgb, ReadableStrategy.AS_IS)
        }
        val endpoint = if (relativeLuminance(bgArgb) >= 0.5) BLACK_ARGB else WHITE_ARGB
        if (contrastRatio(endpoint, bgArgb) < threshold) {
            return ReadableResult(fallbackArgb, ReadableStrategy.FALLBACK)
        }
        val adjusted = adjustToEndpoint(fgArgb, bgArgb, endpoint, threshold)
        return ReadableResult(adjusted, ReadableStrategy.ADJUSTED)
    }

    /**
     * 旧口径二选一保底（保留接线兼容）：首选色达标用首选，否则回退兜底色。
     *
     * @param bgArgb 底色 ARGB。
     * @param preferredArgb 首选文字色 ARGB。
     * @param fallbackArgb 首选色不达标时的保底文字色 ARGB。
     * @param minRatio 最低对比度阈值；非法值夹回 `1..21`，缺省 3.0。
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

    /** 朝端点插值，返回第一个达到阈值的混合色；端点本身已保证达标。 */
    private fun adjustToEndpoint(
        fgArgb: Int,
        bgArgb: Int,
        endpointArgb: Int,
        threshold: Double,
    ): Int {
        var result = endpointArgb
        for (step in 0..ADJUST_STEPS) {
            val t = step.toDouble() / ADJUST_STEPS
            val mixed = mixToward(fgArgb, endpointArgb, t)
            if (contrastRatio(mixed, bgArgb) >= threshold) {
                result = mixed
                break
            }
        }
        return result
    }

    /** 逐通道线性插值 `from + (to - from) * t`，t ∈ [0,1]。 */
    private fun mixToward(fromArgb: Int, toArgb: Int, t: Double): Int {
        var out = 0xFF000000L.toInt()
        for (shift in intArrayOf(16, 8, 0)) {
            val from = (fromArgb ushr shift) and 0xFF
            val to = (toArgb ushr shift) and 0xFF
            val mixed = (from + (to - from) * t).coerceIn(0.0, 255.0).toInt()
            out = out or (mixed shl shift)
        }
        return out
    }

    /** 取某通道 0..1 浮点；alpha 字节（shift 24）不读取。 */
    private fun channel(argb: Int, shift: Int): Double =
        ((argb ushr shift) and 0xFF) / 255.0

    /** sRGB 通道线性化（WCAG 2.1 阈值 0.04045）。 */
    private fun linearize(channel: Double): Double =
        if (channel <= SRGB_THRESHOLD) channel / 12.92
        else ((channel + 0.055) / 1.055).pow(2.4)
}
