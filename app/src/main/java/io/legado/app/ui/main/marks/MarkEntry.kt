package io.legado.app.ui.main.marks

import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark

/**
 * 书摘筛选类型：全部 / 书签 / 划线。
 *
 * 〔口径〕书签表 `bookmarks` 与划线表 `highlights` 分两张表；本页统一在壳层合并，
 * 不改动两张表的 DAO / 实体 / 既有读写链。
 */
enum class MarkFilter {
    ALL,
    BOOKMARK,
    HIGHLIGHT,
}

/**
 * 统一书摘条目：两张表字段不同型，映射到同一展示 / 跳转 / 删除模型。
 *
 * 原始实体（[bookmark] / [highlight]）整引用保留，删除回写、跳转锚点都回源原表，
 * 不二次拷贝字段造成漂移；展示字段只读派生。
 */
sealed interface MarkEntry {

    /** 筛选类型：书签或划线。 */
    val type: MarkFilter

    /** 稳定键：类型 + 主键时间，两张表主键均为 `time`（毫秒戳），不跨表冲突。 */
    val key: String

    val bookName: String
    val bookAuthor: String
    val chapterName: String
    val chapterIndex: Int
    val chapterPos: Int
    /** 原文片段：书签 `bookmark.bookText` / 划线 `highlight.bookText`。 */
    val excerpt: String
    /** 批注：书签 `bookmark.content` / 划线 `highlight.note`。 */
    val note: String
    val time: Long

    /** 书签条目（`Bookmark` 原表回写）。 */
    data class BookmarkEntry(
        val bookmark: Bookmark,
    ) : MarkEntry {
        override val type: MarkFilter = MarkFilter.BOOKMARK
        override val key: String = "bookmark|${bookmark.time}"
        override val bookName: String = bookmark.bookName
        override val bookAuthor: String = bookmark.bookAuthor
        override val chapterName: String = bookmark.chapterName
        override val chapterIndex: Int = bookmark.chapterIndex
        override val chapterPos: Int = bookmark.chapterPos
        override val excerpt: String = bookmark.bookText
        override val note: String = bookmark.content
        override val time: Long = bookmark.time
    }

    /** 划线条目（`BookHighlight` 原表回写）。 */
    data class HighlightEntry(
        val highlight: BookHighlight,
    ) : MarkEntry {
        override val type: MarkFilter = MarkFilter.HIGHLIGHT
        override val key: String = "highlight|${highlight.time}"
        override val bookName: String = highlight.bookName
        override val bookAuthor: String = highlight.bookAuthor
        override val chapterName: String = highlight.chapterName
        override val chapterIndex: Int = highlight.chapterIndex
        override val chapterPos: Int = highlight.chapterPos
        override val excerpt: String = highlight.bookText
        override val note: String = highlight.note
        override val time: Long = highlight.time
    }
}
