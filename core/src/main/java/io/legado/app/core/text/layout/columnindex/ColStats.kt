package io.legado.app.core.text.layout.columnindex

/**
 * 列号定位统计快照：规模口径 + 七类标记次数 + 列数分布与被重排章数。
 *
 * 〔口径〕计数只累加不回写编排裁决；空输入全零，均值不除零。本快照只读，供版式复盘
 * 与页脚列号对账；标记口径与 [ColSpan] / [NumberingIndex] / [InColumn] / [Renum] 同系。
 *
 * @property chapterCount 章数。
 * @property totalCols 全书总列数。
 * @property invalidCount 非法章次数（章内列信息非法 + 重排后被跳过章）。
 * @property clampedCount 钳制留痕次数（章首行钳 1、列号钳首末列、起始章钳首末章之和）。
 * @property overflowCount 行数乘积超出 Int 上限的章数。
 * @property emptyCount 空章列表留痕次数（0 / 1）。
 * @property overCapCount 章数超上限留痕次数（0 / 1）。
 * @property shortLastCount 末列不满被标记的反查次数。
 * @property averageColsPerChapter 平均每章列数。
 * @property maxColsPerChapter 单章最大列数。
 * @property renumberedChapterCount 被重排（落入平移段）的章数。
 */
data class ColStats(
    val chapterCount: Int,
    val totalCols: Long,
    val invalidCount: Int,
    val clampedCount: Int,
    val overflowCount: Int,
    val emptyCount: Int,
    val overCapCount: Int,
    val shortLastCount: Int,
    val averageColsPerChapter: Float,
    val maxColsPerChapter: Int,
    val renumberedChapterCount: Int,
) {

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无章」。 */
        val Empty: ColStats = ColStats(
            chapterCount = 0, totalCols = 0L, invalidCount = 0, clampedCount = 0,
            overflowCount = 0, emptyCount = 0, overCapCount = 0, shortLastCount = 0,
            averageColsPerChapter = 0f, maxColsPerChapter = 0, renumberedChapterCount = 0,
        )

        /**
         * 汇总一趟章内落定、全书编号、若干次列内反查与可选的重排结果。
         *
         * @param cols 章内列信息表。
         * @param numbering 全书列号编排结果。
         * @param anchors 本轮发生过的列内反查结果；无反查传空表。
         * @param renum 本轮重排结果；未发生重排传 null。
         */
        fun summarize(
            cols: List<ColSpan>,
            numbering: NumberingIndex,
            anchors: List<InColumn>,
            renum: Renum? = null,
        ): ColStats {
            if (cols.isEmpty() && numbering.empty) return Empty

            val chapterCount = cols.size
            val average = if (chapterCount == 0) 0f else numbering.totalCols.toFloat() / chapterCount
            return ColStats(
                chapterCount = chapterCount,
                totalCols = numbering.totalCols,
                invalidCount = cols.count { it.invalid } + (renum?.invalidChapters ?: 0),
                clampedCount = cols.count { it.clamped } + anchors.count { it.clamped } +
                    if (renum?.clamped == true) 1 else 0,
                overflowCount = cols.count { it.overflow },
                emptyCount = if (numbering.empty) 1 else 0,
                overCapCount = if (numbering.overCap) 1 else 0,
                shortLastCount = anchors.count { it.shortLast },
                averageColsPerChapter = average,
                maxColsPerChapter = cols.maxOfOrNull { it.colCount } ?: 0,
                renumberedChapterCount = renum?.renumberedChapters ?: 0,
            )
        }
    }
}
