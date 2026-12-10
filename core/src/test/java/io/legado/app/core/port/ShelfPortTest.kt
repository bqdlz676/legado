package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfPort] 契约单测（FU-209，纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住宿主快照字段口径、稳定排序同值按加入时间兜底的契约；
 * 不锁生产实现。断言分组：正常 5 / 边界 5 / 单位与参数顺序 5。
 */
class ShelfPortTest {

    /** 内存桩：宿主快照可读写，每次回读克隆书目列表避免外泄内部数组。 */
    private class FakeShelfPort : ShelfPort {
        var state: ShelfHostState = ShelfHostState(emptyList(), ShelfSort.ADDED_ASC, ShelfFilter.ALL)
        var calls = 0

        override fun hostState(): ShelfHostState {
            calls += 1
            return state.copy(books = state.books.toList())
        }
    }

    private fun ref(id: String, title: String, author: String, addedAt: Long) =
        ShelfBookRef(id = id, title = title, author = author, addedAt = addedAt)

    // ---- 正常口径 ----

    @Test
    fun `host state replays books sort filter verbatim`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(
            books = listOf(ref("a", "甲", "作者甲", 10)),
            sort = ShelfSort.TITLE_ASC,
            filter = ShelfFilter.UNREAD,
        )
        val out = port.hostState()
        assertEquals(ShelfSort.TITLE_ASC, out.sort)
        assertEquals(ShelfFilter.UNREAD, out.filter)
        assertEquals(1, out.books.size)
    }

    @Test
    fun `books order is preserved in snapshot`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(
            books = listOf(ref("a", "甲", "", 1), ref("b", "乙", "", 2)),
            sort = ShelfSort.ADDED_ASC,
            filter = ShelfFilter.ALL,
        )
        assertEquals(listOf("a", "b"), port.hostState().books.map { it.id })
    }

    @Test
    fun `sort enum rides on state not a bare string`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(emptyList(), ShelfSort.ADDED_DESC, ShelfFilter.ALL)
        assertEquals(ShelfSort.ADDED_DESC, port.hostState().sort)
    }

    @Test
    fun `filter enum rides on state not a bare string`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(emptyList(), ShelfSort.ADDED_ASC, ShelfFilter.FINISHED)
        assertEquals(ShelfFilter.FINISHED, port.hostState().filter)
    }

    @Test
    fun `ref fields id title author addedAt carried verbatim`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(
            books = listOf(ref("z", "庄子", "庄周", 99)),
            sort = ShelfSort.ADDED_ASC,
            filter = ShelfFilter.ALL,
        )
        val book = port.hostState().books.first()
        assertEquals("z", book.id)
        assertEquals("庄子", book.title)
        assertEquals("庄周", book.author)
        assertEquals(99, book.addedAt)
    }

    // ---- 边界口径 ----

    @Test
    fun `empty books yields empty host state`() {
        val port = FakeShelfPort()
        assertTrue(port.hostState().books.isEmpty())
    }

    @Test
    fun `blank title passes through unchanged`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(
            books = listOf(ref("blank", "", "", 5)),
            sort = ShelfSort.ADDED_ASC,
            filter = ShelfFilter.ALL,
        )
        assertEquals("", port.hostState().books.first().title)
    }

    @Test
    fun `repeated host state reads are deterministic`() {
        val port = FakeShelfPort()
        port.state = ShelfHostState(
            books = listOf(ref("d", "道德经", "老子", 7)),
            sort = ShelfSort.TITLE_DESC,
            filter = ShelfFilter.IN_PROGRESS,
        )
        assertEquals(port.hostState(), port.hostState())
    }

    @Test
    fun `snapshot books are a copy not the internal list`() {
        val internal = mutableListOf(ref("g", "古诗", "", 3))
        val port = FakeShelfPort()
        port.state = ShelfHostState(internal, ShelfSort.ADDED_ASC, ShelfFilter.ALL)
        val snapshot = port.hostState()
        internal.add(ref("x", "后补", "", 4))
        assertEquals(1, snapshot.books.size)
    }

    @Test
    fun `stable sort keeps equal titles ordered by added time ascending`() {
        val older = ref("old", "同名", "", 100L)
        val newer = ref("new", "同名", "", 200L)
        val out = ShelfOrder.stableSort(listOf(newer, older), ShelfSort.TITLE_ASC)
        assertEquals(listOf("old", "new"), out.map { it.id })
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `host state takes no arguments`() {
        val port = FakeShelfPort()
        port.hostState()
        // 契约：零参方法，不存在数据库句柄 / 分组 id 等平台形参。
        assertEquals(1, port.calls)
    }

    @Test
    fun `host state constructor field order books sort filter`() {
        val state = ShelfHostState(emptyList(), ShelfSort.ADDED_ASC, ShelfFilter.ALL)
        assertEquals(emptyList<ShelfBookRef>(), state.books)
        assertEquals(ShelfSort.ADDED_ASC, state.sort)
        assertEquals(ShelfFilter.ALL, state.filter)
    }

    @Test
    fun `ref constructor field order id title author addedAt`() {
        val book = ShelfBookRef("lunyu", "论语", "孔子弟子", 42L)
        assertEquals("lunyu", book.id)
        assertEquals("论语", book.title)
        assertEquals("孔子弟子", book.author)
        assertEquals(42L, book.addedAt)
    }

    @Test
    fun `stable sort tie breaks by addedAt then id`() {
        val first = ref("b", "同名", "", 10L)
        val second = ref("a", "同名", "", 10L)
        val out = ShelfOrder.stableSort(listOf(second, first), ShelfSort.TITLE_ASC)
        // 依主件 KDoc L90-91：addedAt 持平后再按 id 升序兜底；a 先于 b。
        assertEquals(listOf("a", "b"), out.map { it.id })
    }

    @Test
    fun `sort and filter enum declaration orders are frozen`() {
        assertEquals(
            listOf(ShelfSort.ADDED_ASC, ShelfSort.ADDED_DESC, ShelfSort.TITLE_ASC, ShelfSort.TITLE_DESC),
            ShelfSort.entries,
        )
        assertEquals(
            listOf(ShelfFilter.ALL, ShelfFilter.UNREAD, ShelfFilter.IN_PROGRESS, ShelfFilter.FINISHED),
            ShelfFilter.entries,
        )
    }
}
