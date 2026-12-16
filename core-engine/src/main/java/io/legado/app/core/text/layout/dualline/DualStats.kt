package io.legado.app.core.text.layout.dualline

/**
 * 双行小注统计：注条数、各类留痕计数、平均每行正文容注行数、双列与溢出注条数。
 * 纯计数器汇总，不复制行内容；供自检与上层看板对账。
 *
 * 〔口径〕invalid 同时记规格无效与列数非法两类（同一留痕类，不在看板拆两栏）；
 * continued 按接续段数计，overflow 按发生溢出的注条数计；空输入给全零，不抛空指针。
 *
 * @property noteCount 注条目数（空注也计入条目）。
 * @property invalidCount 规格无效 + 列数非法回落的批次数。
 * @property tooBigCount 小注字号超上限被钳的注格数。
 * @property raisedCount 容注行数被抬到 1 的注格数。
 * @property emptyCount 空注文条数。
 * @property unevenCount 两列高差超一行、重切均衡的注条数。
 * @property singleCount 只占一列的短注条数。
 * @property continuedCount 续到下一正文行的接续段总数。
 * @property overHeightCount 注高超正文块高的注条数。
 * @property exactCount 注文总高与正文块高恰好相等的注条数。
 * @property avgNoteLinesPerBodyLine 有效注格平均每行正文容注行数；无有效注格记 0。
 * @property twoColumnCount 双列落位的注条数。
 * @property overflowCount 发生跨行溢出的注条数。
 */
data class DualStats(
    val noteCount: Int,
    val invalidCount: Int,
    val tooBigCount: Int,
    val raisedCount: Int,
    val emptyCount: Int,
    val unevenCount: Int,
    val singleCount: Int,
    val continuedCount: Int,
    val overHeightCount: Int,
    val exactCount: Int,
    val avgNoteLinesPerBodyLine: Float,
    val twoColumnCount: Int,
    val overflowCount: Int,
) {

    companion object {

        /** 空统计：全零、均值记 0；空输入直返。 */
        val Empty: DualStats = DualStats(
            noteCount = 0,
            invalidCount = 0,
            tooBigCount = 0,
            raisedCount = 0,
            emptyCount = 0,
            unevenCount = 0,
            singleCount = 0,
            continuedCount = 0,
            overHeightCount = 0,
            exactCount = 0,
            avgNoteLinesPerBodyLine = 0f,
            twoColumnCount = 0,
            overflowCount = 0,
        )

        /**
         * 汇总一批注格、切块、分布与高度裁决结果；只读快照，不回写裁决。
         *
         * @param cells 本批注格规格序列。
         * @param splits 本批切块结果序列，与注条目一一对应。
         * @param flows 本批分布结果序列，与注条目一一对应。
         * @param fits 本批高度裁决结果序列。
         */
        fun summarize(
            cells: List<NoteCell>,
            splits: List<SplitResult>,
            flows: List<FlowResult>,
            fits: List<HeightFitResult>,
        ): DualStats {
            val validCells = cells.filterNot { it.invalid }
            val avg = if (validCells.isEmpty()) {
                0f
            } else {
                validCells.map { it.linesPerBodyLine.toFloat() }.average().toFloat()
            }

            return DualStats(
                noteCount = flows.size,
                invalidCount = cells.count { it.invalid } + splits.count { it.invalid },
                tooBigCount = cells.count { it.tooBig },
                raisedCount = cells.count { it.raised },
                emptyCount = splits.count { it.empty },
                unevenCount = splits.count { it.uneven },
                singleCount = flows.count { it.single },
                continuedCount = flows.sumOf { flow -> flow.segments.count { it.continued } },
                overHeightCount = fits.count { it.overHeight },
                exactCount = fits.count { it.exact },
                avgNoteLinesPerBodyLine = avg,
                twoColumnCount = splits.count { it.twoColumn },
                overflowCount = flows.count { it.continued },
            )
        }
    }
}
