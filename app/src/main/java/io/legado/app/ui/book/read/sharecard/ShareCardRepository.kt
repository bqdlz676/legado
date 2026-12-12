package io.legado.app.ui.book.read.sharecard

import io.legado.app.data.appDb
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark

/**
 * 真实书摘数据源：划线（`highlights`）+ 书签（`bookmarks`）DAO 交叉读取。
 *
 * 口径：
 *  - 书摘正文只取 DAO 落库的原文（划线 `bookText` / 书签 `bookText`，书签原文为空时取批注 `content`），
 *    不在本件编造示例文本；
 *  - 高亮按 `bookUrl` 精确匹配当前书；书签按书名 + 作者匹配（既有书签表口径，见 `BookmarkDao.getByBook`）；
 *  - 同书同章同文去重，划线优先于书签；空白正文条目丢弃；
 *  - DAO 为阻塞查询，调用方必须放在 `Dispatchers.IO`（批量导出链 / 预览半屏装配处收口）。
 */
object ShareCardRepository {

    /** 来源标注：划线。 */
    private const val SOURCE_HIGHLIGHT: String = "划线"

    /** 来源标注：书签。 */
    private const val SOURCE_BOOKMARK: String = "书签"

    /**
     * 取当前书的全部书摘候选。
     *
     * @param bookUrl 书籍 URL（高亮按 bookUrl 匹配）；空串则不读高亮表。
     * @param bookName 书名（书签匹配段）。
     * @param bookAuthor 作者（书签匹配段）。
     * @return 去重后的书摘候选序列；无划线 / 无书签时返回空表（由上层出确定空态）。
     */
    fun loadExcerpts(
        bookUrl: String,
        bookName: String,
        bookAuthor: String,
    ): List<ShareExcerpt> {
        val highlights = if (bookUrl.isNotBlank()) {
            appDb.bookHighlightDao.getByBook(bookUrl)
        } else {
            emptyList()
        }
        val bookmarks = appDb.bookmarkDao.getByBook(bookName, bookAuthor)

        val collected = ArrayList<ShareExcerpt>(highlights.size + bookmarks.size)
        highlights.forEach { collected += it.toExcerpt() ?: return@forEach }
        bookmarks.forEach { collected += it.toExcerpt() ?: return@forEach }

        // 同书同章同文只留首条（划线先入列，优先保留）。
        val seen = HashSet<String>()
        return collected.filter { excerpt ->
            seen.add(dedupeKey(excerpt.input.bookTitle, excerpt.input.chapterTitle, excerpt.input.excerpt))
        }
    }

    /** 划线实体 → 书摘候选；正文空白返回 null（调用方丢弃）。 */
    private fun BookHighlight.toExcerpt(): ShareExcerpt? {
        val excerpt = bookText.trim()
        if (excerpt.isEmpty()) return null
        val input = ShareCardInput(
            bookTitle = bookName.ifBlank { bookUrl.ifBlank { "未命名书籍" } },
            author = bookAuthor,
            chapterTitle = chapterName,
            excerpt = excerpt,
            progressText = chapterProgress(chapterIndex),
        )
        return ShareExcerpt(
            uid = "$SOURCE_HIGHLIGHT#$time",
            input = input,
            sourceLabel = SOURCE_HIGHLIGHT,
        )
    }

    /** 书签实体 → 书摘候选；原文为空时取批注，仍为空返回 null。 */
    private fun Bookmark.toExcerpt(): ShareExcerpt? {
        val excerpt = bookText.trim().ifBlank { content.trim() }
        if (excerpt.isEmpty()) return null
        val input = ShareCardInput(
            bookTitle = bookName.ifBlank { "未命名书籍" },
            author = bookAuthor,
            chapterTitle = chapterName,
            excerpt = excerpt,
            progressText = chapterProgress(chapterIndex),
        )
        return ShareExcerpt(
            uid = "$SOURCE_BOOKMARK#$time",
            input = input,
            sourceLabel = SOURCE_BOOKMARK,
        )
    }

    /** 章节脚注：章节序未知（负索引）回落空串，不在脚注印 0/0。 */
    private fun chapterProgress(chapterIndex: Int): String =
        if (chapterIndex >= 0) "第 ${chapterIndex + 1} 章" else ""

    private fun dedupeKey(bookTitle: String, chapterTitle: String, excerpt: String): String =
        "${bookTitle.trim()}|${chapterTitle.trim()}|${excerpt.trim()}"
}
