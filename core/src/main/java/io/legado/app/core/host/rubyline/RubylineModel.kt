package io.legado.app.core.host.rubyline

/** 单行排版结论；纵向留白与基线均以行顶为原点的整数像素偏移。 */
data class RubyLineRow(
    val lineIndex: Int,
    val capacity: Int,
    val topPad: Int,
    val bottomPad: Int,
    val baselineOffset: Int,
)

/** 一轮行排结论快照；rows 数量即分行数，纵向指标对所有行一致。 */
data class RubyLineState(
    val rows: List<RubyLineRow>,
    val capacity: Int,
    val lineCount: Int,
    val topPad: Int,
    val bottomPad: Int,
    val baselineOffset: Int,
    val nowMs: Long,
)

/** 事件封闭集合：按单元高度/行高/行宽计算分行与留白 / 复位。 */
sealed interface RubylineEvent {
    /** unitHeight 单元总高；lineHeight 行高；maxWidth 最大行宽；unitWidth 单单元横宽；unitCount 单元总数。 */
    data class Line(
        val unitHeight: Int,
        val lineHeight: Int,
        val maxWidth: Int,
        val unitWidth: Int,
        val unitCount: Int,
        val nowMs: Long,
    ) : RubylineEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubylineEvent
}

/** 处置标记：FIT 从容；TIGHT 纵向无富余；OVERFLOW 单元高于行高；REJECTED/FAILED 脏数据。 */
enum class RubyLineMark { FIT, TIGHT, OVERFLOW, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（纵向超挤或行宽放不下单单元）/ Empty（无单元）/ Failed（非正尺寸）。 */
enum class RubylineStage { Ready, Degraded, Empty, Failed }
