package io.legado.app.core.host.searchhistory

import io.legado.app.core.host.searchhistory.HistoryEntry
import io.legado.app.core.host.searchhistory.HistoryEvent
import io.legado.app.core.host.searchhistory.HistoryHostState
import io.legado.app.core.host.searchhistory.HistoryMark
import io.legado.app.core.host.searchhistory.HistoryResult
import io.legado.app.core.host.searchhistory.HistoryStage
import io.legado.app.core.host.searchhistory.HistoryState
import io.legado.app.core.host.searchhistory.SearchHistoryHost
import io.legado.app.core.host.searchhistory.SearchHistoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchhistory 历史状态机纯 JVM 单测。
 *
 * 判据回源派单 W-409 包 A：归一去重、合并刷新、空词拒绝、超容量逐出、
 * 容量下限回落、降序 + 字典序兜底、四态显式、复位与幂等。断言按列表 / 计数
 * 全等比对，改坏即红，不做子串放宽。
 */
class SearchHistoryHostTest {

    private fun host(): SearchHistoryHost = SearchHistoryHost()

    private fun snapshotOf(result: HistoryResult): HistoryState = when (result.state) {
        is HistoryHostState.Ready -> result.state.snapshot
        is HistoryHostState.Degraded -> result.state.snapshot
        is HistoryHostState.Empty -> result.state.snapshot
        is HistoryHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    // 判据①：trim + 连续空白折叠 + 小写归一后入库。
    @Test
    fun `record normalizes trim collapse and lowercase`() {
        val h = host()
        h.accept(HistoryEvent.Record("  The   Wind  ", 1000L))
        val snap = snapshotOf(h.accept(HistoryEvent.Record("the wind", 1000L)))
        assertEquals(listOf("the wind"), snap.entries.map { it.keyword })
    }

    // 判据①：重复归一键合并，只刷新 usedAtMs、hits +1，计 merged。
    @Test
    fun `duplicate record merges refreshes time and increments hits`() {
        val h = host()
        h.accept(HistoryEvent.Record("Wind", 1000L))
        h.accept(HistoryEvent.Record("wind", 2000L))
        val result = h.accept(HistoryEvent.Record("  WIND  ", 3000L))
        val snap = snapshotOf(result)
        assertEquals(1, snap.entries.size)
        val entry = snap.entries.first()
        assertEquals("wind", entry.keyword)
        assertEquals(3000L, entry.usedAtMs)
        assertEquals(3, entry.hits)
        // 第 2、3 次归一化均命中已有词，各计一次 merged，共 2（首条新增不计）。
        assertEquals(2L, h.stats().merged)
    }

    // 判据②：空关键词被拒，快照不动，计 rejected。
    @Test
    fun `blank keyword is rejected and state unchanged`() {
        val h = host()
        h.accept(HistoryEvent.Record("book", 1000L))
        val before = snapshotOf(h.accept(HistoryEvent.Record("book", 1000L)))
        val result = h.accept(HistoryEvent.Record("   ", 2000L))
        assertEquals(HistoryMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        val after = snapshotOf(result)
        assertEquals(before.entries, after.entries)
        assertEquals(1L, h.stats().rejected)
    }

    // 判据③：超容量按 usedAtMs 最旧者逐出，计 evicted。
    @Test
    fun `over capacity evicts oldest entry`() {
        val h = host()
        h.accept(HistoryEvent.SetCapacity(5))
        h.accept(HistoryEvent.Record("a", 100L))
        h.accept(HistoryEvent.Record("b", 200L))
        h.accept(HistoryEvent.Record("c", 300L))
        h.accept(HistoryEvent.Record("d", 400L))
        h.accept(HistoryEvent.Record("e", 500L))
        val result = h.accept(HistoryEvent.Record("f", 600L))
        val snap = snapshotOf(result)
        assertEquals(5, snap.entries.size)
        assertFalse(snap.entries.any { it.keyword == "a" })
        assertEquals(1L, h.stats().evicted)
    }

    // 判据④：SetCapacity 小于 5 回落 5，计 invalid，落 Degraded。
    @Test
    fun `capacity below five falls back to five and degrades`() {
        val h = host()
        h.accept(HistoryEvent.Record("a", 100L))
        val result = h.accept(HistoryEvent.SetCapacity(2))
        val snap = snapshotOf(result)
        assertEquals(5, snap.capacity)
        assertEquals(1L, h.stats().invalid)
        assertTrue(result.state is HistoryHostState.Degraded)
    }

    // 判据④：SetCapacity 达到下限 5 正常通过。
    @Test
    fun `capacity five is accepted`() {
        val h = host()
        h.accept(HistoryEvent.Record("a", 100L))
        val result = h.accept(HistoryEvent.SetCapacity(5))
        assertEquals(HistoryMark.OK, result.mark)
        assertEquals(5, snapshotOf(result).capacity)
        assertEquals(0L, h.stats().invalid)
    }

    // 判据⑤：输出按 usedAtMs 降序；同时刻按 keyword 字典序升序。
    @Test
    fun `ordering newest first with lexical tie break`() {
        val h = host()
        h.accept(HistoryEvent.Record("gamma", 1000L))
        h.accept(HistoryEvent.Record("alpha", 3000L))
        h.accept(HistoryEvent.Record("beta", 2000L))
        h.accept(HistoryEvent.Record("zeta", 3000L))
        val snap = snapshotOf(h.accept(HistoryEvent.DataReady(emptyList())).let {
            h.accept(HistoryEvent.Record("alpha", 3000L))
            h.accept(HistoryEvent.Record("zeta", 3000L))
            h.accept(HistoryEvent.Record("beta", 2000L))
            h.accept(HistoryEvent.Record("gamma", 1000L))
        })
        assertEquals(listOf("alpha", "zeta", "beta", "gamma"), snap.entries.map { it.keyword })
    }

    // 判据⑤：同一时刻多条记录，字典序稳定确定。
    @Test
    fun `same timestamp resolves by keyword lexically`() {
        val h = host()
        h.accept(HistoryEvent.Record("c", 500L))
        h.accept(HistoryEvent.Record("a", 500L))
        h.accept(HistoryEvent.Record("b", 500L))
        val snap = snapshotOf(h.accept(HistoryEvent.DataReady(emptyList())).let {
            h.accept(HistoryEvent.Record("c", 500L))
            h.accept(HistoryEvent.Record("a", 500L))
            h.accept(HistoryEvent.Record("b", 500L))
        })
        assertEquals(listOf("a", "b", "c"), snap.entries.map { it.keyword })
    }

    // 判据②边界：移除不存在的词被拒，计 invalid + rejected。
    @Test
    fun `remove unknown keyword rejects and leaves snapshot`() {
        val h = host()
        h.accept(HistoryEvent.Record("book", 1000L))
        val result = h.accept(HistoryEvent.Remove("ghost"))
        assertEquals(HistoryMark.INVALID, result.mark)
        assertEquals(1L, h.stats().invalid)
        assertEquals(1L, h.stats().rejected)
        assertEquals(listOf("book"), snapshotOf(result).entries.map { it.keyword })
    }

    // 判据：移除存在词成功，快照同步更新。
    @Test
    fun `remove existing keyword drops it`() {
        val h = host()
        h.accept(HistoryEvent.Record("book", 1000L))
        h.accept(HistoryEvent.Record("poem", 2000L))
        val result = h.accept(HistoryEvent.Remove("BOOK"))
        assertEquals(HistoryMark.OK, result.mark)
        assertEquals(listOf("poem"), snapshotOf(result).entries.map { it.keyword })
    }

    // 判据：Clear 清空历史，容量保留。
    @Test
    fun `clear empties history but keeps capacity`() {
        val h = host()
        h.accept(HistoryEvent.SetCapacity(8))
        h.accept(HistoryEvent.Record("book", 1000L))
        val result = h.accept(HistoryEvent.Clear)
        assertTrue(result.state is HistoryHostState.Empty)
        assertTrue(snapshotOf(result).entries.isEmpty())
        assertEquals(8, snapshotOf(result).capacity)
    }

    // 判据：Reset 回到空历史与默认容量；累计统计不清零。
    @Test
    fun `reset restores empty history and keeps stats`() {
        val h = host()
        h.accept(HistoryEvent.Record("book", 1000L))
        h.accept(HistoryEvent.Remove("book"))
        h.accept(HistoryEvent.Remove("ghost"))
        h.accept(HistoryEvent.Reset)
        val result = h.accept(HistoryEvent.Record("x", 1L))
        assertTrue(result.state is HistoryHostState.Ready)
        assertEquals(20, snapshotOf(result).capacity)
        assertTrue(h.stats().events >= 4)
        assertEquals(1L, h.stats().invalid)
    }

    // 判据①：DataReady 同归一化键去重，保留较晚时刻与累计 hits。
    @Test
    fun `data ready dedupes normalized keys`() {
        val h = host()
        val list = listOf(
            HistoryEntry("Book", 100L, 1),
            HistoryEntry("  book ", 300L, 2),
            HistoryEntry("BOOK", 200L, 3),
        )
        val snap = snapshotOf(h.accept(HistoryEvent.DataReady(list)))
        assertEquals(1, snap.entries.size)
        val entry = snap.entries.first()
        assertEquals("book", entry.keyword)
        assertEquals(300L, entry.usedAtMs)
        assertEquals(6, entry.hits)
    }

    // 判据⑥：初始态 Empty；干净数据进入 Ready；空 DataReady 仍 Empty。
    @Test
    fun `initial empty ready after data and empty data ready stay empty`() {
        val h = host()
        assertTrue(h.state() is HistoryHostState.Empty)
        h.accept(HistoryEvent.Record("book", 1000L))
        assertTrue(h.state() is HistoryHostState.Ready)
        val emptyReady = host()
        assertTrue(emptyReady.accept(HistoryEvent.DataReady(emptyList())).state is HistoryHostState.Empty)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(HistoryEvent.Record("book", 1000L))
        h.accept(HistoryEvent.Record("", 1000L))
        val stats: SearchHistoryStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "merged", "evicted", "invalid"),
            stats.snapshot().keys,
        )
        assertFalse(SearchHistoryStats.Empty === stats)
        assertEquals(0, SearchHistoryStats.Empty.snapshot()["merged"])
    }

    // 主路径：初始 stage 为 Empty，记录一条干净历史后 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready after record`() {
        val h = host()
        assertEquals(HistoryStage.Empty, h.stage())
        h.accept(HistoryEvent.Record("book", 1000L))
        assertEquals(HistoryStage.Ready, h.stage())
    }

    // 边界：同时刻超容量，按字典序最前者逐出。
    @Test
    fun `same timestamp evicts lexical first`() {
        val h = host()
        h.accept(HistoryEvent.SetCapacity(5))
        listOf("f", "e", "d", "c", "b", "a").forEach {
            h.accept(HistoryEvent.Record(it, 500L))
        }
        val snap = (h.state() as HistoryHostState.Ready).snapshot
        assertEquals(5, snap.entries.size)
        assertFalse(snap.entries.any { it.keyword == "a" })
    }
}
