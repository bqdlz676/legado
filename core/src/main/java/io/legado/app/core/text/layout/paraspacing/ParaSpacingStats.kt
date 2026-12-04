package io.legado.app.core.text.layout.paraspacing

/**
 * 段距缩进层只读统计快照：段数、四类体裁段数、各收口标记次数、平均段距、平均缩进、最大缩进。
 *
 * 〔记账口径〕单条记录由一串归一结果 + 逐段段距回执 + 逐段缩进回执对齐而成；汇总只累加计数与
 * 像素量，均值按段数加权、最大缩进取峰值；空序列记 [Empty]，不除零。快照只读，不回写排版。
 *
 * @property paraCount 记录段数。
 * @property proseCount 散文段数。
 * @property verseCount 诗行段数。
 * @property listCount 列表段数。
 * @property headingCount 标题段数。
 * @property invalidCount 判非法的次数。
 * @property assumedCount 体裁按兜底归位的次数。
 * @property clampedCount 负段距钳到 0 的次数。
 * @property tooAiryCount 段距超上限压到上限的次数。
 * @property snappedCount 段距吸附回整行的次数。
 * @property firstOnlyCount 只缩首行的段数。
 * @property wholeParaCount 整段每行缩进的段数。
 * @property tooDeepCount 缩进超半行被压到半数的次数。
 * @property unifiedCount 段距被相邻取小归一的段数。
 * @property emptyCount 空输入次数。
 * @property headingExtraCount 标题后加空距的段数。
 * @property averageGapPx 平均段距（px）。
 * @property averageIndentPx 平均缩进（px）。
 * @property maxIndentPx 最大缩进（px）。
 */
data class ParaSpacingStats(
    val paraCount: Int,
    val proseCount: Int,
    val verseCount: Int,
    val listCount: Int,
    val headingCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val tooAiryCount: Int,
    val snappedCount: Int,
    val firstOnlyCount: Int,
    val wholeParaCount: Int,
    val tooDeepCount: Int,
    val unifiedCount: Int,
    val emptyCount: Int,
    val headingExtraCount: Int,
    val averageGapPx: Float,
    val averageIndentPx: Float,
    val maxIndentPx: Float,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ParaSpacingStats = ParaSpacingStats(
            paraCount = 0,
            proseCount = 0,
            verseCount = 0,
            listCount = 0,
            headingCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            tooAiryCount = 0,
            snappedCount = 0,
            firstOnlyCount = 0,
            wholeParaCount = 0,
            tooDeepCount = 0,
            unifiedCount = 0,
            emptyCount = 0,
            headingExtraCount = 0,
            averageGapPx = 0f,
            averageIndentPx = 0f,
            maxIndentPx = 0f,
        )

        /**
         * 单次快照。段距回执与缩进回执按段序对齐；缺件按已给件记账，不猜缺失段。
         *
         * @param unified 归一结果。
         * @param gaps 逐段段距回执。
         * @param indents 逐段缩进回执。
         */
        fun record(
            unified: UnifyResult,
            gaps: List<Gap>,
            indents: List<IndentResult>,
        ): ParaSpacingStats {
            val paras = unified.paras
            val gapSum = gaps.sumOf { it.pixels.toDouble() }.toFloat()
            val indentSum = indents.sumOf { it.pixels.toDouble() }.toFloat()
            return ParaSpacingStats(
                paraCount = paras.size,
                proseCount = paras.count { it.spec.kind == ParaKind.PROSE },
                verseCount = paras.count { it.spec.kind == ParaKind.VERSE },
                listCount = paras.count { it.spec.kind == ParaKind.LIST },
                headingCount = paras.count { it.spec.kind == ParaKind.HEADING },
                invalidCount = paras.count { it.spec.invalid },
                assumedCount = paras.count { it.spec.assumed },
                clampedCount = paras.count { it.spec.clamped },
                tooAiryCount = paras.count { it.spec.tooAiry },
                snappedCount = gaps.count { it.snapped },
                firstOnlyCount = indents.count { it.firstOnly },
                wholeParaCount = indents.count { it.wholePara },
                tooDeepCount = indents.count { it.tooDeep },
                unifiedCount = unified.unifiedCount,
                emptyCount = if (unified.empty) 1 else 0,
                headingExtraCount = unified.headingExtraCount,
                averageGapPx = if (gaps.isEmpty()) 0f else gapSum / gaps.size,
                averageIndentPx = if (indents.isEmpty()) 0f else indentSum / indents.size,
                maxIndentPx = indents.maxOfOrNull { it.pixels } ?: 0f,
            )
        }

        /** 汇总多条快照：计数累加，像素均值按段数加权，最大缩进取峰值。 */
        fun aggregate(records: List<ParaSpacingStats>): ParaSpacingStats {
            if (records.isEmpty()) return Empty
            val totalParas = records.sumOf { it.paraCount }
            val gapTotal = records.sumOf { it.averageGapPx * it.paraCount.toDouble() }
            val indentTotal = records.sumOf { it.averageIndentPx * it.paraCount.toDouble() }
            return ParaSpacingStats(
                paraCount = totalParas,
                proseCount = records.sumOf { it.proseCount },
                verseCount = records.sumOf { it.verseCount },
                listCount = records.sumOf { it.listCount },
                headingCount = records.sumOf { it.headingCount },
                invalidCount = records.sumOf { it.invalidCount },
                assumedCount = records.sumOf { it.assumedCount },
                clampedCount = records.sumOf { it.clampedCount },
                tooAiryCount = records.sumOf { it.tooAiryCount },
                snappedCount = records.sumOf { it.snappedCount },
                firstOnlyCount = records.sumOf { it.firstOnlyCount },
                wholeParaCount = records.sumOf { it.wholeParaCount },
                tooDeepCount = records.sumOf { it.tooDeepCount },
                unifiedCount = records.sumOf { it.unifiedCount },
                emptyCount = records.sumOf { it.emptyCount },
                headingExtraCount = records.sumOf { it.headingExtraCount },
                averageGapPx = if (totalParas == 0) 0f else (gapTotal / totalParas).toFloat(),
                averageIndentPx = if (totalParas == 0) 0f else (indentTotal / totalParas).toFloat(),
                maxIndentPx = records.maxOf { it.maxIndentPx },
            )
        }
    }
}
