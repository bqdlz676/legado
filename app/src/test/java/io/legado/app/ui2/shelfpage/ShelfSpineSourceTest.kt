package io.legado.app.ui2.shelfpage

import io.legado.app.ui2.shelfpage.state.RawSpineEntry
import io.legado.app.ui2.shelfpage.state.ShelfSpineProducer
import io.legado.app.ui2.shelfpage.state.ShelfSpineSource
import io.legado.app.ui2.shelfpage.state.SourceBookRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 数据源 → [RawSpineEntry] 纯映射与宿主桥单测（纯 JVM，不引 Room / Compose）。
 * 断言口径：进度夹紧、身份键回落、未读收敛、种子稳定非负、桥接产出 Content 快照。
 */
class ShelfSpineSourceTest {

    private fun record(
        id: String = "url-1",
        title: String = "诗经",
        author: String = "佚名",
        durChapterIndex: Int = 5,
        totalChapterNum: Int = 10,
        unread: Int = 3,
    ) = SourceBookRecord(
        id = id,
        title = title,
        author = author,
        durChapterIndex = durChapterIndex,
        totalChapterNum = totalChapterNum,
        unread = unread,
    )

    @Test
    fun `entry maps fields and normalizes progress`() {
        val entry = ShelfSpineSource.entry(record())
        assertEquals("url-1", entry.id)
        assertEquals("诗经", entry.title)
        assertEquals("佚名", entry.author)
        assertEquals(0.6f, entry.progress, 1e-6f)
        assertEquals(3, entry.unread)
    }

    @Test
    fun `entry id falls back to title then author`() {
        val byTitle = ShelfSpineSource.entry(record(id = "  ", title = "楚辞", author = "屈原"))
        assertEquals("楚辞", byTitle.id)
        val byAuthor = ShelfSpineSource.entry(record(id = "", title = "", author = "司马迁"))
        assertEquals("司马迁", byAuthor.id)
    }

    @Test
    fun `entry negative unread converges to zero`() {
        val entry = ShelfSpineSource.entry(record(unread = -7))
        assertEquals(0, entry.unread)
    }

    @Test
    fun `progress zero total chapter returns zero`() {
        assertEquals(0f, ShelfSpineSource.progressOf(3, 0), 1e-6f)
    }

    @Test
    fun `progress beyond total clamps to one`() {
        assertEquals(1f, ShelfSpineSource.progressOf(12, 10), 1e-6f)
    }

    @Test
    fun `stable seed is deterministic and non negative`() {
        val a = ShelfSpineSource.stableSeed("url-1", "诗经")
        val b = ShelfSpineSource.stableSeed("url-1", "诗经")
        assertEquals(a, b)
        assertTrue(a >= 0L)
    }

    @Test
    fun `entries maps list preserving order`() {
        val records = listOf(record(title = "诗经"), record(id = "url-2", title = "楚辞"))
        val entries = ShelfSpineSource.entries(records)
        assertEquals(listOf("诗经", "楚辞"), entries.map { it.title })
    }

    @Test
    fun `producer bridge builds content ui state from raw entries`() {
        val raw: List<RawSpineEntry> = ShelfSpineSource.entries(
            listOf(record(title = "史记"), record(id = "url-2", title = "汉书")),
        )
        val state = ShelfSpineProducer.toUiState(raw)
        assertEquals(2, state.books.size)
        assertEquals(null, state.selectedId)
    }

    @Test
    fun `producer bridge empty list yields empty content`() {
        val state = ShelfSpineProducer.toUiState(emptyList())
        assertTrue(state.books.isEmpty())
        assertFalse(state.selectedId != null)
    }
}
