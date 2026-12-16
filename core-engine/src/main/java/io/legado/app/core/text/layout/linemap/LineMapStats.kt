package io.legado.app.core.text.layout.linemap

/**
 * 行号定位统计快照：规模口径 + 九类标记次数 + 块行数分布。
 *
 * 〔口径〕计数只累加不回写落版裁决；空输入全零，均值不除零。折算块 = 行位由高度折算
 * 而来的块（图 / 注恒计，段 / 标题行数缺失回落折算也计）。本快照只读，供版式复盘。
 *
 * @property blockCount 块数。
 * @property totalLines 总行数。
 * @property pageCount 页数。
 * @property invalidCount 块非法次数 + 页容量非法留痕 1 次。
 * @property assumedCount 折算失败按 1 行兜底的块数。
 * @property emptyCount 空块列表留痕次数（0 / 1）。
 * @property overCapCount 块数超上限与页数超上限留痕次数之和。
 * @property clampedCount 反查行号 <1 被钳首行的次数。
 * @property overEndCount 反查行号超总行数被钳末行的次数。
 * @property atBlockStartCount 命中块首行的次数。
 * @property inBlockCount 落在图 / 注内部的次数。
 * @property singlePageCount 单页留痕次数（0 / 1）。
 * @property averageLinesPerBlock 平均每块行数。
 * @property maxLinesPerBlock 单块最大行数。
 * @property convertedBlockCount 被高度折算行位的块数。
 */
data class LineMapStats(
    val blockCount: Int,
    val totalLines: Int,
    val pageCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val emptyCount: Int,
    val overCapCount: Int,
    val clampedCount: Int,
    val overEndCount: Int,
    val atBlockStartCount: Int,
    val inBlockCount: Int,
    val singlePageCount: Int,
    val averageLinesPerBlock: Float,
    val maxLinesPerBlock: Int,
    val convertedBlockCount: Int,
) {

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无块」。 */
        val Empty: LineMapStats = LineMapStats(
            blockCount = 0, totalLines = 0, pageCount = 0,
            invalidCount = 0, assumedCount = 0, emptyCount = 0, overCapCount = 0,
            clampedCount = 0, overEndCount = 0, atBlockStartCount = 0, inBlockCount = 0,
            singlePageCount = 0, averageLinesPerBlock = 0f, maxLinesPerBlock = 0,
            convertedBlockCount = 0,
        )

        /**
         * 汇总一趟编排、分页与若干次反查的留痕。
         *
         * @param blocks 入参块表。
         * @param numbering 全局行号编排结果。
         * @param pageMap 分页结果。
         * @param anchors 本轮发生过的反查结果；无反查传空表。
         */
        fun summarize(
            blocks: List<Block>,
            numbering: Numbering,
            pageMap: PageMap,
            anchors: List<Anchor>,
        ): LineMapStats {
            if (blocks.isEmpty() && numbering.empty) return Empty

            val blockCount = blocks.size
            val average = if (blockCount == 0) 0f else numbering.totalLines.toFloat() / blockCount
            return LineMapStats(
                blockCount = blockCount,
                totalLines = numbering.totalLines,
                pageCount = pageMap.pages.size,
                invalidCount = blocks.count { it.invalid } + if (pageMap.invalid) 1 else 0,
                assumedCount = blocks.count { it.assumed },
                emptyCount = if (numbering.empty) 1 else 0,
                overCapCount = (if (numbering.overCap) 1 else 0) + if (pageMap.overCap) 1 else 0,
                clampedCount = anchors.count { it.clamped },
                overEndCount = anchors.count { it.overEnd },
                atBlockStartCount = anchors.count { it.atBlockStart },
                inBlockCount = anchors.count { it.inBlock },
                singlePageCount = if (pageMap.singlePage) 1 else 0,
                averageLinesPerBlock = average,
                maxLinesPerBlock = blocks.maxOfOrNull { it.lineCost } ?: 0,
                convertedBlockCount = blocks.count { it.converted },
            )
        }
    }
}
