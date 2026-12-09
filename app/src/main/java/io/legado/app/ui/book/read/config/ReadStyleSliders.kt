package io.legado.app.ui.book.read.config

import io.legado.app.help.config.ReadTipConfig

/**
 * 阅读样式数值换算纯函数（进度滑杆 ↔ 配置数值，无 UI / Android 依赖，可 JVM 单测）。
 *
 * 口径沿用旧版 ReadStyleDialog / TipConfigDialog：进度 0..N 与配置数值区间线性映射，
 * 越界两端夹紧（clamp）；显示文案由进度反解数值后按系数折算成倍率文案，保留一位小数。
 * 本件只做 Int ↔ String 换算，不读 Context / Resources / View，也不持配置单例。
 */

// ── 正文行距（lineSpacingExtra）：数值区间 [-10, 40]，进度区间 [0, 50] ──

private const val LINE_SPACING_CONFIG_MIN = -10
private const val LINE_SPACING_CONFIG_MAX = 40
private const val LINE_SPACING_PROGRESS_OFFSET = 10

/** 正文行距配置值 → 滑杆进度；越界夹紧到进度区间 [0, 50]。 */
internal fun lineSpacingToProgress(value: Int): Int {
    return (value + LINE_SPACING_PROGRESS_OFFSET)
        .coerceIn(0, LINE_SPACING_CONFIG_MAX - LINE_SPACING_CONFIG_MIN)
}

/** 滑杆进度 → 正文行距配置值；越界夹紧到数值区间 [-10, 40]。 */
internal fun lineSpacingFromProgress(progress: Int): Int {
    return (progress - LINE_SPACING_PROGRESS_OFFSET)
        .coerceIn(LINE_SPACING_CONFIG_MIN, LINE_SPACING_CONFIG_MAX)
}

/** 滑杆进度 → 正文行距倍率文案（如 0.2 / -2.0 / 3.0）；系数 10，一位小数。 */
internal fun lineSpacingDisplayValue(progress: Int): String {
    return ((lineSpacingFromProgress(progress) - 10) / 10f).toString()
}

// ── 提示字号（tipTextSize）：数值区间 [5, 50]，进度区间 [0, 45] ──

/** 提示字号配置值 → 滑杆进度；区间对齐 [ReadTipConfig.minTextSize, ReadTipConfig.maxTextSize]。 */
internal fun tipTextSizeToProgress(textSize: Int): Int {
    return textSize.coerceIn(ReadTipConfig.minTextSize, ReadTipConfig.maxTextSize) -
        ReadTipConfig.minTextSize
}

/** 滑杆进度 → 提示字号配置值；越界夹紧到 [5, 50]。 */
internal fun tipTextSizeFromProgress(progress: Int): Int {
    return (progress + ReadTipConfig.minTextSize)
        .coerceIn(ReadTipConfig.minTextSize, ReadTipConfig.maxTextSize)
}

// ── 标题行距（titleLineSpacingExtra）：数值区间 [-20, 30]，进度区间 [0, 50] ──

private const val TITLE_LINE_SPACING_MIN = -20
private const val TITLE_LINE_SPACING_MAX = 30

/** 标题行距配置值 → 滑杆进度；越界夹紧到进度区间 [0, 50]。 */
internal fun titleLineSpacingToProgress(spacing: Int): Int {
    return (spacing.coerceIn(TITLE_LINE_SPACING_MIN, TITLE_LINE_SPACING_MAX) -
        TITLE_LINE_SPACING_MIN)
}

/** 滑杆进度 → 标题行距配置值；越界夹紧到数值区间 [-20, 30]。 */
internal fun titleLineSpacingFromProgress(progress: Int): Int {
    return (progress + TITLE_LINE_SPACING_MIN)
        .coerceIn(TITLE_LINE_SPACING_MIN, TITLE_LINE_SPACING_MAX)
}

/** 滑杆进度 → 标题行距倍率文案（如 -2.0 / 3.0）；系数 10，一位小数。 */
internal fun titleLineSpacingDisplayValue(progress: Int): String {
    return (titleLineSpacingFromProgress(progress) / 10f).toString()
}

// ── 标题数字间距（titleNumberSpacing）：数值区间 [-50, 100]，进度区间 [0, 150] ──

private const val TITLE_NUMBER_SPACING_MIN = -50
private const val TITLE_NUMBER_SPACING_MAX = 100

/** 标题数字间距配置值 → 滑杆进度；越界夹紧到进度区间 [0, 150]。 */
internal fun titleNumberSpacingToProgress(spacing: Int): Int {
    return spacing.coerceIn(TITLE_NUMBER_SPACING_MIN, TITLE_NUMBER_SPACING_MAX) -
        TITLE_NUMBER_SPACING_MIN
}

/** 滑杆进度 → 标题数字间距配置值；越界夹紧到数值区间 [-50, 100]。 */
internal fun titleNumberSpacingFromProgress(progress: Int): Int {
    return (progress + TITLE_NUMBER_SPACING_MIN)
        .coerceIn(TITLE_NUMBER_SPACING_MIN, TITLE_NUMBER_SPACING_MAX)
}
