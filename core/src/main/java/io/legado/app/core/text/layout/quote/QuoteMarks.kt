package io.legado.app.core.text.layout.quote

/**
 * 引号体例：外层一对、内层一对；外层单 / 双可注入，内层与之交替。
 *
 * @property outerOpen 外层开引号。
 * @property outerClose 外层闭引号。
 * @property innerOpen 内层开引号（引文之内再引文）。
 * @property innerClose 内层闭引号。
 */
data class QuoteMarkStyle(
    val outerOpen: String,
    val outerClose: String,
    val innerOpen: String,
    val innerClose: String,
) {
    companion object {
        /** 默认外层双弯引号、内层单弯引号。 */
        fun defaultDouble(): QuoteMarkStyle = QuoteMarkStyle("“", "”", "‘", "’")

        /** 直角括号体例：外层「」、内层『』，整理本排印常用。 */
        fun corner(): QuoteMarkStyle = QuoteMarkStyle("「", "」", "『", "』")
    }
}

/** 落位行角色：首引号 / 正文 / 末引号 / 出处。 */
enum class QuoteLineRole {
    /** 首引号独占行。 */
    MARK_OPEN,

    /** 引文正文行。 */
    BODY,

    /** 末引号独占行。 */
    MARK_CLOSE,

    /** 出处行：小字、右对齐挂块尾。 */
    SOURCE,
}

/**
 * 一条带引号体例的落位行。
 *
 * @property role 行角色。
 * @property text 行文本；引号行只放引号本身，不与正文同行。
 * @property rightAligned 是否右对齐；仅出处行为 true，其余左对齐。
 */
data class MarkedLine(
    val role: QuoteLineRole,
    val text: String,
    val rightAligned: Boolean = false,
)

/**
 * 引文引号处理：按层交替内外层引号，首末引号各自独占一行，出处小字右对齐挂块尾。
 * 纯文本编排，不绑渲染；字号小半号归上层样式层。
 */
class QuoteMarks(
    private val style: QuoteMarkStyle = QuoteMarkStyle.defaultDouble(),
) {

    /** 按层取一对引号：奇数层外层，偶数层内层，逐层交替。 */
    fun marksFor(depth: Int): Pair<String, String> =
        if (depth % 2 == 1) style.outerOpen to style.outerClose
        else style.innerOpen to style.innerClose

    /**
     * 给引文块加引号体例。
     *
     * 为什么首末引号独占行：古籍引文体例中引号不与正文同行起讫——同行贴字会被读者
     * 误读成句读的一部分，整段引文的起讫边界也不清；引号各占一行，引文块的首尾
     * 边界在版面上一眼可辨。出处另起一行，小字右对齐挂在末引号之后。
     */
    fun decorate(block: QuoteBlock): List<MarkedLine> {
        val (open, close) = marksFor(block.depth)
        val lines = mutableListOf<MarkedLine>()
        lines += MarkedLine(QuoteLineRole.MARK_OPEN, open)
        block.bodyLines.forEach { lines += MarkedLine(QuoteLineRole.BODY, it) }
        lines += MarkedLine(QuoteLineRole.MARK_CLOSE, close)
        block.source?.let { source ->
            lines += MarkedLine(QuoteLineRole.SOURCE, source, rightAligned = true)
        }
        return lines
    }
}
