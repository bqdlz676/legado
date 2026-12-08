package io.legado.app.core.host.searchshelf

import io.legado.app.core.host.searchshelf.ShelfEvent
import io.legado.app.core.host.searchshelf.ShelfHit
import io.legado.app.core.host.searchshelf.ShelfHostState
import io.legado.app.core.host.searchshelf.ShelfMark
import io.legado.app.core.host.searchshelf.ShelfPlacement
import io.legado.app.core.host.searchshelf.ShelfState
import io.legado.app.core.host.searchshelf.SearchshelfHost
import io.legado.app.core.host.searchshelf.SearchshelfStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchshelf 归架坐标状态机纯 JVM 单测。
 *
 * 覆盖：行列整数除法取模、在架 / 待导入分流、重复入架保留首下标、布局缺失拦截、
 * 列数变更重算、清空 / 复位 / 统计对账。坐标断言到具体行列，改坏即红。
 */
class SearchshelfHostTest {

    private fun host(): SearchshelfHost = SearchshelfHost()

    private fun snap(result: io.legado.app.core.host.searchshelf.ShelfResult): ShelfState =
        when (result.state) {
            is ShelfHostState.Ready -> result.state.snapshot
            is ShelfHostState.Degraded -> result.state.snapshot
            is ShelfHostState.Empty -> result.state.snapshot
            is ShelfHostState.Failed -> result.state.snapshot
        }

    private fun place(id: String, title: String = "${id}-book"): ShelfPlacement =
        ShelfPlacement(id, title)

    private fun hit(id: String, title: String = ""): ShelfHit = ShelfHit(id, title)

