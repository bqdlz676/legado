package io.legado.app.core.text.layout.headmargin

/**
 * 书眉层只读统计快照：页数、九类收口标记次数、三态稳定性次数、平均 / 最大占列数、漂移页数。
 *
 * 〔记账口径〕单条记录由一条书眉带 + 一次题名裁取 + 一次列对齐 + 一次稳定性裁决而成；
 * 汇总只累加计数与占列，占列取均值与最大；空序列记 [Empty]，不除零。快照只读，不回写排版。
 *
 * @property pageCount 记录页数。
 * @property invalidCount 判非法的次数（书眉带或对齐任一非法）。
 * @property assumedCount 按兜底口径回落的次数（方位归位 / 占高回落）。
 * @property blankCount 空书眉次数。
 * @property volumeMissingCount 卷名缺省次数。
 * @property chapterMissingCount 章名缺省次数。
 * @property emptyCount 三层题名全空次数。
 * @property overflowCount 书眉越出版心被截断次数。
 * @property sameCount 同卷同页数。
 * @property driftCount 同卷漂移次数。
 * @property volumeSwitchCount 换卷切换次数。
 * @property averageOccupiedColumns 平均书眉占列数。
 * @property maxOccupiedColumns 最大书眉占列数。
 * @property driftPageCount 漂移页数：同卷题名变化的页数，供上层告警回源。
 */
data class HeadMarginStats(
    val pageCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val blankCount: Int,
    val volumeMissingCount: Int,
    val chapterMissingCount: Int,
    val emptyCount: Int,
    val overflowCount: Int,
    val sameCount: Int,
    val driftCount: Int,
    val volumeSwitchCount: Int,
    val averageOccupiedColumns: Float,
    val maxOccupiedColumns: Int,
    val driftPageCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HeadMarginStats = HeadMarginStats(
            pageCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            blankCount = 0,
            volumeMissingCount = 0,
            chapterMissingCount = 0,
            emptyCount = 0,
            overflowCount = 0,
            sameCount = 0,
            driftCount = 0,
            volumeSwitchCount = 0,
            averageOccupiedColumns = 0f,
            maxOccupiedColumns = 0,
            driftPageCount = 0,
        )

        /**
         * 单次快照。
         *
         * @param band 本次书眉带。
         * @param content 本次题名裁取结果。
         * @param align 本次列对齐结果。
         * @param stable 本次翻页稳定性裁决。
         */
        fun record(
            band: Band,
            content: Content,
            align: Align,
            stable: Stable,
        ): HeadMarginStats {
            val invalid = band.invalid || align.invalid
            val drift = stable.state == StableState.DRIFT
            val occupied = align.occupiedColumns
            return HeadMarginStats(
                pageCount = 1,
                invalidCount = if (invalid) 1 else 0,
                assumedCount = if (band.assumed) 1 else 0,
                blankCount = if (band.blank) 1 else 0,
                volumeMissingCount = if (content.volumeMissing) 1 else 0,
                chapterMissingCount = if (content.chapterMissing) 1 else 0,
                emptyCount = if (content.empty) 1 else 0,
                overflowCount = if (align.overflow) 1 else 0,
                sameCount = if (stable.state == StableState.SAME) 1 else 0,
                driftCount = if (drift) 1 else 0,
                volumeSwitchCount = if (stable.state == StableState.VOLUME_SWITCH) 1 else 0,
                averageOccupiedColumns = occupied.toFloat(),
                maxOccupiedColumns = occupied,
                driftPageCount = if (drift) 1 else 0,
            )
        }

        /** 汇总多条快照：计数累加，占列取均值与最大。 */
        fun aggregate(records: List<HeadMarginStats>): HeadMarginStats {
            if (records.isEmpty()) return Empty
            val n = records.size
            val sumOccupied = records.sumOf { it.averageOccupiedColumns.toDouble() }.toFloat()
            return HeadMarginStats(
                pageCount = n,
                invalidCount = records.sumOf { it.invalidCount },
                assumedCount = records.sumOf { it.assumedCount },
                blankCount = records.sumOf { it.blankCount },
                volumeMissingCount = records.sumOf { it.volumeMissingCount },
                chapterMissingCount = records.sumOf { it.chapterMissingCount },
                emptyCount = records.sumOf { it.emptyCount },
                overflowCount = records.sumOf { it.overflowCount },
                sameCount = records.sumOf { it.sameCount },
                driftCount = records.sumOf { it.driftCount },
                volumeSwitchCount = records.sumOf { it.volumeSwitchCount },
                averageOccupiedColumns = sumOccupied / n,
                maxOccupiedColumns = records.maxOf { it.maxOccupiedColumns },
                driftPageCount = records.sumOf { it.driftPageCount },
            )
        }
    }
}
