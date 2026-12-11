package io.legado.app.ui.book.read.config

import io.legado.app.help.config.ReadTipConfig

/**
 * 「滑块进度 ↔ 持久化值」换算纯函数层（自 `TipConfigDialog.kt` 逐字抽出）。
 *
 * 口径与原 Dialog 内联实现逐值一致：公式、夹取边界、取整方式一律未改；
 * 本件不持有 View / Context / 生命周期，可在纯 JVM 单测中直接调用。
 *
 *  - 标题行距：持久化值范围 -20..30，滑块进度 0..50。
 *  - 标题数字间距：持久化值范围 -50..100，滑块进度 0..150。
 *  - 提示文字字号：持久化值边界取 `ReadTipConfig.minTextSize` / `maxTextSize`，
 *    滑块进度 0..(maxTextSize - minTextSize)。
 */
private const val TITLE_LINE_SPACING_MIN = -20
private const val TITLE_LINE_SPACING_MAX = 30

internal fun titleLineSpacingToProgress(spacing: Int): Int {
    return (spacing.coerceIn(TITLE_LINE_SPACING_MIN, TITLE_LINE_SPACING_MAX) -
        TITLE_LINE_SPACING_MIN)
}

internal fun titleLineSpacingFromProgress(progress: Int): Int {
    // 先在进度域（0..上限-下限）夹取再加偏移，避免 Int 极值先加负数溢出回绕。
    val progressRange = TITLE_LINE_SPACING_MAX - TITLE_LINE_SPACING_MIN
    return progress.coerceIn(0, progressRange) + TITLE_LINE_SPACING_MIN
}

internal fun titleLineSpacingDisplayValue(progress: Int): String {
    return (titleLineSpacingFromProgress(progress) / 10f).toString()
}

private const val TITLE_NUMBER_SPACING_MIN = -50
private const val TITLE_NUMBER_SPACING_MAX = 100

internal fun titleNumberSpacingToProgress(spacing: Int): Int {
    return spacing.coerceIn(TITLE_NUMBER_SPACING_MIN, TITLE_NUMBER_SPACING_MAX) -
        TITLE_NUMBER_SPACING_MIN
}

internal fun titleNumberSpacingFromProgress(progress: Int): Int {
    // 先在进度域（0..上限-下限）夹取再加偏移，避免 Int 极值先加负数溢出回绕。
    val progressRange = TITLE_NUMBER_SPACING_MAX - TITLE_NUMBER_SPACING_MIN
    return progress.coerceIn(0, progressRange) + TITLE_NUMBER_SPACING_MIN
}

internal fun tipTextSizeToProgress(textSize: Int): Int {
    return textSize.coerceIn(ReadTipConfig.minTextSize, ReadTipConfig.maxTextSize) -
        ReadTipConfig.minTextSize
}

internal fun tipTextSizeFromProgress(progress: Int): Int {
    // 先在进度域（0..max-min）夹取再加偏移，避免 Int 极值先加偏移溢出回绕。
    val progressRange = ReadTipConfig.maxTextSize - ReadTipConfig.minTextSize
    return progress.coerceIn(0, progressRange) + ReadTipConfig.minTextSize
}
