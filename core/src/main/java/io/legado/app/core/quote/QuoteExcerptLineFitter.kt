package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteExcerptLineState.DEFAULT_MAX_CHARS_PER_LINE
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.Fitted
import io.legado.app.core.quote.QuoteExcerptLineState.MAX_VISIBLE_LINES
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedCharCapNonPositive
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedEllipsisConflict
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedEmptyLines
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedLineCapOutOfRange
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedVisibleLinesNonPositive

/**
 * 摘录卡行数取舍纯函数：给定已折好的逐行文本、可见行数上限、可选单行字符上限与省略记号，
 * 产出 [Fitted]（保留行 / 记号落位 / 末行截断计数）或五类封闭拒绝分支。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参；无 Android、无协程、无 IO；
 * 状态模型与拒绝族见 [QuoteExcerptLineState]。
 *
 * 〔取舍口径〕
 * - 行序固定：保留行按输入原序取前 visibleLineCap 行，不重排、不并段、不补行；被省略的整行数
 *   = 总行数 − 保留行数。
 * - 行内截断：给定行宽额度时，超长行截到额度内并追加省略记号；切口不落在 UTF-16 代理对中间；
 *   截断计数记末保留行，其余行同口径处理。
 * - 记号落位：有整行被省略时，记号追加在最后一个保留行末位；该行已因行内截断带记号则不重复追加。
 * - 恰好占满：总行数 ≤ 上限且无行内截断、无记号，`exactFit = true`。
 * - 校验顺序固定：空文本 → 行数上限非正 → 行数上限超界 → 行宽额度非正 → 记号为空；首个失败即
 *   返回，同输入两次取舍走同一分支、结果确定且幂等。
 */
object QuoteExcerptLineFitter {

    /**
     * 取舍入口。
     *
     * @param lines 已折好的逐行文本；空列表走 [RejectedEmptyLines]
     * @param visibleLineCap 可见行数上限；≤ 0 走 [RejectedVisibleLinesNonPositive]，
     *   大于 [MAX_VISIBLE_LINES] 走 [RejectedLineCapOutOfRange]
     * @param maxCharsPerLine 单行字符上限（码元数）；传 null 不做行内截断；给定且 ≤ 0 走
     *   [RejectedCharCapNonPositive]，默认 [DEFAULT_MAX_CHARS_PER_LINE]
     * @param ellipsis 省略记号；空串走 [RejectedEllipsisConflict]，默认沿用
     *   [SHARE_ELLIPSIS]（`core/src/main/java/io/legado/app/core/quote/QuoteShareState.kt:72`）
     */
    fun fit(
        lines: List<String>,
        visibleLineCap: Int,
        maxCharsPerLine: Int? = DEFAULT_MAX_CHARS_PER_LINE,
        ellipsis: String = SHARE_ELLIPSIS,
    ): QuoteExcerptLineOutcome {
        if (lines.isEmpty()) {
            return RejectedEmptyLines("逐行文本为空列表，无行可取舍")
        }
        if (visibleLineCap <= 0) {
            return RejectedVisibleLinesNonPositive(
                "可见行数上限 $visibleLineCap 非正，可见行口径非法（须 > 0）",
                visibleLineCap,
            )
        }
        if (visibleLineCap > MAX_VISIBLE_LINES) {
            return RejectedLineCapOutOfRange(
                "可见行数上限 $visibleLineCap 超硬守卫 $MAX_VISIBLE_LINES，不在窗内静默截行",
                requested = visibleLineCap,
                limit = MAX_VISIBLE_LINES,
            )
        }
        if (maxCharsPerLine != null && maxCharsPerLine <= 0) {
            return RejectedCharCapNonPositive(
                "单行字符上限 $maxCharsPerLine 非正，行宽口径非法（须 > 0）",
                charCap = maxCharsPerLine,
            )
        }
        if (ellipsis.isEmpty()) {
            return RejectedEllipsisConflict("省略记号为空串，记号在可见行上无处落位")
        }

        val kept = lines.take(visibleLineCap)
        val omittedLineCount = lines.size - kept.size

        val fittedLines = ArrayList<String>(kept.size)
        var lastCut: QuoteExcerptLineCut = QuoteExcerptLineCut.None
        var anyCut = false
        var conflict: String? = null

        for ((index, line) in kept.withIndex()) {
            val outcome = fitLine(line, maxCharsPerLine, ellipsis)
            if (outcome == null) {
                conflict = "第 $index 行行宽额度 $maxCharsPerLine 放不下省略记号（记号 ${ellipsis.length} 码元）"
                break
            }
            fittedLines += outcome.fitted
            if (outcome.cut !is QuoteExcerptLineCut.None) anyCut = true
            if (index == kept.lastIndex) lastCut = outcome.cut
        }
        if (conflict != null) {
            return RejectedEllipsisConflict(conflict)
        }

        var placement: QuoteExcerptEllipsisPlacement = QuoteExcerptEllipsisPlacement.None
        if (omittedLineCount > 0) {
            val lastIndex = fittedLines.lastIndex
            val lastLine = fittedLines[lastIndex]
            val lastAlreadyMarked = lastCut is QuoteExcerptLineCut.Cut &&
                lastCut.ellipsisAppended
            if (!lastAlreadyMarked) {
                if (maxCharsPerLine != null &&
                    lastLine.length + ellipsis.length > maxCharsPerLine
                ) {
                    return RejectedEllipsisConflict(
                        "末行已占满行宽额度（${lastLine.length}/$maxCharsPerLine），省略记号无处落位",
                    )
                }
                fittedLines[lastIndex] = lastLine + ellipsis
            }
            placement = QuoteExcerptEllipsisPlacement.AppendedToKeptLine(
                lineIndex = lastIndex,
                omittedLinesAfter = omittedLineCount,
            )
        }

        val exactFit = omittedLineCount == 0 &&
            !anyCut &&
            placement is QuoteExcerptEllipsisPlacement.None

        return Fitted(
            QuoteExcerptLineFit(
                totalLines = lines.size,
                keptLines = fittedLines.toList(),
                keptCount = fittedLines.size,
                omittedLineCount = omittedLineCount,
                ellipsis = placement,
                lastLineCut = lastCut,
                exactFit = exactFit,
            ),
        )
    }

    /** 单行适配结果：成品行 + 截断计数；额度放不下记号时返回 null（交冲突拒绝态）。 */
    private data class LineOutcome(val fitted: String, val cut: QuoteExcerptLineCut)

    /** 单行行内适配：未超额度原样返回；超额度截到额度内并追加记号；额度放不下记号返回 null。 */
    private fun fitLine(
        line: String,
        charCap: Int?,
        ellipsis: String,
    ): LineOutcome? {
        if (charCap == null || line.length <= charCap) {
            return LineOutcome(line, QuoteExcerptLineCut.None)
        }
        val room = charCap - ellipsis.length
        if (room < 1) return null
        val retained = safeTake(line, room)
        val dropped = line.length - retained.length
        return LineOutcome(
            fitted = retained + ellipsis,
            cut = QuoteExcerptLineCut.Cut(
                retainedChars = retained.length,
                droppedChars = dropped,
                ellipsisAppended = true,
            ),
        )
    }

    /** 取前 [n] 个码元；末位若是低代理则回退一位，避免把代理对切成两半。 */
    private fun safeTake(source: String, n: Int): String {
        var count = n.coerceAtMost(source.length)
        if (count > 0 && source[count - 1].code in 0xDC00..0xDFFF) count -= 1
        return source.substring(0, count)
    }
}
