package io.legado.app.core.text.layout.footnote

import kotlin.math.ceil

/**
 * 回推结果。
 *
 * @property rowsToPull 需从本页回推到下一页的正文行数；不超过本页正文现有行数。
 * @property freedNoteRows 回推后腾出的注文行位（按注文行高折算，向上取整）。
 * @property residualSpill 回推到位后仍放不下的残余注，交分页层再调一轮；无残余记空列表。
 */
data class BackshiftResult(
    val rowsToPull: Int,
    val freedNoteRows: Int,
    val residualSpill: List<NoteRef>,
)

/**
 * 正文回推器：注溢出时把本页正文行移到下一页，腾出的竖向空间让同页注尽量留下。
 *
 * 为什么回推而不是直接丢注：注号锚在正文里，注随文走才对得上号；能腾出空间
 * 留住的注先留，腾不出的残余才顺延下一页。回推行数只做算术裁决，正文行的
 * 实际搬移归分页层。
 */
object FootnoteBackshift {

    /**
     * 计算一轮回推。
     *
     * @param spill 上一轮规划溢出的尾部注（按注号序）。
     * @param footArea 本页脚区。
     * @param bodyLineHeight 正文单行行高；上层注入，本层不读字号。
     * @param noteMetrics 注文折行度量。
     * @param bodyRowsOnPage 本页当前正文行数；回推上限即此数，不把正文推成空页。
     */
    fun pull(
        spill: List<NoteRef>,
        footArea: FootArea,
        bodyLineHeight: Float,
        noteMetrics: NoteMetrics,
        bodyRowsOnPage: Int,
    ): BackshiftResult {
        if (spill.isEmpty()) return BackshiftResult(0, 0, emptyList())
        if (bodyRowsOnPage <= 0 || bodyLineHeight <= 0f || footArea.lineHeight <= 0f) {
            return BackshiftResult(0, 0, spill)
        }

        val needRows = spill.sumOf { noteMetrics.rowCountOf(it) }
        if (needRows <= 0) return BackshiftResult(0, 0, emptyList())

        // 每回推一行正文，腾出 bodyLineHeight 竖向空间；折成注文行位向上取整，
        // 避免半行余量被向下取整低估而少推正文行。
        val rowsPerBodyLine = ceil(bodyLineHeight / footArea.lineHeight).toInt().coerceAtLeast(1)
        val needBodyLines = ceil(needRows.toFloat() / rowsPerBodyLine).toInt()
        val rowsToPull = needBodyLines.coerceAtMost(bodyRowsOnPage)
        val freedNoteRows = rowsToPull * rowsPerBodyLine

        // 按注号序尽量留住：腾出行位内的注不再顺延，装不下的尾部作为残余交下一轮。
        var used = 0
        val residual = mutableListOf<NoteRef>()
        for (ref in spill) {
            val rows = noteMetrics.rowCountOf(ref)
            if (used + rows <= freedNoteRows) {
                used += rows
            } else {
                residual += ref
            }
        }

        return BackshiftResult(
            rowsToPull = rowsToPull,
            freedNoteRows = freedNoteRows,
            residualSpill = residual,
        )
    }
}
