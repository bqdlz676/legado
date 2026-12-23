package io.legado.app.ui.components.inkslate

import io.legado.app.ui.components.InkIconSet
import io.legado.app.ui.components.inkslate.contract.InkPalette

/**
 * 画板六色预设 → 体系色矢量图标映射（切片-24 `SYSTEM_COLORS` 落点）。
 *
 * 为什么映射单独收成纯 JVM 对象：色条按 [InkPalette.bar] 顺序渲染，预设与图标的一一对应关系
 * 由普通 JVM 单测钉在本对象上；错配（花青挂到石青、藤黄挂到暖金）是本域最不能出的错，
 * 单测逐项断言preset ↔ 图标同序同色。
 *
 * 语义对应（切片-24 体系色六件，preset 原名 → 图标内嵌原色）：
 *  - [InkPalette.VERMILION] 朱砂 → [InkIconSet.COLOR_VERMILLION]；
 *  - [InkPalette.INK_GRAY] 墨灰 → [InkIconSet.COLOR_INK_GRAY]；
 *  - [InkPalette.INDIGO] 花青 → [InkIconSet.COLOR_FLOWER_BLUE]；
 *  - [InkPalette.GAMBOGE] 藤黄 → [InkIconSet.COLOR_VINE_YELLOW]；
 *  - [InkPalette.WARM_GOLD] 暖金 → [InkIconSet.COLOR_WARM_GOLD]；
 *  - [InkPalette.STONE_BLUE] 石青 → [InkIconSet.COLOR_STONE_BLUE]。
 *
 * 注意：图标内嵌的是切片-24 规格原色；笔画实际取色仍走 [InkDerivedColors] token 回落，
 * 花青/藤黄待 token 系统补登记后两侧再统一。
 */
object SystemColorIcons {

    /** 预设 → 图标；枚举封闭，六色一一对应，不收尾兜底。 */
    fun iconFor(preset: InkPalette): Int = when (preset) {
        InkPalette.VERMILION -> InkIconSet.COLOR_VERMILLION
        InkPalette.INK_GRAY -> InkIconSet.COLOR_INK_GRAY
        InkPalette.INDIGO -> InkIconSet.COLOR_FLOWER_BLUE
        InkPalette.GAMBOGE -> InkIconSet.COLOR_VINE_YELLOW
        InkPalette.WARM_GOLD -> InkIconSet.COLOR_WARM_GOLD
        InkPalette.STONE_BLUE -> InkIconSet.COLOR_STONE_BLUE
    }

    /** 六色按 [InkPalette.bar] 顺序陈列的图标清单，供单测断言枚数、顺序与去重。 */
    val ordered: List<Int> = InkPalette.bar.map { iconFor(it) }
}
