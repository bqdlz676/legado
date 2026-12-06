package io.legado.app.core.reading.page.pos

/**
 * 锚点按当前章表修复：章被删夹末章、下标越界夹章尾 / 末页、未知字段置 0。
 *
 * 〔修复口径〕
 * - 空目录：整锚回落书首 `(0,0,0)`，不抛异常。
 * - 章号越界：负 → 0；超末章 → 末章下标（章被删夹末章）。
 * - 字符偏移：负 → 0；超本章长度 → 本章长度（半开口径夹章尾）；本章长度未知 → 0。
 * - 页号：负 → 0；超本章页数 → 末页下标；本章页数未知 → 0。
 * - 每次调整写一条 [Outcome.traces]，记原值 → 新值 + 原因；未调整的字段不写痕。
 *
 * @param chapterCount 当前目录章数；`≤0` 视为空目录。
 * @param chapterLengths 各章字符长度，下标与章号对齐；缺章按长度未知处理。
 * @param pageCounts 各章页数，下标与章号对齐；缺章按页数未知处理。
 */
object AnchorRepair {

    data class Outcome(val anchor: ReadAnchor, val traces: List<String>)

    fun repair(
        anchor: ReadAnchor,
        chapterCount: Int,
        chapterLengths: List<Int>,
        pageCounts: List<Int>,
    ): Outcome {
        val traces = mutableListOf<String>()

        if (chapterCount <= 0) {
            traces.add("空目录回落书首：chapter=${anchor.chapterIndex} char=${anchor.charIndex} page=${anchor.pageIndex} → (0,0,0)")
            return Outcome(ReadAnchor(anchor.bookId, 0, 0, 0), traces)
        }

        var chapter = anchor.chapterIndex
        when {
            chapter < 0 -> {
                traces.add("chapterIndex $chapter → 0（未知字段置 0）")
                chapter = 0
            }
            chapter > chapterCount - 1 -> {
                traces.add("chapterIndex $chapter → ${chapterCount - 1}（章被删夹末章）")
                chapter = chapterCount - 1
            }
        }

        val length = chapterLengths.getOrNull(chapter)?.coerceAtLeast(0) ?: 0
        var charIndex = anchor.charIndex
        when {
            charIndex < 0 -> {
                traces.add("charIndex $charIndex → 0（未知字段置 0）")
                charIndex = 0
            }
            charIndex > length -> {
                traces.add("charIndex $charIndex → $length（夹章尾）")
                charIndex = length
            }
        }

        val pages = pageCounts.getOrNull(chapter)?.coerceAtLeast(0) ?: 0
        val lastPage = (pages - 1).coerceAtLeast(0)
        var pageIndex = anchor.pageIndex
        when {
            pageIndex < 0 -> {
                traces.add("pageIndex $pageIndex → 0（未知字段置 0）")
                pageIndex = 0
            }
            pages == 0 -> {
                if (pageIndex != 0) {
                    traces.add("pageIndex $pageIndex → 0（本章页数未知置 0）")
                    pageIndex = 0
                }
            }
            pageIndex > lastPage -> {
                traces.add("pageIndex $pageIndex → $lastPage（夹末页）")
                pageIndex = lastPage
            }
        }

        val repaired = anchor.copy(chapterIndex = chapter, charIndex = charIndex, pageIndex = pageIndex)
        return Outcome(repaired, traces)
    }
}
