package io.legado.app.core.shelf.store

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 持久化端口与内存索引单测：锁定 id 去重覆盖、不可变副本、按组 / 关键词检索口径、
 * diff 三分类（新增 / 移除 / 真正字段变化）、rebuild 后旧批次失效。纯 JVM，org.junit。
 */
class ShelfStoreTest {

    private fun book(
        id: String,
        title: String = "书名",
        author: String = "作者",
        group: ShelfGroup = ShelfGroup.Reading,
        progress: Float = 0.5f,
        unread: Int = 1,
        lastReadAt: Long = 1000L,
        sizeBytes: Long = 100L,
        sourceId: String = "src",
    ) = ShelfBook(id, title, author, group, progress, unread, lastReadAt, sizeBytes, sourceId)

    @Test
    fun loadAllReturnsImmutableCopy() {
        val store = InMemoryShelfStore(listOf(book("a"), book("b")))
        val loaded = store.loadAll()
        assertTrue(loaded.size == 2)
        // 改动返回的列表不影响内部状态：再次读取仍是两件。
        loaded.toMutableList().removeAt(0)
        assertEquals(2, store.loadAll().size)
    }

    @Test
    fun saveDedupesByIdLaterOverwrites() {
        val store = InMemoryShelfStore()
        store.save(listOf(book("a", progress = 0.2f), book("a", progress = 0.8f)))
        assertEquals(0.8f, store.loadAll().first().progress, 1e-9f)
    }

    @Test
    fun initialDedupesLaterOverwrites() {
        val store = InMemoryShelfStore(
            listOf(book("a", title = "旧"), book("a", title = "新")),
        )
        assertEquals("新", store.loadAll().first().title)
    }

    @Test
    fun byIdHit() {
        val index = ShelfIndex(listOf(book("a"), book("b")))
        assertEquals("b", index.byId("b")!!.id)
    }

    @Test
    fun byIdMissReturnsNull() {
        val index = ShelfIndex(listOf(book("a")))
        assertTrue(index.byId("missing") == null)
    }

    @Test
    fun byGroupReturnsOnlyMembers() {
        val index = ShelfIndex(
            listOf(
                book("a", group = ShelfGroup.Reading),
                book("b", group = ShelfGroup.Finished),
                book("c", group = ShelfGroup.Reading),
            ),
        )
        val reading = index.byGroup(ShelfGroup.Reading)
        assertEquals(2, reading.size)
        assertTrue(reading.all { it.group == ShelfGroup.Reading })
    }

    @Test
    fun byKeywordMatchesTitleCaseInsensitive() {
        val index = ShelfIndex(listOf(book("a", title = "红楼 梦", author = "曹雪芹")))
        assertEquals(1, index.byKeyword("  红 楼 ").size)
        assertEquals(1, index.byKeyword("梦").size)
    }

    @Test
    fun byKeywordMatchesAuthorTrimWhitespace() {
        val index = ShelfIndex(listOf(book("a", author = "  曹 雪芹 ")))
        assertEquals(1, index.byKeyword("雪芹").size)
    }

    @Test
    fun byKeywordMissReturnsEmpty() {
        val index = ShelfIndex(listOf(book("a", title = "西游", author = "吴承恩")))
        assertTrue(index.byKeyword("红楼").isEmpty())
    }

    @Test
    fun diffAddedIds() {
        val old = listOf(book("a"))
        val new = listOf(book("a"), book("b"), book("c"))
        val diff = diff(old, new)
        assertEquals(listOf("b", "c"), diff.added)
        assertTrue(diff.removed.isEmpty())
        assertTrue(diff.updated.isEmpty())
    }

    @Test
    fun diffRemovedIds() {
        val old = listOf(book("a"), book("b"), book("c"))
        val new = listOf(book("a"))
        val diff = diff(old, new)
        assertEquals(listOf("b", "c"), diff.removed)
        assertTrue(diff.added.isEmpty())
        assertTrue(diff.updated.isEmpty())
    }

    @Test
    fun diffUpdatedWhenFieldChanged() {
        val old = listOf(book("a", progress = 0.2f))
        val new = listOf(book("a", progress = 0.9f))
        val diff = diff(old, new)
        assertEquals(listOf("a"), diff.updated)
        assertTrue(diff.added.isEmpty())
        assertTrue(diff.removed.isEmpty())
    }

    @Test
    fun diffUnchangedBookNotUpdated() {
        val old = listOf(book("a", progress = 0.2f))
        val new = listOf(book("a", progress = 0.2f))
        val diff = diff(old, new)
        assertTrue(diff.updated.isEmpty())
    }

    @Test
    fun rebuildInvalidatesOldIndex() {
        val index = ShelfIndex(listOf(book("old")))
        index.rebuild(listOf(book("new")))
        assertTrue(index.byId("old") == null)
        assertEquals("new", index.byId("new")!!.id)
    }

    @Test
    fun diffEmptyInputs() {
        val diff = diff(emptyList(), emptyList())
        assertTrue(diff.added.isEmpty())
        assertTrue(diff.removed.isEmpty())
        assertTrue(diff.updated.isEmpty())
    }
}
