package io.legado.app.ui.main.search

import io.legado.app.core.host.searchhistory.HistoryEntry
import io.legado.app.core.host.searchhistory.HistoryMark
import io.legado.app.core.host.searchhistory.HistoryStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 历史 / 热门整理单测：归一化、去重、置顶、截断、单条删除、清空、空输入兜底；
 * 另经 [SearchHistoryBridge] 对 core 历史状态机做行为断言——合并 hits、空词拒绝、
 * 超容量逐出顺序、Remove/Clear 往返、固定时钟下降序排序。断言按列表 / 计数 / 状态枚举
 * 全等比对，改坏即红，不做子串放宽。
 */
class SearchHistoryTest {

    /** 可进退的测试时钟：绕开系统墙钟，时刻由用例固定 / 推进。 */
    private class ControllableClock(var millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis

        fun advance(delta: Long) {
            millis += delta
        }
    }

    // ───────────────────── 门面既有覆盖点（只增不减） ─────────────────────

    @Test
    fun `blank keyword normalizes to null and is not stored`() {
        assertNull(SearchHistory.normalizeKey(null))
        assertNull(SearchHistory.normalizeKey(""))
        assertNull(SearchHistory.normalizeKey("   "))
    }

    @Test
    fun `clean drops blanks dedupes and caps`() {
        val raw = listOf("左传", " 左传 ", "", "史记", "   ", "左传")
        assertEquals(listOf("左传", "史记"), SearchHistory.clean(raw))
    }

    @Test
    fun `clean honors limit`() {
        val raw = List(20) { "词$it" }
        assertEquals(12, SearchHistory.clean(raw).size)
        assertEquals(5, SearchHistory.clean(raw, limit = 5).size)
    }

    @Test
    fun `add prepends new keyword`() {
        val next = SearchHistory.add(listOf("史记", "春秋"), "左传")
        assertEquals(listOf("左传", "史记", "春秋"), next)
    }

    @Test
    fun `existing keyword moves to front on re-add`() {
        val next = SearchHistory.add(listOf("史记", "春秋", "左传"), "春秋")
        assertEquals(listOf("春秋", "史记", "左传"), next)
    }

    @Test
    fun `add trims and collapses whitespace`() {
        val next = SearchHistory.add(emptyList(), "  春秋   左传 ")
        assertEquals(listOf("春秋 左传"), next)
    }

    @Test
    fun `blank add leaves history unchanged`() {
        val history = listOf("史记")
        assertEquals(history, SearchHistory.add(history, "   "))
        assertEquals(history, SearchHistory.add(history, null))
    }

    @Test
    fun `add caps at limit`() {
        val history = List(12) { "旧$it" }
        val next = SearchHistory.add(history, "新词", limit = 12)
        assertEquals(12, next.size)
        assertEquals("新词", next.first())
    }

    @Test
    fun `remove single keyword by normalized match`() {
        val history = listOf("左传", "史记", "春秋")
        assertEquals(listOf("左传", "春秋"), SearchHistory.remove(history, " 史记 "))
    }

    @Test
    fun `remove unknown keyword leaves list unchanged`() {
        val history = listOf("左传", "史记")
        assertEquals(history, SearchHistory.remove(history, "春秋"))
    }

    @Test
    fun `clear returns empty list`() {
        assertEquals(emptyList<String>(), SearchHistory.clear())
    }

    @Test
    fun `hot dedupes trims and caps`() {
        val hot = listOf("左传", "", " 史记 ", "左传", "春秋")
        assertEquals(listOf("左传", "史记", "春秋"), SearchHistory.hot(hot))
    }

    @Test
    fun `hot handles null and empty input safely`() {
        assertEquals(emptyList<String>(), SearchHistory.hot(null))
        assertEquals(emptyList<String>(), SearchHistory.hot(emptyList()))
    }

    // ───────────────────── 经 Bridge 的 core 状态机行为断言 ─────────────────────

    @Test
    fun `record duplicate merges refreshes time and hits two`() {
        val clock = ControllableClock(1000L)
        val bridge = SearchHistoryBridge(clock)
        bridge.record("Wind")
        clock.millis = 2000L
        bridge.record("wind")

        val snapshot = bridge.snapshot()
        assertEquals(1, snapshot.size)
        val entry = snapshot.first()
        assertEquals("wind", entry.keyword)
        assertEquals(2000L, entry.usedAtMs)
        assertEquals(2, entry.hits)
        assertEquals(1L, bridge.stats().merged)
        assertEquals(HistoryStage.Ready, bridge.stage())
    }

    @Test
    fun `blank record rejected and state unchanged`() {
        val clock = ControllableClock(1000L)
        val bridge = SearchHistoryBridge(clock)
        bridge.record("book")
        val before = bridge.snapshot()

        clock.millis = 2000L
        val result = bridge.record("   ")

        assertEquals(HistoryMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertEquals(before, bridge.snapshot())
        assertEquals(1L, bridge.stats().rejected)
    }

    @Test
    fun `over capacity evicts oldest entry in order`() {
        val clock = ControllableClock(100L)
        val bridge = SearchHistoryBridge(clock)
        bridge.setCapacity(5)
        bridge.record("a")
        clock.millis = 200L
        bridge.record("b")
        clock.millis = 300L
        bridge.record("c")
        clock.millis = 400L
        bridge.record("d")
        clock.millis = 500L
        bridge.record("e")

        clock.millis = 600L
        val result = bridge.record("f")
        val snapshot = bridge.snapshot()

        assertEquals(5, snapshot.size)
        assertFalse(snapshot.any { it.keyword == "a" })
        assertEquals(listOf("f", "e", "d", "c", "b"), snapshot.map { it.keyword })
        assertEquals(1L, bridge.stats().evicted)
        assertEquals(HistoryMark.OK, result.mark)
    }

    @Test
    fun `remove and clear history round trip`() {
        val clock = ControllableClock(1000L)
        val bridge = SearchHistoryBridge(clock)
        bridge.record("book")
        clock.millis = 2000L
        bridge.record("poem")

        val removed = bridge.remove("BOOK")
        assertEquals(HistoryMark.OK, removed.mark)
        assertEquals(listOf("poem"), bridge.snapshot().map { it.keyword })

        val cleared = bridge.clear()
        assertEquals(HistoryMark.OK, cleared.mark)
        assertTrue(bridge.snapshot().isEmpty())
        assertEquals(HistoryStage.Empty, bridge.stage())
    }

    @Test
    fun `fixed clock orders newest first by usedAtMs desc`() {
        val clock = ControllableClock(1000L)
        val bridge = SearchHistoryBridge(clock)
        bridge.record("gamma")
        clock.millis = 3000L
        bridge.record("alpha")
        clock.millis = 2000L
        bridge.record("beta")
        clock.millis = 3000L
        bridge.record("zeta")

        assertEquals(
            listOf("alpha", "zeta", "beta", "gamma"),
            bridge.snapshot().map { it.keyword },
        )
    }

    @Test
    fun `data ready dedupes normalized keys`() {
        val clock = ControllableClock(0L)
        val bridge = SearchHistoryBridge(clock)
        bridge.dataReady(
            listOf(
                HistoryEntry("Book", 100L, 1),
                HistoryEntry("  book ", 300L, 2),
                HistoryEntry("BOOK", 200L, 3),
            ),
        )

        val snapshot = bridge.snapshot()
        assertEquals(1, snapshot.size)
        val entry = snapshot.first()
        assertEquals("book", entry.keyword)
        assertEquals(300L, entry.usedAtMs)
        assertEquals(6, entry.hits)
    }
}
