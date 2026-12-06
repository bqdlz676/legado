package io.legado.app.core.readingdeepen.balance

/**
 * 单元格宽口径：CJK / 全角记 2 格，ASCII 记 1 格（纯 JVM，不读字体度量）。
 *
 * 为什么本层用格数而不是像素：均衡裁决只需要相对宽度做方差比较；真实字宽由渲染层
 * 注入，本层不耦合字体。
 */
object CellWidth {

    /** 取单字宽（格）。 */
    fun of(ch: Char): Int = if (ch.code < 128) 1 else 2

    /** 取整串宽（格）。 */
    fun of(text: String): Int = text.sumOf { of(it) }
}

/**
 * 均衡后的一行：文字 + 宽度画像 + 原文断点下标；不可变。
 *
 * @property text 本行文字；各行拼回等于原文，阅读顺序不变。
 * @property width 本行宽度（格）。
 * @property start 断点在原文中的起始下标（含）。
 * @property end 断点在原文中的结束下标（含）。
 */
data class LineSlot(
    val text: String,
    val width: Int,
    val start: Int,
    val end: Int,
)
