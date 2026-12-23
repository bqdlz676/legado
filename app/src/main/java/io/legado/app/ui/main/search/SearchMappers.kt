package io.legado.app.ui.main.search

import io.legado.app.core.host.searchmerge.MergeEntry
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.SearchBook

/**
 * 落文 · 搜索结果映射与合并（实体 → UI 模型）
 *
 * 切片-13：纯文本列表，不配图；这里只做字段搬运与本地 / 远程去重合并，
 * 不碰网络、不做高亮（高亮归 [SearchHighlight]）。任何字段为空都安全兜底，不抛异常。
 */

/** 远程书源结果 → 搜索条目；标题 / id 为空时互兜底，禁止空 id 穿透。 */
fun SearchBook.toSearchItem(): SearchResultItem = SearchResultItem(
    id = bookUrl.ifBlank { "$name-$author" },
    title = name.ifBlank { bookUrl },
    author = author,
    snippet = intro?.trim().orEmpty(),
    field = SearchField.BOOK_TITLE,
    origin = origin,
    originName = originName,
    chapterCount = chapterWordCount,
    latestChapter = latestChapterTitle,
    updateTime = time,
    completeness = SourceCompareBuilder.completenessOf(this),
)

/** 本地书架结果 → 搜索条目；本地条目无书源键，速度排序 / 换源半屏按 origin 为空归集。 */
fun Book.toSearchItem(): SearchResultItem = SearchResultItem(
    id = bookUrl.ifBlank { "$name-$author" },
    title = name,
    author = author,
    snippet = intro?.trim().orEmpty(),
    field = SearchField.BOOK_TITLE,
)

/**
 * 本地书架 + 远程书源合并去重。
 *
 * 分组、正本优选（信息最全者，并列简介更长、来源字典序靠前）、副本计数、去重来源数规则
 * 收口在 core [SearchmergeHost]，经 [SearchMergeBridge] 事件转发；标题为空的脏数据不参与
 * 展示（core 归并条目不判标题空，该防御口径暂留壳层，见报告缺口节）。
 *
 * 元数据回挂：core 归并条目不携带书源键 / 章节字段，壳层按归并键保留原始条目快照，
 * 桥报告出序后按键回挂 origin / 章节 / 完整度等字段，供速度排序与换源半屏读取。
 */
object SearchMerger {

    fun merge(
        local: List<SearchResultItem>,
        remote: List<SearchResultItem>,
    ): List<SearchResultItem> {
        val byKey = HashMap<String, SearchResultItem>()
        (local + remote).forEach { item ->
            if (item.title.isBlank()) return@forEach
            byKey.putIfAbsent(dedupKey(item), item)
        }

        val bridge = SearchMergeBridge()
        val entries = (local.map { it.toMergeEntry("local") } +
            remote.map { it.toMergeEntry("remote") })
            .filter { it.title.isNotBlank() }
        bridge.dataReady(entries)
        bridge.compile()

        return bridge.report().books.mapNotNull { book -> byKey[book.bookId] }
    }

    private fun SearchResultItem.toMergeEntry(source: String): MergeEntry = MergeEntry(
        bookId = dedupKey(this),
        title = title,
        author = author,
        description = snippet.ifBlank { null },
        source = source,
    )

    private fun dedupKey(item: SearchResultItem): String =
        item.id.ifBlank { "${item.title}::${item.author}" }.trim().lowercase()
}
