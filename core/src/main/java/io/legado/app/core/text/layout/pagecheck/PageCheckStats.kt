package io.legado.app.core.text.layout.pagecheck

/**
 * 一页喂给体检器的全部成品件：页面盒 + 几何行 + 段落行。
 *
 * 段落行可缺省（不查孤行时给空表）；几何行空表由 [Dup] 记空页。
 */
data class PageInput(
    val box: PageBox,
    val lines: List<LineBox>,
    val paras: List<ParaLine> = emptyList(),
)

/**
 * 一趟体检的只读快照：各标记次数、两向最大越界量、问题页数。
 *
 * 计数口径与输入严格对账：[invalidCount] 含脏页盒与脏行盒；[lineCount] 只数有效页喂入的行；
 * 越界量取有效行的最大值，无越界记 0。快照只计数，不做裁决、不回改页面。
 */
data class PageCheckStats(
    val pageCount: Int,
    val lineCount: Int,
    val invalidCount: Int,
    val oversizeCount: Int,
    val clampedCount: Int,
    val overbottomCount: Int,
    val oversideCount: Int,
    val widowLineCount: Int,
    val orphanLineCount: Int,
    val splitParaCount: Int,
    val duplicateLineCount: Int,
    val gapLineCount: Int,
    val emptyPageCount: Int,
    val maxBottomOverflow: Float,
    val maxRightOverflow: Float,
    val problemPageCount: Int,
)

/** 体检结果：快照 + 两类命中清单（孤行 / 重复缺失），供上层逐条回源重排。 */
data class PageCheckResult(
    val stats: PageCheckStats,
    val widows: List<WidowMark>,
    val dups: List<DupMark>,
)

/**
 * 成品页体检器：串起页面盒、行盒、孤行、重复缺失四件，汇总出只读快照。
 *
 * 跳过口径：页盒 [PageBox.invalid] 时整页跳过体检（脏输入不参与打分）；行盒 [LineBox.invalid]
 * 时该行跳过越界与孤行统计。本层只出标记与计数，重排裁决归上层。
 */
object PageCheck {

    /** @param pages 按页序喂入的成品件；页码即下标。 */
    fun run(pages: List<PageInput>): PageCheckResult {
        var pageCount = 0
        var lineCount = 0
        var invalidCount = 0
        var oversizeCount = 0
        var clampedCount = 0
        var overbottomCount = 0
        var oversideCount = 0
        var duplicateLineCount = 0
        var gapLineCount = 0
        var emptyPageCount = 0
        var maxBottomOverflow = 0f
        var maxRightOverflow = 0f
        val problemPages = HashSet<Int>()
        val allDups = ArrayList<DupMark>()
        val paraPages = ArrayList<List<ParaLine>>()

        for (input in pages) {
            val pageIndex = pageCount
            pageCount++
            val box = input.box

            if (box.invalid) {
                // 脏页整页跳过：不数行、不查孤行，只留 invalid 痕；oversize 另计一档。
                invalidCount++
                problemPages.add(pageIndex)
                if (box.oversize) oversizeCount++
                paraPages.add(emptyList())
                continue
            }

            val lines = input.lines
            lineCount += lines.size
            var pageDirty = false

            for (line in lines) {
                if (line.invalid) {
                    invalidCount++
                    pageDirty = true
                    continue
                }
                if (line.clamped) {
                    clampedCount++
                    pageDirty = true
                }
                val bottom = line.bottomOverflow(box.contentH)
                val right = line.rightOverflow(box.contentW)
                if (bottom > 0f) {
                    overbottomCount++
                    pageDirty = true
                }
                if (right > 0f) {
                    oversideCount++
                    pageDirty = true
                }
                if (bottom > maxBottomOverflow) maxBottomOverflow = bottom
                if (right > maxRightOverflow) maxRightOverflow = right
            }

            val dups = Dup.check(pageIndex, lines.map { it.lineIndex })
            allDups.addAll(dups)
            for (dup in dups) {
                when (dup.kind) {
                    DupKind.DUPLICATE_LINE -> {
                        duplicateLineCount++
                        pageDirty = true
                    }
                    DupKind.GAP_LINE -> {
                        gapLineCount++
                        pageDirty = true
                    }
                    DupKind.EMPTY_PAGE -> {
                        emptyPageCount++
                        pageDirty = true
                    }
                }
            }

            paraPages.add(input.paras)
            if (pageDirty) problemPages.add(pageIndex)
        }

        val widows = Widow.analyze(paraPages)
        for (widow in widows) problemPages.add(widow.pageIndex)

        var widowLineCount = 0
        var orphanLineCount = 0
        var splitParaCount = 0
        for (widow in widows) {
            when (widow.kind) {
                WidowKind.WIDOW_LINE -> widowLineCount++
                WidowKind.ORPHAN_LINE -> orphanLineCount++
                WidowKind.SPLIT_PARA -> splitParaCount++
            }
        }

        val stats = PageCheckStats(
            pageCount = pageCount,
            lineCount = lineCount,
            invalidCount = invalidCount,
            oversizeCount = oversizeCount,
            clampedCount = clampedCount,
            overbottomCount = overbottomCount,
            oversideCount = oversideCount,
            widowLineCount = widowLineCount,
            orphanLineCount = orphanLineCount,
            splitParaCount = splitParaCount,
            duplicateLineCount = duplicateLineCount,
            gapLineCount = gapLineCount,
            emptyPageCount = emptyPageCount,
            maxBottomOverflow = maxBottomOverflow,
            maxRightOverflow = maxRightOverflow,
            problemPageCount = problemPages.size,
        )
        return PageCheckResult(stats = stats, widows = widows, dups = allDups)
    }
}
