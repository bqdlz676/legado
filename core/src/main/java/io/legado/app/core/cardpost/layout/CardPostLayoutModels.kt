package io.legado.app.core.cardpost.layout

/**
 * 摘录卡片排版 · 布局快照与封闭结果模型（不可变纯数据）。
 * 为什么结果分三态：排入 / 占位 / 数据不足互斥，禁 `null` 兜底；视觉样式（底纹、墨色、
 * 辉光、字距）不在本件，归接线层另单。
 */

/**
 * 卡片版面测算快照（不可变）。
 * @param frame 输入画布几何（原值回传，便于接线层核对）。
 * @param innerWidthCells 版心宽（格）：卡面宽扣左右双边留白。
 * @param innerHeightCells 版心高（格）：卡面高扣上下双边留白。
 * @param lineHeightCells 单行高（格）：字号 / 基准字号 × 行距系数。
 * @param charsPerLine 每行可容字数（按整格折算）。
 * @param linesPerColumn 版心高可容纳整行数。
 * @param slices 段落排布切片；[ParagraphSlice.carriedOver] 为溢出留痕。
 * @param truncated 是否存在排不下的段落；`true` 时 [slices] 中含 carriedOver 段。
 */
data class CardPostLayoutSnapshot(
    val frame: CardPostFrame,
    val innerWidthCells: Float,
    val innerHeightCells: Float,
    val lineHeightCells: Float,
    val charsPerLine: Int,
    val linesPerColumn: Int,
    val slices: List<ParagraphSlice>,
    val truncated: Boolean,
)

/**
 * 卡片排版封闭结果：排入 / 占位 / 数据不足 三态互斥，禁 `null`。
 */
sealed class CardPostLayoutResult {

    /**
     * 已排入：正文段落完成版面测算；可能带溢出留痕（[CardPostLayoutSnapshot.truncated]）。
     * @param snapshot 落定的版面决策。
     */
    data class Laid(
        val snapshot: CardPostLayoutSnapshot,
    ) : CardPostLayoutResult()

    /**
     * 占位：正文空白（null / 空串 / 纯空白）。按规格给占位而非崩溃；
     * 占位文案由接线层渲染，本件只回传占位标记与成因。
     * @param placeholderText 占位展示文案（固定常量，不依输入猜字）。
     * @param reason 占位成因（中文短句，可直接展示核对）。
     */
    data class Placeholder(
        val placeholderText: String,
        val reason: String,
    ) : CardPostLayoutResult()

    /**
     * 数据不足 / 规格非法：画布非正、边距负或超短边、字号 / 行距非正、版心容不下一行等；
     * 上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : CardPostLayoutResult()
}
