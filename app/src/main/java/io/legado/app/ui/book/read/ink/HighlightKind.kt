package io.legado.app.ui.book.read.ink

import io.legado.app.help.HighlightStyle

/**
 * D20 ⑤ 五种高亮标记（古 / 今统一都给；问题清单.md:154 第五项，路线-D20 §3.5）。
 *
 * 五种与既有 [HighlightStyle] 通道对齐，本枚举只做分类与默认样式装配，
 * 不改 style JSON 内部结构，不重写既有高亮几何 / 匹配器：
 *  1. [PLAIN_FILL] 常规高亮：底色填充（RECTANGLE / PILL）；
 *  2. [MARKER] 荧光笔：[HighlightStyle.FillShape.MARKER] 半透明马克笔质感；
 *  3. [WAVY_LINE] 波浪线：下划线 [HighlightStyle.Kind.WAVY]；
 *  4. [SOLID_UNDERLINE] 下划线：下划线 [HighlightStyle.Kind.SOLID]；
 *  5. [NOTE_BUBBLE] 批注气泡：`note` 字段 + 气泡渲染，复用既有 HighlightNoteDialog 与阅读页气泡通道。
 */
enum class HighlightKind {

    /** 常规高亮：底色填充。 */
    PLAIN_FILL,

    /** 荧光笔：半透明马克笔质感。 */
    MARKER,

    /** 波浪线。 */
    WAVY_LINE,

    /** 下划线。 */
    SOLID_UNDERLINE,

    /** 批注气泡：正文不加装饰，批注走 note 字段与气泡通道。 */
    NOTE_BUBBLE;

    /** 是否批注气泡类（携带 `note`，由气泡通道渲染）。 */
    val isNoteBubble: Boolean get() = this == NOTE_BUBBLE

    /**
     * 按本类别装配默认 [HighlightStyle]。
     *
     * @param color 顶层色列 ARGB；0 = 跟随样式内颜色（与 BookHighlight.color 同口径）。
     * @return 五类对应的最小默认样式；批注气泡返回空样式，装饰全部由气泡层承担。
     */
    fun defaultStyle(color: Int): HighlightStyle = when (this) {
        PLAIN_FILL -> HighlightStyle(fill = color, fillShape = HighlightStyle.FillShape.RECTANGLE)
        MARKER -> HighlightStyle(fill = color, fillShape = HighlightStyle.FillShape.MARKER)
        WAVY_LINE -> HighlightStyle(
            underline = HighlightStyle.Underline(kind = HighlightStyle.Kind.WAVY, color = color)
        )
        SOLID_UNDERLINE -> HighlightStyle(
            underline = HighlightStyle.Underline(kind = HighlightStyle.Kind.SOLID, color = color)
        )
        NOTE_BUBBLE -> HighlightStyle()
    }

    companion object {
        /** 清单行点名的五种标记数量（古今统一，测试 / 汇总入口据此清点）。 */
        const val KIND_COUNT: Int = 5
    }
}
