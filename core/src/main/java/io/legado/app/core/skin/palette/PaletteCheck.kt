package io.legado.app.core.skin.palette

import io.legado.app.core.skin.color.ColorContrast

/**
 * 同一皮肤内对比度自检：主文 / 次文对底 ≥ 正文阈值，强调对底 ≥ 图形档阈值，失败给槽位清单。
 *
 * 为什么在派生层做自检：色板刚生成就核对可读性，不等到渲染期才发现文字糊在底上；本件只做
 * 比值判定与槽位登记，不自动改色——返修决策归上层。阈值比较含等号：比值恰等于阈值判达标。
 */
object PaletteCheck {

    /** 自检结果：[pass] 全槽达标；[failures] 未达标槽位清单，顺序按 [PaletteSlot.ALL]。 */
    data class CheckResult(
        val pass: Boolean,
        val failures: List<PaletteSlot>,
    )

    /**
     * 核对整板对比度。
     * @param palette 待检派生色板。
     * @param textThreshold 正文阈值，默认 [ColorContrast.MIN_TEXT_CONTRAST]（4.5）。
     * @param graphicThreshold 图形 / 强调阈值，默认 [ColorContrast.MIN_GRAPHIC_CONTRAST]（3.0）。
     * @param secondaryThreshold 次文阈值，默认 [ColorContrast.MIN_SECONDARY_CONTRAST]（3.0）：
     *   次文是主文与底的混色，按正文 4.5 卡会让亮底派生板恒红，故单列一档。
     */
    fun check(
        palette: PaletteBuild.DerivedPalette,
        textThreshold: Double = ColorContrast.MIN_TEXT_CONTRAST,
        graphicThreshold: Double = ColorContrast.MIN_GRAPHIC_CONTRAST,
        secondaryThreshold: Double = ColorContrast.MIN_SECONDARY_CONTRAST,
    ): CheckResult {
        val bg = palette.color(PaletteSlot.BACKGROUND)
        val failures = mutableListOf<PaletteSlot>()

        val primaryRatio = ColorContrast.contrastRatio(palette.color(PaletteSlot.TEXT_PRIMARY), bg)
        if (primaryRatio < textThreshold) failures += PaletteSlot.TEXT_PRIMARY

        val secondaryRatio = ColorContrast.contrastRatio(palette.color(PaletteSlot.TEXT_SECONDARY), bg)
        if (secondaryRatio < secondaryThreshold) failures += PaletteSlot.TEXT_SECONDARY

        val accentRatio = ColorContrast.contrastRatio(palette.color(PaletteSlot.ACCENT), bg)
        if (accentRatio < graphicThreshold) failures += PaletteSlot.ACCENT

        return CheckResult(failures.isEmpty(), failures.toList())
    }
}
