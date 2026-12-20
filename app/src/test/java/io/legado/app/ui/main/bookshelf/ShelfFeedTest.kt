package io.legado.app.ui.main.bookshelf

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfFeed] 合并口径单测（纯 JVM，无 Android 依赖）。
 *
 * 覆盖：
 * 1. 顺序：root 在前、local 在后，两路各自原有顺序保留；
 * 2. 数量守恒：合并后条数 = root 条数 + local 条数；
 * 3. 不相交：root 与 local 的 bookUrl 互不相交，合并结果无重复 url；
 * 4. 空表 / 单边空：不抛异常，数量仍守恒；
 * 5. 无别名：返回新列表，改动入参不回灌结果。
 */
class ShelfFeedTest {

    private fun book(url: String, type: Int, name: String = url, durChapterTime: Long = System.currentTimeMillis()): Book =
        Book(bookUrl = url, name = name, type = type).apply {
            this.durChapterTime = durChapterTime
        }

    private val rootA = book("file:///root/a", BookType.text, "论语集注")
    private val rootB = book("file:///root/b", BookType.text, "诗经")
    private val localA = book("file:///local/a", BookType.text or BookType.local, "唐诗集释")
    private val localB = book("file:///local/b", BookType.text or BookType.local, "孟子")

    @Test
    fun `root entries precede local entries keeping input order`() {
        val merged = ShelfFeed.merge(listOf(rootA, rootB), listOf(localA, localB))
        // 顺序断言：root 两个在前、local 两个在后，与入参顺序一致
        assertEquals(listOf(rootA, rootB, localA, localB), merged)
        val rootIdx = merged.indexOf(rootA)
        val localIdx = merged.indexOf(localA)
        assertTrue(rootIdx >= 0)
        assertTrue(localIdx >= 0)
        assertTrue(rootIdx < localIdx)
    }

    @Test
    fun `size is conserved as root plus local`() {
        val merged = ShelfFeed.merge(listOf(rootA, rootB), listOf(localA, localB))
        assertEquals(2, listOf(rootA, rootB).size)
        assertEquals(2, listOf(localA, localB).size)
        assertEquals(2 + 2, merged.size)
    }

    @Test
    fun `root and local bookUrls are disjoint and result has no duplicate url`() {
        val rootUrls = listOf(rootA, rootB).map { it.bookUrl }.toSet()
        val localUrls = listOf(localA, localB).map { it.bookUrl }.toSet()
        assertTrue("root 与 local 的 bookUrl 不应相交", rootUrls.intersect(localUrls).isEmpty())

        val merged = ShelfFeed.merge(listOf(rootA, rootB), listOf(localA, localB))
        val urls = merged.map { it.bookUrl }
        assertEquals("合并结果不应出现重复 bookUrl", urls.size, urls.distinct().size)
    }

    @Test
    fun `empty or single-sided inputs do not throw and stay conserved`() {
        assertTrue(ShelfFeed.merge(emptyList(), emptyList()).isEmpty())
        assertEquals(listOf(rootA), ShelfFeed.merge(listOf(rootA), emptyList()))
        assertEquals(listOf(localA), ShelfFeed.merge(emptyList(), listOf(localA)))
    }

    @Test
    fun `result is a new list not aliasing inputs`() {
        val root = mutableListOf(rootA)
        val local = mutableListOf(localA)
        val merged = ShelfFeed.merge(root, local)
        root.add(rootB)
        local.add(localB)
        assertEquals(2, merged.size)
        assertFalse(merged.contains(rootB))
        assertFalse(merged.contains(localB))
    }

    @Test
    fun `mergeSorted interleaves two desc runs keeping global desc order`() {
        val root = listOf(
            book("file:///root/a", BookType.text, "甲", 300),
            book("file:///root/b", BookType.text, "乙", 100),
        )
        val local = listOf(
            book("file:///local/a", BookType.text or BookType.local, "丙", 200),
            book("file:///local/b", BookType.text or BookType.local, "丁", 0),
        )
        val merged = ShelfFeed.mergeSorted(root, local)
        assertEquals(listOf("甲", "丙", "乙", "丁"), merged.map { it.name })
    }

    @Test
    fun `mergeSorted keeps root ahead of local on equal timestamp`() {
        val root = listOf(book("file:///root/a", BookType.text, "根", 100))
        val local = listOf(book("file:///local/a", BookType.text or BookType.local, "本", 100))
        val merged = ShelfFeed.mergeSorted(root, local)
        assertEquals(listOf("根", "本"), merged.map { it.name })
    }

    @Test
    fun `mergeSorted empty or single-sided stays conserved`() {
        assertTrue(ShelfFeed.mergeSorted(emptyList(), emptyList()).isEmpty())
        assertEquals(listOf(rootA), ShelfFeed.mergeSorted(listOf(rootA), emptyList()))
        assertEquals(listOf(localA), ShelfFeed.mergeSorted(emptyList(), listOf(localA)))
    }

    @Test
    fun `mergeSorted result does not alias inputs`() {
        val root = mutableListOf(book("file:///root/a", BookType.text, "甲", 300))
        val local = mutableListOf(book("file:///local/a", BookType.text or BookType.local, "本", 100))
        val merged = ShelfFeed.mergeSorted(root, local)
        root.add(rootB)
        local.add(localB)
        assertEquals(2, merged.size)
    }
}
