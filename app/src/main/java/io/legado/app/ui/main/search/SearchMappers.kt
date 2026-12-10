package io.legado.app.ui.main.search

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
)

/** 本地书架结果 → 搜索条目。 */
fun Book.toSearchItem(): SearchResultItem = SearchResultItem(
    id = bookUrl.ifBlank { "$name-$author" },
    title = name,
    author = author,
    snippet = intro?.trim().orEmpty(),
    field = SearchField.BOOK_TITLE,
)

/**
 * 本地书架 + 远程书源合并去重：
 * - 同 id（或同名同作者）视为同一条，先出现者保留，本地书架条目前置；
 * - 标题为空的脏数据不参与展示；
 * - 入参为空安全回落空列表。纯 JVM 可单测。
 */
object SearchMerger {

    fun merge(
        local: List<SearchResultItem>,
        remote: List<SearchResultItem>,
    ): List<SearchResultItem> {
        // 双键去重：id 与「书名::作者」两把键都记。
        // 为什么不用单键：本地书架条目常无 bookUrl（键退化成书名::作者），书源条目一定有 bookUrl，
        // 单键时同一本书在两侧算两条，用户会在结果里看到重复卡片、删一本另一本还在。
        val seen = HashSet<String>()
        val out = ArrayList<SearchResultItem>()
        (local + remote).forEach { item ->
            if (item.title.isBlank()) return@forEach
            val keys = dedupKeys(item)
            if (keys.none { it in seen }) {
                seen.addAll(keys)
                out.add(item)
            }
        }
        return out
    }

    private fun dedupKeys(item: SearchResultItem): List<String> = buildList {
        val id = item.id.trim().lowercase()
        if (id.isNotEmpty()) add("id:$id")
        add("name:${item.title.trim().lowercase()}::${item.author.trim().lowercase()}")
    }
}
