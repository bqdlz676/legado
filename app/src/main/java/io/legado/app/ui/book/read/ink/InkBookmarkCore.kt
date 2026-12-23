package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.Bookmark

/**
 * 阅读壳「加书签」直达的纯裁决 / 装配逻辑（P2 单 1）。
 *
 * 只做判重、摘录截断与条目装配，不碰 DAO / 协程 / Toast；落库与反馈由宿主
 * [InkReadActivity] 收口。判重口径与 legacy 书签表同构：章内字符偏移，跨端兼容不破损。
 */
object InkBookmarkCore {

    /** 摘录截断上限（字符），与壳内高亮摘录口径一致。 */
    const val EXCERPT_MAX = 24

    /**
     * 判重：同书同章，章内偏移相差 ≤1 字视为同一处。
     * 为什么容 1 字：翻页 / 重排后偏移可能 ±1 漂移，邻字不算新书签；跨章或偏移 ≥2 字另落一条。
     */
    fun isSameSpot(oldChapterIndex: Int, oldChapterPos: Int, chapterIndex: Int, chapterPos: Int): Boolean =
        oldChapterIndex == chapterIndex &&
            kotlin.math.abs(oldChapterPos - chapterPos) <= 1

    /**
     * 摘录：剥除全部空白字符；超上限截前 [EXCERPT_MAX] 字并折「…」；空文本回落空串，不造假引文。
     */
    fun excerpt(raw: String?): String {
        val cleaned = raw?.filterNot { it.isWhitespace() }.orEmpty()
        return when {
            cleaned.length > EXCERPT_MAX -> cleaned.take(EXCERPT_MAX) + "…"
            else -> cleaned
        }
    }

    /**
     * 装配书签条目：bookName / bookAuthor 取现成 [Bookmark] 工厂口径，
     * chapterIndex / chapterPos / chapterName / bookText 由宿主当前页快照装填。
     */
    fun assemble(
        bookName: String,
        bookAuthor: String,
        chapterIndex: Int,
        chapterPos: Int,
        chapterName: String,
        excerpt: String,
    ): Bookmark = Bookmark(
        bookName = bookName,
        bookAuthor = bookAuthor,
        chapterIndex = chapterIndex,
        chapterPos = chapterPos,
        chapterName = chapterName,
        bookText = excerpt,
    )
}
