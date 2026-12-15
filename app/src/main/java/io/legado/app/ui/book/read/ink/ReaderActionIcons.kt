package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.InkIconSet

/**
 * 阅读页单件动作槽位（切片-24 单件组：批注 / 主题色块 / 古今切换）。
 *
 * 为什么单立槽位枚举：三枚图标分属高亮菜单、主题面板、排版方向面板三个宿主，
 * 枚举把槽位与宿主解耦，界面侧按槽位取图标，映射关系由 JVM 单测钉死。
 */
enum class ReaderAction {
    /** 批注（卷轴意象）。 */
    ANNOTATE,

    /** 主题色块（实心圆 + 外圈环）。 */
    THEME_SWATCH,

    /** 古/今排版切换（竖线 + 横线段）。 */
    TOGGLE_LAYOUT,

    /** 画板总入口（铅笔意象，拉起既有墨板宿主 PaintActivity）。 */
    PAINT,
}

/**
 * 阅读页单件 → 矢量图标映射。
 *
 * 语义对应（切片-24 阅读页工具栏单件）：
 *  - [ReaderAction.ANNOTATE] 批注 → [InkIconSet.ANNOTATE]；
 *  - [ReaderAction.THEME_SWATCH] 主题色块 → [InkIconSet.THEME_SWATCH]；
 *  - [ReaderAction.TOGGLE_LAYOUT] 古今切换 → [InkIconSet.TOGGLE_LAYOUT]；
 *  - [ReaderAction.PAINT] 画板总入口 → [InkIconSet.PAINT]。
 */
object ReaderActionIcons {

    /** 槽位 → 图标；枚举封闭，四枚一一对应，不收尾兜底。 */
    fun iconFor(action: ReaderAction): Int = when (action) {
        ReaderAction.ANNOTATE -> InkIconSet.ANNOTATE
        ReaderAction.THEME_SWATCH -> InkIconSet.THEME_SWATCH
        ReaderAction.TOGGLE_LAYOUT -> InkIconSet.TOGGLE_LAYOUT
        ReaderAction.PAINT -> InkIconSet.PAINT
    }

    /** 四槽位按枚举顺序陈列的图标清单，供单测断言枚数、去重。 */
    val ordered: List<Int> = ReaderAction.entries.map { iconFor(it) }
}
