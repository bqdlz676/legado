package io.legado.app.core.skin.palette

import io.legado.app.core.skin.color.ArgbColor
import io.legado.app.core.skin.color.ColorContrast
import io.legado.app.core.skin.color.ColorMix

/**
 * 由基色种子按槽位规则生成整张七槽色板，缺色回落不空。
 *
 * 为什么 core 自收 [SkinBase] 而不引用 app 的 SkinSpec：core 是纯 JVM 层，模块依赖方向不允许
 * 反向依赖 ui2；ui2 层读 SkinSpec 后映射成本件种子即可。种子为 0x00000000（alpha=0）视为
 * 未赋值，对应槽位直接落 [PaletteFallback]，不猜默认色相。
 *
 * 派生规则：
 *  - 底 = 种子底（缺失落兜底底）；面 = 底沿白轴抬一档（暗套抬 0.10，亮套抬 0.06）。
 *  - 主文 = 深 / 浅墨按底色对比度择优；次文 = 主文与底按 0.45 混出的退一档。
 *  - 描线 = 强调色与底按 0.35 混出；强调 / 警示缺色落兜底对应槽。
 */
object PaletteBuild {

    /**
     * core 侧基色输入快照：只收派生必需的四枚种子 + 明暗套别。
     * @param base 纸面底色种子；alpha=0 表示未赋值。
     * @param ink 墨色种子（文字取向参照）；alpha=0 表示未赋值，走兜底深 / 浅墨。
     * @param accent 强调色种子；alpha=0 落兜底强调。
     * @param warn 警示色种子；alpha=0 落兜底警示。
     * @param isDark 暗套 true / 亮套 false；影响浮起面抬浅幅度与文字取向。
     */
    data class SkinBase(
        val base: Long,
        val ink: Long,
        val accent: Long,
        val warn: Long,
        val isDark: Boolean,
    )

    /** 派生结果色板：七槽齐全；取槽永远回落到兜底色，不返回透明空槽。 */
    class DerivedPalette internal constructor(
        private val slots: Map<PaletteSlot, Long>,
    ) {
        /** 取槽色；槽位缺失时回 [PaletteFallback]，保证调用方拿到实色。 */
        fun color(slot: PaletteSlot): Long = slots[slot] ?: PaletteFallback.color(slot)

        /** 全量槽位遍历，顺序固定为 [PaletteSlot.ALL]。 */
        fun entries(): List<Pair<PaletteSlot, Long>> =
            PaletteSlot.ALL.map { it to color(it) }
    }

    /** 兜底深墨 / 浅墨两枚参照，供对比度择优；ink 种子缺失时用它们。 */
    private const val DARK_INK: Long = 0xFF221D15L
    private const val LIGHT_INK: Long = 0xFFF2E8D0L

    /** 生成整板：任一透明种子落兜底，派生结果七槽不缺、不空、不抛。 */
    fun build(base: SkinBase): DerivedPalette {
        val bg = if (ArgbColor.of(base.base).isTransparent) PaletteFallback.BACKGROUND else base.base
        val accent = if (ArgbColor.of(base.accent).isTransparent) PaletteFallback.ACCENT else base.accent
        val warn = if (ArgbColor.of(base.warn).isTransparent) PaletteFallback.WARN else base.warn

        val surfaceStep = if (base.isDark) 0.10 else 0.06
        val surface = ColorMix.lighten(bg, surfaceStep)

        val darkSeed = if (ArgbColor.of(base.ink).isTransparent) DARK_INK else base.ink
        val primary = ColorContrast.bestTextColor(bg, darkSeed, LIGHT_INK)
        val secondary = ColorMix.mix(primary, bg, 0.45)

        val stroke = ColorMix.mix(accent, bg, 0.35)

        val plate = mapOf(
            PaletteSlot.BACKGROUND to bg,
            PaletteSlot.SURFACE to surface,
            PaletteSlot.TEXT_PRIMARY to primary,
            PaletteSlot.TEXT_SECONDARY to secondary,
            PaletteSlot.STROKE to stroke,
            PaletteSlot.ACCENT to accent,
            PaletteSlot.WARN to warn,
        )
        return DerivedPalette(plate)
    }

    /** 纯兜底整板：基色全缺时直接产出 [PaletteFallback] 七槽。 */
    fun fallback(): DerivedPalette = DerivedPalette(PaletteFallback.slots())
}
