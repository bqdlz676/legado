package io.legado.app.core.text.layout.dualline

import kotlin.math.min

/**
 * 注文在正文行上的分布器：每条正文行占几行小字、从哪一行开始溢出、是否续到下一正文行。
 *
 * 〔单列口径〕注文行数不超过一行正文可容的注行数时，只占一列，标 [FlowResult.single]；
 * 不强行撑成双列在右半行留空白块。
 *
 * 〔续接口径〕溢出到下一正文行的接续块，首行带可注入的续接标记；去掉标记后逐字还原原文。
 * 标记占宽与字形归渲染接线层，本层只负责带标记与去标记还原。
 */
object DualFlow {

    /** 默认续接标记：让读者看得出此块接的是上一条注。 */
    const val DEFAULT_CONTINUATION_MARKER: String = "（接上）"

    /**
     * 排布一条注文到正文行序列上。
     *
     * @param note 注文原文；原样保留，只在行界断开。
     * @param cell 注格规格；提供每行正文容注行数与单列每行字数。
     * @param bodyLines 本条注可用的正文行数；溢出段照常产出留痕，超额归高度联动层裁决。
     * @param continuationMarker 续接标记；注入空串则不带标记。
     */
    fun flow(
        note: String,
        cell: NoteCell,
        bodyLines: Int,
        continuationMarker: String = DEFAULT_CONTINUATION_MARKER,
    ): FlowResult {
        if (note.isBlank()) {
            return FlowResult(
                note = note,
                segments = emptyList(),
                continued = false,
                single = false,
                empty = true,
                marker = continuationMarker,
                overflowFromLine = -1,
            )
        }

        val perBodyLineRows = cell.linesPerBodyLine.coerceAtLeast(1)
        val rows = DualSplit.foldRows(note, cell.charsPerColumnLine)
        val chunks = chunk(rows, perBodyLineRows)

        val single = rows.size <= perBodyLineRows
        val segments = chunks.mapIndexed { idx, group ->
            val isContinued = idx > 0
            val marked = if (isContinued && continuationMarker.isNotEmpty() && group.isNotEmpty()) {
                listOf(continuationMarker + group.first()) + group.drop(1)
            } else {
                group
            }
            FlowSegment(bodyLineOrdinal = idx, rows = marked, continued = isContinued)
        }

        val overflowFromLine = segments.firstOrNull { it.continued }?.bodyLineOrdinal ?: -1
        return FlowResult(
            note = note,
            segments = segments,
            continued = segments.size > 1,
            single = single,
            empty = false,
            marker = continuationMarker,
            overflowFromLine = overflowFromLine,
        )
    }

    /** 按每行正文可容注行数切块；末块可不足一行，不补空行。 */
    private fun chunk(rows: List<String>, size: Int): List<List<String>> {
        val out = mutableListOf<List<String>>()
        var i = 0
        while (i < rows.size) {
            out += rows.subList(i, min(i + size, rows.size))
            i += size
        }
        return out
    }
}

/**
 * 一条注文在某条正文行上的落位段。
 *
 * @property bodyLineOrdinal 正文行序号（从 0 起）。
 * @property rows 本段注文行序列；接续块首行带续接标记。
 * @property continued 本段是否接续上一条注。
 */
data class FlowSegment(
    val bodyLineOrdinal: Int,
    val rows: List<String>,
    val continued: Boolean,
) {

    /** 本段占的注行数。 */
    val rowCount: Int get() = rows.size

    /** 去掉续接标记后的行文本；非接续段原样返回。 */
    fun plainRows(marker: String): List<String> = rows.map { row ->
        if (continued && marker.isNotEmpty() && row.startsWith(marker)) {
            row.substring(marker.length)
        } else {
            row
        }
    }
}

/**
 * 一条注文的跨行分布结果。
 *
 * @property note 原始注文。
 * @property segments 按正文行序的落位段序列。
 * @property continued 是否有段续到下一正文行。
 * @property single 注文短到只占一列，未撑双列。
 * @property empty 注文为空或纯空白。
 * @property marker 本批使用的续接标记。
 * @property overflowFromLine 首个接续段所在正文行序号；未溢出记 -1。
 */
data class FlowResult(
    val note: String,
    val segments: List<FlowSegment>,
    val continued: Boolean,
    val single: Boolean,
    val empty: Boolean,
    val marker: String,
    val overflowFromLine: Int,
) {

    /** 去掉全部续接标记后逐字拼回原文。 */
    fun restored(): String = segments.flatMap { it.plainRows(marker) }.joinToString("")
}
