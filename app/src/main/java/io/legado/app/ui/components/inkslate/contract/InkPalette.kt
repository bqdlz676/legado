package io.legado.app.ui.components.inkslate.contract

import io.legado.app.ui.components.ComponentPalette

/**
 * S-12 画板 InkSlate · 六色预设 → 全站 token 单源映射（切片-12 §8.2 逐字落地）。
 *
 * 颜色预设原文：朱砂 · 墨灰 · 花青 · 藤黄 · 暖金 · 石青。
 *
 * 六色全部直连 [ComponentPalette] 正式语义 token；本文件不另写裸 hex，也不留「就近复用
 * 临时映射」口径。墨灰 / 花青 / 藤黄三支为切片-12 画板预设增补色，登记于 [ComponentPalette]，
 * 出处见 docs/落文-模块契约索引.md §1.3 派生口径（基础 token + 明度偏移 + 通道复算值）。
 */
enum class InkPalette(
    val label: String,
    val token: Long,
) {

    /** 朱砂：--text-accent 朱砂强调，直连 [ComponentPalette.TEXT_ACCENT] */
    VERMILION("朱砂", ComponentPalette.TEXT_ACCENT),

    /** 墨灰：画板预设语义色，直连 [ComponentPalette.INK_GRAY]（§1.3 以 text-tertiary 降明度 18% 登记） */
    INK_GRAY("墨灰", ComponentPalette.INK_GRAY),

    /** 花青：画板预设语义色，直连 [ComponentPalette.INDIGO]（§1.3 以 stone-blue 提明度 6% 登记） */
    INDIGO("花青", ComponentPalette.INDIGO),

    /** 藤黄：画板预设语义色，直连 [ComponentPalette.GAMBOGE]（§1.3 以 brand-copper 提明度 12% 登记） */
    GAMBOGE("藤黄", ComponentPalette.GAMBOGE),

    /** 暖金：--brand-gold，直连 [ComponentPalette.BRAND_GOLD] */
    WARM_GOLD("暖金", ComponentPalette.BRAND_GOLD),

    /** 石青：Toast 提示态同款青，直连 [ComponentPalette.STONE_BLUE] */
    STONE_BLUE("石青", ComponentPalette.STONE_BLUE);

    companion object {
        /** §8.2 六色总数，供单测与原文对账 */
        const val SPEC_COUNT: Int = 6

        /** 底部色条全部六色，顺序固定为 §8.2 原文顺序 */
        val bar: List<InkPalette> get() = entries
    }
}
