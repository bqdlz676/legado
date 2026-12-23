package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightAnchor
import io.legado.app.help.HighlightStyle

/**
 * 高亮落库 / 锚点 / 重叠合并纯 JVM 核心（无 Android View 依赖，可离线单测）。
 *
 * 搬迁口径对照旧面：
 *  - 章节锚点解析：`ReadBook.anchoredHighlightsOfChapter`（旧 `ReadBook.kt:569-608`）；
 *  - 文本改动后重定位：`HighlightAnchor.reanchor`（旧 `HighlightAnchor.kt:8-20`）；
 *  - 新建高亮对象构造：`ContentTextView.createHighlight`（旧 `ContentTextView.kt:1702-1740`）；
 *  - 同锚点去重复用：旧 `ContentTextView.kt:1725-1727`；
 *  - 样式重叠合并：`HighlightStyle.merge`（旧 `HighlightStyle.kt:146-170`；
 *    匹配层 `HighlightMatcher.kt:41-43`）；
 *  - 摘录 / 备注字数上限：旧 `HighlightNoteDialog.kt:234,238,247-248`。
 *
 * 本件不新建表；读写全部复用既有 [BookHighlight] 实体，持久化经控制器交
 * `ReadBook.addHighlight / updateHighlight / removeHighlight` 既有方法。
 */
object InkHighlightCore {

    /** 摘录字数上限（对齐旧 `HighlightNoteDialog.MAX_BOOK_TEXT_LENGTH` = 5000）。 */
    const val MAX_BOOK_TEXT_LENGTH = 5000

    /** 备注字数上限（对齐旧 `HighlightNoteDialog.MAX_NOTE_LENGTH` = 1000）。 */
    const val MAX_NOTE_LENGTH = 1000

    /** 一条已解析锚点的高亮：实体 + 章正文锚点（body 偏移，不含标题长度）。 */
    data class InkHighlightHit(
        val highlight: BookHighlight,
        val anchor: HighlightAnchor.Anchor,
    )

    /**
     * 解析本章高亮锚点。
     *
     * 旧口径（`ReadBook.kt:574-601`）：章未排版时直接按正文偏移折算；已排版时按
     * 摘录 `reanchor` 重定位，重定位失败的记录丢弃（旧 `HighlightAnchor.kt:11`）。
     *
     * @param highlights 本章高亮（调用方已按书 / 章过滤）。
     * @param bodyText 章正文（不含标题）；为空表示章未排版，走直接折算口径。
     * @param titleLength 当前排版标题长度；未知传 -1。
     */
    fun anchorHighlights(
        highlights: List<BookHighlight>,
        bodyText: String,
        titleLength: Int,
    ): List<InkHighlightHit> {
        if (bodyText.isEmpty()) {
            return highlights.map {
                InkHighlightHit(
                    it,
                    HighlightAnchor.Anchor(it.bodyStart(titleLength), it.bodyEnd(titleLength)),
                )
            }
        }
        return highlights.mapNotNull { highlight ->
            val anchor = HighlightAnchor.reanchor(
                bodyText,
                highlight.bodyStart(titleLength),
                highlight.bodyEnd(titleLength),
                highlight.bookText,
            ) ?: return@mapNotNull null
            InkHighlightHit(highlight, anchor)
        }
    }

    /**
     * 命中测试：取最后一条与偏移字位相交的高亮（旧 `highlightAt`，
     * `ContentTextView.kt:1763-1782`）。无命中返回 null。
     */
    fun hitAt(hits: List<InkHighlightHit>, offset: Int): BookHighlight? =
        hits.lastOrNull {
            offset >= it.anchor.start && offset < it.anchor.end
        }?.highlight

    /** 同锚点既有高亮：起终点正文偏移完全一致（旧去重口径，`ContentTextView.kt:1725-1727`）。 */
    fun existingAt(
        hits: List<InkHighlightHit>,
        bodyStart: Int,
        bodyEnd: Int,
    ): BookHighlight? =
        hits.lastOrNull { it.anchor.start == bodyStart && it.anchor.end == bodyEnd }?.highlight

    /**
     * 由选区草稿构造待落库高亮；校验不通过返回 null。
     *
     * 校验顺序对齐旧 `createHighlight`：
     *  1. 正文起终点 `bodyEnd > bodyStart`（旧 `ContentTextView.kt:1722`）；
     *  2. 摘录含可高亮文本（旧 `ContentTextView.kt:1724,1976`）；
     *  3. 标题长度已知（旧 `ContentTextView.kt:1712`）。
     * 跨章 / 标题行拒绝由控制器结合页章上下文裁决（旧 `ContentTextView.kt:1706,1709`）。
     *
     * 同锚点已存在时直接返回既有记录，不重复插入。
     */
    fun buildDraftHighlight(
        bookUrl: String,
        bookName: String,
        bookAuthor: String,
        chapterUrl: String,
        chapterIndex: Int,
        chapterName: String,
        draft: InkSelectionDraft,
        titleLength: Int,
        style: HighlightStyle,
        existing: List<InkHighlightHit>,
    ): BookHighlight? {
        val bodyStart = draft.start.offset
        val bodyEnd = draft.end.offset
        if (bodyEnd <= bodyStart) return null
        if (!draft.hasHighlightableText) return null
        if (titleLength < 0) return null
        existingAt(existing, bodyStart, bodyEnd)?.let { return it }
        val highlight = BookHighlight(
            bookUrl = bookUrl,
            chapterUrl = chapterUrl,
            bookName = bookName,
            bookAuthor = bookAuthor,
            chapterIndex = chapterIndex,
            chapterPos = bodyStart + titleLength,
            chapterPosEnd = bodyEnd + titleLength,
            layoutTitleLength = titleLength,
            chapterName = chapterName,
            bookText = draft.selectedText,
        )
        highlight.applyStyle(style)
        return highlight
    }

    /** 摘录 / 备注按上限截断（旧 `HighlightNoteDialog.clampLength`，UTF-16 code unit 口径）。 */
    fun clampNote(bookText: String, note: String): Pair<String, String> =
        clampLength(bookText, MAX_BOOK_TEXT_LENGTH) to clampLength(note, MAX_NOTE_LENGTH)

    /** 单字段截断：超长取前 `max` 字；上限非正视为空。 */
    fun clampLength(input: String, max: Int): String =
        when {
            max <= 0 -> ""
            input.length > max -> input.substring(0, max)
            else -> input
        }

    /** 同列多区间样式重叠合并：逐层 `HighlightStyle.merge`（旧 `HighlightMatcher.kt:42`）。 */
    fun mergeStyles(styles: List<HighlightStyle>): HighlightStyle =
        styles.fold(HighlightStyle()) { acc, style -> HighlightStyle.merge(acc, style) }

    /** 顶层色列非零取顶层色，否则回落样式内颜色（旧 `BookHighlight.resolvedColor`，`BookHighlight.kt:59`）。 */
    fun resolvedColor(highlight: BookHighlight, styleColor: Int): Int =
        highlight.resolvedColor(styleColor)
}
