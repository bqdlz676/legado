package io.legado.app.core.host.card

import io.legado.app.core.host.card.CardHostContract.CardContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片列表 reducer 单测（纯 JVM，无 Android / Compose 依赖）。
 *
 * 覆盖口径：空态插入、追加顺序、同键冲突拒收、upsert 原位替换、删除命中 / 未命中、
 * 标题排序与并列键兜底、空列表与满列表边界、非法空白键拒收。断言针对真实列表与结果类别。
 */
class CardListReducerTest {

    private fun item(key: String, title: String = "标题$key") = CardListItem(
        key = key,
        content = CardContent(
            title = title,
            subtitle = "题注$key",
            badge = null,
            coverRef = null,
            metaLines = emptyList(),
        ),
    )

    @Test
    fun `insert into empty list adds first item`() {
        val result = CardListReducer.reduce(emptyList(), CardListAction.Insert(item("a")))
        assertEquals(CardListOutcome.ADDED, result.outcome)
        assertEquals(1, result.items.size)
        assertEquals("a", result.items.first().key)
        assertNull(result.conflictKey)
    }

    @Test
    fun `insert appends and keeps insertion order`() {
        var list: List<CardListItem> = emptyList()
        list = CardListReducer.reduce(list, CardListAction.Insert(item("a"))).items
        list = CardListReducer.reduce(list, CardListAction.Insert(item("b"))).items
        list = CardListReducer.reduce(list, CardListAction.Insert(item("c"))).items

        assertEquals(listOf("a", "b", "c"), list.map { it.key })
    }

    @Test
    fun `duplicate key is rejected and original content survives`() {
        val first = item("a", "旧标题")
        val duplicate = item("a", "新标题")
        var list = CardListReducer.reduce(emptyList(), CardListAction.Insert(first)).items

        val result = CardListReducer.reduce(list, CardListAction.Insert(duplicate))
        assertEquals(CardListOutcome.DUPLICATE_REJECTED, result.outcome)
        assertEquals("a", result.conflictKey)
        assertEquals(1, result.items.size)
        assertEquals("旧标题", result.items.first().content.title)
        assertFalse("拒收不就地改写原列表", result.items.first().content.title == "新标题")
    }

    @Test
    fun `upsert replaces existing item in original position`() {
        val list = listOf(item("a", "甲"), item("b", "乙"))
        val result = CardListReducer.reduce(list, CardListAction.Upsert(item("a", "甲改")))

        assertEquals(CardListOutcome.REPLACED, result.outcome)
        assertEquals(2, result.items.size)
        assertEquals("甲改", result.items[0].content.title)
        assertEquals("乙", result.items[1].content.title)
        assertEquals(listOf("a", "b"), result.items.map { it.key })
    }

    @Test
    fun `upsert missing key appends like insert`() {
        val list = listOf(item("a"))
        val result = CardListReducer.reduce(list, CardListAction.Upsert(item("b")))
        assertEquals(CardListOutcome.ADDED, result.outcome)
        assertEquals(listOf("a", "b"), result.items.map { it.key })
    }

    @Test
    fun `remove existing item reports removed and missing key is noop`() {
        val list = listOf(item("a"), item("b"), item("c"))

        val removed = CardListReducer.reduce(list, CardListAction.Remove("b"))
        assertEquals(CardListOutcome.REMOVED, removed.outcome)
        assertEquals(listOf("a", "c"), removed.items.map { it.key })

        val missing = CardListReducer.reduce(removed.items, CardListAction.Remove("z"))
        assertEquals(CardListOutcome.NOOP, missing.outcome)
        assertEquals(2, missing.items.size)
    }

    @Test
    fun `blank key is rejected on insert and remove`() {
        val insertNoop = CardListReducer.reduce(listOf(item("a")), CardListAction.Insert(item("  ")))
        assertEquals(CardListOutcome.NOOP, insertNoop.outcome)
        assertEquals(1, insertNoop.items.size)

        val removeNoop = CardListReducer.reduce(listOf(item("a")), CardListAction.Remove(""))
        assertEquals(CardListOutcome.NOOP, removeNoop.outcome)
        assertEquals(1, removeNoop.items.size)
    }

    @Test
    fun `sort by title orders and breaks tie by key`() {
        val list = listOf(
            item("c", "史记"),
            item("a", "汉书"),
            item("b", "史记"),
        )
        val sorted = CardListReducer.reduce(list, CardListAction.SortByTitle)
        assertEquals(CardListOutcome.SORTED, sorted.outcome)

        // UTF-16 代码单元序：「史」(U+53F2) 小于「汉」(U+6C49)，故「史记」两条在前、
        // 并列按键兜底 b 先于 c，最后是「汉书」。
        assertEquals(listOf("b", "c", "a"), sorted.items.map { it.key })
        assertEquals("史记", sorted.items[0].content.title)
    }

    @Test
    fun `sort by key is deterministic`() {
        val list = listOf(item("c"), item("a"), item("b"))
        val sorted = CardListReducer.reduce(list, CardListAction.SortByKey)
        assertEquals(listOf("a", "b", "c"), sorted.items.map { it.key })
    }

    @Test
    fun `empty list survives remove and sort boundaries`() {
        val removeEmpty = CardListReducer.reduce(emptyList(), CardListAction.Remove("none"))
        assertEquals(CardListOutcome.NOOP, removeEmpty.outcome)
        assertTrue(removeEmpty.items.isEmpty())

        val sortEmpty = CardListReducer.reduce(emptyList(), CardListAction.SortByTitle)
        assertEquals(CardListOutcome.SORTED, sortEmpty.outcome)
        assertTrue(sortEmpty.items.isEmpty())
    }

    @Test
    fun `full list inserts without duplicates and preserves size after sort`() {
        var list: List<CardListItem> = emptyList()
        repeat(50) { index ->
            val key = "book-$index"
            list = CardListReducer.reduce(list, CardListAction.Insert(item(key, "书$index"))).items
        }
        assertEquals(50, list.size)

        val sorted = CardListReducer.reduce(list, CardListAction.SortByKey)
        assertEquals(50, sorted.items.size)
        assertEquals(listOf("book-0", "book-1", "book-10", "book-11"), sorted.items.take(4).map { it.key })

        // 满列表逐键删空：删除链路在满态下不丢键、不重复。
        var drained = sorted.items
        repeat(50) { index ->
            drained = CardListReducer.reduce(drained, CardListAction.Remove("book-$index")).items
        }
        assertTrue(drained.isEmpty())
    }
}
