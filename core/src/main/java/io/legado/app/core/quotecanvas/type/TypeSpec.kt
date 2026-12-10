package io.legado.app.core.quotecanvas.type

/**
 * 排版字号规格：字号、行高、每行字数。
 * 纯数值记录，不绑定系统字体度量；charsPerLine 由可用宽度除以字号反解得到。
 */
data class TypeSpec(
    val size: Float,
    val lineHeight: Float,
    val charsPerLine: Int
)
