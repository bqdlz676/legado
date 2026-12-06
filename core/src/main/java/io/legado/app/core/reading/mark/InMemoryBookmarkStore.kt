package io.legado.app.core.reading.mark

import io.legado.app.core.reading.model.ReadingBookmark

/**
 * [BookmarkStore] 的纯内存实现：按 bookId 分组，进程内有效，不持久化。
 *
 * 去重口径：同一本书内以「章号 + 章内偏移」为键，再次写入同位置书签即覆盖旧条目；
 * 不同位置并存。查询返回按章号、偏移升序的不可变副本，外部修改不回写内部桶。
 * 本实现线程安全不在契约内；并发写入由上层加锁，避免在数据结构里埋隐式同步。
 */
class InMemoryBookmarkStore : BookmarkStore {

    /** bookId -> (位置键 -> 书签)；位置键格式 `章号:偏移`。 */
    private val byBook: MutableMap<String, MutableMap<String, ReadingBookmark>> = mutableMapOf()

    override fun list(bookId: String): List<ReadingBookmark> {
        val bucket = byBook[bookId] ?: return emptyList()
        return bucket.values.sortedWith(compareBy({ it.chapterIndex }, { it.charOffset }))
    }

    override fun add(bookId: String, b: ReadingBookmark) {
        val bucket = byBook.getOrPut(bookId) { mutableMapOf() }
        bucket[positionKey(b.chapterIndex, b.charOffset)] = b
    }

    override fun remove(bookId: String, id: String) {
        val bucket = byBook[bookId] ?: return
        bucket.entries.removeIf { it.value.id == id }
    }

    /** 位置键：章号与偏移拼合，避免两处书签共用一个裸前缀。 */
    private fun positionKey(chapterIndex: Int, charOffset: Int): String =
        "$chapterIndex:$charOffset"
}
