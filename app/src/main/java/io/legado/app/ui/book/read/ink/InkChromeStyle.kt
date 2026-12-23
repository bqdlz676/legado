package io.legado.app.ui.book.read.ink

/**
 * 落文 · 页眉页脚六槽文本样式（S1：槽文本样式与溢出，H4/H5/H6）。
 *
 * 本件为纯 JVM 口径（不持有 Compose / View / Context），只负责把
 * `ReadTipConfig.tipTextSize` / `ReadTipConfig.tipColor` 归一化成渲染层可直接消费的样式值；
 * 真正的字号 / 颜色 / 省略号接线在 `InkChromeOverlay` 的槽位 Composable 里。
 *
 * 口径：
 *  - 字号：夹取 5..50（与 `ReadTipConfig.minTextSize` / `maxTextSize` 同界）；0 或负数兜底 12f。
 *  - 颜色：[colorArgb] == 0 表示「用户选默认」，渲染层回退 `InkTokens.textSecondary`；
 *    非 0 原样保留 ARGB 值（用户显式选色，暗色下按原值使用，不再二次映射）。
 *  - 行：单行优先，超长单行省略号收尾，不允许换行压正文。
 */
data class ChromeTextStyle(
    val fontSizeSp: Float = 12f,
    val colorArgb: Int = 0,
    val maxLines: Int = 1,
    val overflowEllipsis: Boolean = true,
)

/**
 * 页眉 / 页脚整行四向边距（dp 口径，S2 从 `ReadBookConfig` 八值算出后分别传入）。
 *
 * 默认值与 patch233 基线一致：左右 16dp、上下 6dp。
 */
data class ChromeRowPadding(
    val leftDp: Float = 16f,
    val topDp: Float = 6f,
    val rightDp: Float = 16f,
    val bottomDp: Float = 6f,
)

object InkChromeStyles {

    /** 字号下界（同 `ReadTipConfig.minTextSize`）。 */
    private const val MIN_TEXT_SIZE = 5

    /** 字号上界（同 `ReadTipConfig.maxTextSize`）。 */
    private const val MAX_TEXT_SIZE = 50

    /** 非法字号兜底值（sp）。 */
    private const val FALLBACK_TEXT_SIZE = 12f

    /** 旧口径显式选色与页面底色的最低对比度（大字 / 非正文图形基线 3.0；仅旧路径使用）。 */
    private const val MIN_CONTRAST_RATIO = 3.0

    /**
     * 从 `ReadTipConfig` 派生槽位文本样式。
     *
     * @param tipTextSize `ReadTipConfig.tipTextSize`（Int）；夹取 5..50，0 / 负 → 12f。
     * @param tipColor `ReadTipConfig.tipColor`（Int）；0 = 默认色（渲染层回退 token），非 0 = 该 ARGB 原色。
     */
    fun from(tipTextSize: Int, tipColor: Int): ChromeTextStyle {
        val size = when {
            tipTextSize <= 0 -> FALLBACK_TEXT_SIZE
            else -> tipTextSize.coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE).toFloat()
        }
        return ChromeTextStyle(
            fontSizeSp = size,
            colorArgb = tipColor,
            maxLines = 1,
            overflowEllipsis = true,
        )
    }

    /**
     * 槽文本最终颜色（W84 接线：暗色下按 WCAG AA_NORMAL 4.5 裁决，H5 保底）。
     *
     * 裁决口径（[strictContrast] = true，默认）：
     *  - 配置前景取 [ChromeTextStyle.colorArgb]；为 0（用户选"默认"）时取 [fallbackArgb]
     *    （即 `InkTokens.textSecondary`）作为有效前景；
     *  - 显式 / 有效前景走 [InkChromeContrast.ensureReadable]：原色达标（≥4.5）→ 原色 `AS_IS`；
     *    不达标朝与底色相反的端点插值推到达标 `ADJUSTED`；两端点都推不到 → 回 [fallbackArgb]
     *    `FALLBACK`；取 `ReadableResult.colorArgb` 上屏。
     *
     * 兜底口径（不猜底色）：
     *  - 底色不可知——[backgroundArgb] 全零（未提供）或 alpha < 0xFF（透明，未合成到实色）——
     *    不跑对比度裁决，落回旧 [InkChromeContrast.pickReadableOn] 二选一；
     *  - [strictContrast] = false：逐字节回归旧路径（A/B 与回滚用），阈值取 [minRatio]。
     *
     * @param style 槽文本样式（只读 [ChromeTextStyle.colorArgb]）。
     * @param backgroundArgb 页面底色 ARGB（`InkTokens.BG_PAGE.toArgb()`）；0 / 透明视为不可知。
     * @param fallbackArgb 兜底颜色 ARGB（`InkTokens.textSecondary.toArgb()`）。
     * @param minRatio 旧路径最低对比度阈值，默认 3.0；仅 [strictContrast] = false / 底色不可知时生效。
     * @param strictContrast 是否启用 AA_NORMAL 4.5 真对比度裁决；false 逐字节回归旧路径。
     */
    fun readableColor(
        style: ChromeTextStyle,
        backgroundArgb: Int,
        fallbackArgb: Int,
        minRatio: Double = MIN_CONTRAST_RATIO,
        strictContrast: Boolean = true,
    ): Int {
        if (!strictContrast || !isBackgroundKnown(backgroundArgb)) {
            return legacyReadableColor(style, backgroundArgb, fallbackArgb, minRatio)
        }
        val configuredArgb = if (style.colorArgb != 0) style.colorArgb else fallbackArgb
        return InkChromeContrast.ensureReadable(
            fgArgb = configuredArgb,
            bgArgb = backgroundArgb,
            fallbackArgb = fallbackArgb,
            level = InkChromeContrast.WcagLevel.AA_NORMAL,
        ).colorArgb
    }

    /**
     * 旧口径二选一保底（兼容 / 回滚 / 底色不可知兜底）：默认色直取兜底；显式色达标用首选，否则兜底。
     */
    private fun legacyReadableColor(
        style: ChromeTextStyle,
        backgroundArgb: Int,
        fallbackArgb: Int,
        minRatio: Double,
    ): Int = if (style.colorArgb == 0) {
        fallbackArgb
    } else {
        InkChromeContrast.pickReadableOn(backgroundArgb, style.colorArgb, fallbackArgb, minRatio)
    }

    /**
     * 底色是否可知：全零（未提供）或 alpha < 0xFF（透明 / 未合成）一律判不可知，不拿透明色当实色猜对比度。
     */
    private fun isBackgroundKnown(argb: Int): Boolean =
        argb != 0 && ((argb ushr 24) and 0xFF) >= 0xFF
}
