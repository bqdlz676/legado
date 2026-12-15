package io.legado.app.ui.components.inkslate

import io.legado.app.ui.components.InkIconSet

/**
 * 画板工具 → 矢量图标映射（切片-24 `PAINT_TOOLS` 落点）。
 *
 * 为什么映射单独收成纯 JVM 对象：画板工具栏 [InkSlateTopBar] / [InkSlateBottomBar] 只负责把
 * 当前工具交给 Compose 渲染，枚数与对应关系由普通 JVM 单测钉在本对象上，不依赖 Android runtime、
 * 不测像素。界面侧只做 `painterResource(iconRes)`，不在这里画图、不定尺寸。
 *
 * 语义对应（切片-12 §8.1 工具集 × 切片-24 画板工具栏表）：
 *  - [InkTool.BRUSH] 画笔 → [InkIconSet.PAINT_BRUSH]；[InkTool.LINE] 直线 → [InkIconSet.PAINT_LINE]；
 *  - [InkTool.ARROW] 箭头 → [InkIconSet.PAINT_ARROW]；[InkTool.RECT] 矩形 → [InkIconSet.PAINT_RECT]；
 *  - [InkTool.CIRCLE] 圆 → [InkIconSet.PAINT_CIRCLE]；[InkTool.TEXT] 文字 → [InkIconSet.PAINT_TEXT]；
 *  - [InkTool.ERASER] 橡皮 → [InkIconSet.PAINT_ERASER]。
 *
 * 回落：撤销 / 重做在底栏是两个分列按钮，走 [undo] / [redo]；图层在 62 枚登记表内没有
 * 对应图层图标（`ic_paint_layers` 未纳入本轮登记），回落纯文字，不拿画笔图标顶替。
 */
object PaintToolIcons {

    /** 工具栏七件工具逐枚对应；枚举封闭，不收尾兜底。 */
    fun iconFor(tool: InkTool): Int = when (tool) {
        InkTool.BRUSH -> InkIconSet.PAINT_BRUSH
        InkTool.LINE -> InkIconSet.PAINT_LINE
        InkTool.ARROW -> InkIconSet.PAINT_ARROW
        InkTool.RECT -> InkIconSet.PAINT_RECT
        InkTool.CIRCLE -> InkIconSet.PAINT_CIRCLE
        InkTool.TEXT -> InkIconSet.PAINT_TEXT
        InkTool.ERASER -> InkIconSet.PAINT_ERASER
    }

    /** 底栏「撤销」按钮图标（↩ 折回箭头）。 */
    val undo: Int get() = InkIconSet.PAINT_UNDO

    /** 底栏「重做」按钮图标（↪ 折进箭头）。 */
    val redo: Int get() = InkIconSet.PAINT_REDO

    /** 底栏「导出」按钮图标（PNG/SVG 导出件）。 */
    val export: Int get() = InkIconSet.PAINT_EXPORT

    /** 七工具按枚举顺序陈列的图标清单，供单测断言枚数与去重。 */
    val ordered: List<Int> = InkTool.entries.map { iconFor(it) }
}