    // 正例①：全部在架命中给行列坐标，落 Ready。
    @Test
    fun `all mounted hits carry row and col`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(
            ShelfEvent.Place(
                listOf(place("b0"), place("b1"), place("b2"), place("b3"), place("b4")),
            ),
        )
        val result = h.accept(ShelfEvent.Hit(listOf(hit("b0"), hit("b3"))))
        val state = snap(result)
        assertTrue(result.state is ShelfHostState.Ready)
        assertEquals(2, state.mountedCount)
        assertEquals(0, state.pendingCount)
        val first = state.assignments[0]
        assertEquals(0, first.row)
        assertEquals(0, first.col)
        val third = state.assignments[1]
        assertEquals(1, third.row)
        assertEquals(0, third.col)
    }

    // 正例②：混合命中落 Degraded，待导入条目给负坐标与导入标记。
    @Test
    fun `mixed hits degraded with negative coords and import flag`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("b0"), place("b1"))))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("b0"), hit("zz"))))
        assertTrue(result.state is ShelfHostState.Degraded)
        val pending = snap(result).assignments.first { !it.mounted }
        assertEquals(-1, pending.row)
        assertEquals(-1, pending.col)
        assertTrue(pending.needImport)
        assertFalse(pending.mounted)
        assertEquals(listOf("zz"), (result.state as ShelfHostState.Degraded).pendingIds)
    }

    // 边界③：下标除以列数得行、取模得列。
    @Test
    fun `row and col derived by division and modulo`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"), place("b"), place("c"), place("d"), place("e"))))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("e"))))
        val assign = snap(result).assignments.first()
        assertEquals(1, assign.row)
        assertEquals(1, assign.col)
    }

    // 边界④：未在架命中允许标题为空串。
    @Test
    fun `pending hit tolerates blank title`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("ghost", ""))))
        val pending = snap(result).assignments.first()
        assertEquals("", pending.title)
        assertTrue(pending.needImport)
    }

    // 非法⑤：列数非正被拦截，计 rejected。
    @Test
    fun `non positive columns rejected`() {
        val h = host()
        val result = h.accept(ShelfEvent.Layout(0))
        assertEquals(ShelfMark.INVALID, result.mark)
        assertEquals("columnsNonPositive", result.reasonCode)
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑥：未设布局先入架被拦截。
    @Test
    fun `place before layout rejected`() {
        val h = host()
        val result = h.accept(ShelfEvent.Place(listOf(place("a"))))
        assertEquals(ShelfMark.INVALID, result.mark)
        assertEquals("layoutMissing", result.reasonCode)
    }

    // 非法⑦：未设布局先对账命中被拦截。
    @Test
    fun `hit before layout rejected`() {
        val h = host()
        val result = h.accept(ShelfEvent.Hit(listOf(hit("a"))))
        assertEquals(ShelfMark.INVALID, result.mark)
        assertEquals("layoutMissing", result.reasonCode)
    }

    // 边界⑧：重复 bookId 计重复，坐标保留首次下标。
    @Test
    fun `duplicate placement keeps first index`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("d0"), place("d0"))))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("d0"))))
        assertEquals(1L, h.stats().duplicatePlacements)
        val assign = snap(result).assignments.first()
        assertEquals(0, assign.row)
        assertEquals(0, assign.col)
    }

    // 边界⑨：空命中清单落 Empty。
    @Test
    fun `empty hits land empty`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        val result = h.accept(ShelfEvent.Hit(emptyList()))
        assertTrue(result.state is ShelfHostState.Empty)
        assertTrue(snap(result).assignments.isEmpty())
    }

    // 边界⑩：Clear 清空布局、清单与命中。
    @Test
    fun `clear empties layout and hits`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        h.accept(ShelfEvent.Hit(listOf(hit("a"))))
        val result = h.accept(ShelfEvent.Clear)
        val state = snap(result)
        assertEquals(0, state.columns)
        assertTrue(state.assignments.isEmpty())
    }

    // 边界⑪：Reset 回到初始空态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        h.accept(ShelfEvent.Hit(listOf(hit("a"))))
        h.accept(ShelfEvent.Reset)
        assertTrue(h.state() is ShelfHostState.Empty)
        assertTrue(h.stats().events >= 4)
        assertEquals(1L, h.stats().mounted)
    }

    // 正例⑫：全部待导入仍落 Degraded，不计 Ready。
    @Test
    fun `all pending degraded`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("x"), hit("y"))))
        assertTrue(result.state is ShelfHostState.Degraded)
        assertEquals(2, snap(result).pendingCount)
        assertEquals(0, snap(result).mountedCount)
    }

    // 边界⑬：列数变更后按新列数重算坐标。
    @Test
    fun `relayout recomputes coordinates`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"), place("b"), place("c"), place("d"))))
        h.accept(ShelfEvent.Hit(listOf(hit("d"))))
        h.accept(ShelfEvent.Layout(2))
        val result = h.accept(ShelfEvent.Hit(listOf(hit("d"))))
        val assign = snap(result).assignments.first()
        assertEquals(1, assign.row)
        assertEquals(1, assign.col)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        h.accept(ShelfEvent.Hit(listOf(hit("a"))))
        val stats: SearchshelfStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "mounted", "pendingImport", "duplicatePlacements"),
            stats.snapshot().keys,
        )
        assertFalse(SearchshelfStats.Empty === stats)
        assertEquals(0, SearchshelfStats.Empty.snapshot()["pendingImport"])
    }

    @Test
    fun `reset retains rejected duplicate pending counters`() {
        val h = host()
        h.accept(ShelfEvent.Layout(0))
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("d0"), place("d0"))))
        h.accept(ShelfEvent.Hit(listOf(hit("ghost"))))
        h.accept(ShelfEvent.Reset)
        assertTrue(h.state() is ShelfHostState.Empty)
        assertEquals(1L, h.stats().rejected)
        assertEquals(1L, h.stats().duplicatePlacements)
        assertEquals(1L, h.stats().pendingImport)
    }

    @Test
    fun `mixed batch tallies mounted and pending`() {
        val h = host()
        h.accept(ShelfEvent.Layout(3))
        h.accept(ShelfEvent.Place(listOf(place("a"), place("b"))))
        h.accept(ShelfEvent.Hit(listOf(hit("a"), hit("zz"))))
        val snap = h.stats().snapshot()
        assertEquals(3, snap["events"])
        assertEquals(1, snap["mounted"])
        assertEquals(1, snap["pendingImport"])
    }

    @Test
    fun `place before layout does not count mounted`() {
        val h = host()
        h.accept(ShelfEvent.Place(listOf(place("a"))))
        assertEquals(1L, h.stats().rejected)
        assertEquals(0L, h.stats().mounted)
    }

    @Test
    fun `negative columns rejected with reason code`() {
        val h = host()
        val result = h.accept(ShelfEvent.Layout(-2))
        assertEquals(ShelfMark.INVALID, result.mark)
        assertEquals("columnsNonPositive", result.reasonCode)
    }
}
