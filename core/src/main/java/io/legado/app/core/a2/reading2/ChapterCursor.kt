package io.legado.app.core.a2.reading2

/**
 * 章节游标辅助件：在章节 / 页两个轴上做步进与归一化，是进度内核的第二支路门面。
 *
 * 为什么独立成件：[PageProgressMath] 回答「值换算成多少」，本件回答「光标往哪走、
 * 落在哪」；步进语义与换算口径分件，翻页手势改动不会牵动百分比公式。本件不持有
 * 会话状态，章节页数表由调用方注入。
 */
object ChapterCursor {

    /** 游标位置：章序 + 页序。 */
    data class Cursor(
        val chapterIndex: Int,
        val pageIndex: Int,
    )

    /** 游标回执三态。 */
    sealed interface CursorOutcome {

        /** 步进成功：落点在章内合法边界。 */
        data class Assumed(val cursor: Cursor) : CursorOutcome

        /** 越界被夹取到章首 / 章末，回执带落点与原因。 */
        data class Clamped(
            val cursor: Cursor,
            val reason: String,
        ) : CursorOutcome

        /** 请求非法：章节表空或章页数非正，兜底游标随回执返回。 */
        data class Invalid(
            val field: String,
            val rawValue: Int,
            val fallback: Cursor,
        ) : CursorOutcome
    }

    /** 全零兜底游标：非法请求出账时返回。 */
    private val FALLBACK = Cursor(0, 0)

    /**
     * 在单章内前后翻页；页序夹在 [0, size-1]，章页数非法回退 Invalid。
     */
    fun move(cursor: Cursor, delta: Int, chapterSize: Int): CursorOutcome {
        if (chapterSize <= 0) {
            return CursorOutcome.Invalid(
                field = "chapterSize",
                rawValue = chapterSize,
                fallback = FALLBACK,
            )
        }
        if (cursor.chapterIndex < 0) {
            return CursorOutcome.Invalid(
                field = "chapterIndex",
                rawValue = cursor.chapterIndex,
                fallback = FALLBACK,
            )
        }
        val targetPage = cursor.pageIndex + delta
        val clamped = targetPage.coerceIn(0, chapterSize - 1)
        return if (clamped != targetPage) {
            CursorOutcome.Clamped(Cursor(cursor.chapterIndex, clamped), reason = "page-edge")
        } else {
            CursorOutcome.Assumed(Cursor(cursor.chapterIndex, clamped))
        }
    }

    /**
     * 归一化：章序夹到章节表内，页序夹到该章边界；章节表空返回 Invalid。
     * 任一轴被夹过即标 Clamped，未被夹过才返回 Assumed。
     */
    fun normalize(chapterIndex: Int, pageIndex: Int, chapterSizes: List<Int>): CursorOutcome {
        if (chapterSizes.isEmpty()) {
            return CursorOutcome.Invalid(
                field = "chapterSizes",
                rawValue = chapterIndex,
                fallback = FALLBACK,
            )
        }
        val chapter = chapterIndex.coerceIn(0, chapterSizes.lastIndex)
        val size = chapterSizes[chapter]
        if (size <= 0) {
            return CursorOutcome.Invalid(
                field = "chapterSize",
                rawValue = size,
                fallback = FALLBACK,
            )
        }
        val page = pageIndex.coerceIn(0, size - 1)
        val normalized = Cursor(chapter, page)
        return if (chapter != chapterIndex || page != pageIndex) {
            CursorOutcome.Clamped(normalized, reason = "normalized")
        } else {
            CursorOutcome.Assumed(normalized)
        }
    }

    /**
     * 判断游标是否位于章末：下一页即进入下一章。
     * 章页数非正时返回 false，不把坏章当成章末。
     */
    fun isChapterEnd(cursor: Cursor, chapterSize: Int): Boolean {
        if (chapterSize <= 0) return false
        return cursor.pageIndex >= chapterSize - 1
    }

    /** 章节表总页数；空表返回 0，不抛异常。 */
    fun totalPages(chapterSizes: List<Int>): Int {
        if (chapterSizes.isEmpty()) return 0
        return chapterSizes.filter { it > 0 }.sum()
    }

    /**
     * 章内剩余可翻页数：章页数减当前页序；非法章页数返回 0，不出现负余量。
     */
    fun remainingPages(cursor: Cursor, chapterSize: Int): Int {
        if (chapterSize <= 0) return 0
        val left = chapterSize - cursor.pageIndex
        return if (left < 0) 0 else left
    }
}
