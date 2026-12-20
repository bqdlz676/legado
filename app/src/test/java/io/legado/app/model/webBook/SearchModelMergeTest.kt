package io.legado.app.model.webBook

import io.legado.app.data.entities.SearchBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索归并纯 JVM 单测：分桶 / 去重键 / 排序 / 精度取舍与既有双重归并等价。
 *
 * 改坏会红在：同桶同名同作者未合并、跨桶被误并、桶序颠倒、精确模式丢掉其余桶新条目、
 * 桶内未按来源数降序。
 */
class SearchModelMergeTest {

    private val key = "春秋"

    private fun book(
        bookUrl: String,
        name: String,
        author: String,
        origin: String,
        kind: String? = null,
    ) = SearchBook(
        bookUrl = bookUrl,
        origin = origin,
        originName = "Source",
        name = name,
        author = author,
        kind = kind,
    )

    @Test
    fun `same bucket duplicate merges origins and keeps single entry`() {
        val existing = listOf(book("u1", "春秋", "孔子", "src-a"))
        val incoming = listOf(book("u2", "春秋", "孔子", "src-d"))

        val result = mergeSearchBooks(existing, incoming, precision = false, key = key)

        assertEquals(1, result.size)
        val merged = result.first()
        assertEquals(setOf("src-a", "src-d"), merged.origins)
        assertEquals("u1", merged.bookUrl)
    }

    @Test
    fun `bucket order equal tags contains other and new entries append`() {
        val existing = listOf(
            book("u1", "春秋", "孔子", "src-a"),
            book("u2", "春秋左传", "左丘明", "src-b"),
            book("u3", "史记", "司马迁", "src-c"),
        )
        val incoming = listOf(
            book("u4", "春秋公羊传", "公羊高", "src-e"),
            book("u5", "诗经", "佚名", "src-f"),
            book("u6", "杂记", "佚名", "src-g", kind = "春秋笔记"),
        )

        val result = mergeSearchBooks(existing, incoming, precision = false, key = key)

        // 拼接顺序：equal → tags → contains → other；新条目落到各自桶尾。
        assertEquals(
            listOf("u1", "u6", "u2", "u4", "u3", "u5"),
            result.map { it.bookUrl },
        )
    }

    @Test
    fun `precision mode drops other bucket from result for both existing and incoming`() {
        val existing = listOf(book("u1", "史记", "司马迁", "src-c"))
        val incoming = listOf(book("u2", "诗经", "佚名", "src-f"))

        val result = mergeSearchBooks(existing, incoming, precision = true, key = key)

        // 精确模式下 other 桶整体不并入结果（与既有实现同口径）：两条都无关键命中，返回空表。
        assertEquals(0, result.size)
    }

    @Test
    fun `cross bucket same name author is not merged`() {
        // 既有标签桶（kind 含键），新书同名同作者但无 kind → 含名桶；跨桶不合并，两条都保留。
        val existing = listOf(book("u1", "杂记", "甲", "src-a", kind = "春秋笔记"))
        val incoming = listOf(book("u2", "杂记", "甲", "src-b", kind = null))

        val result = mergeSearchBooks(existing, incoming, precision = false, key = key)

        assertEquals(2, result.size)
        assertTrue(result.none { it.origins.size > 1 })
    }

    @Test
    fun `bucket sorts by origin count descending`() {
        val existing = listOf(
            book("u1", "春秋", "孔子", "src-a"),
            book("u2", "春秋", "孟子", "src-b"),
        )
        // 第二条带入第二个来源，来源数升到 2，应排到桶首。
        val incoming = listOf(book("u3", "春秋", "孟子", "src-c"))

        val result = mergeSearchBooks(existing, incoming, precision = false, key = key)

        assertEquals(listOf("u2", "u1"), result.map { it.bookUrl })
        assertEquals(setOf("src-b", "src-c"), result.first().origins)
    }
}
