package io.legado.app.core.host.shelfact

import io.legado.app.core.host.shelfact.ActMark
import io.legado.app.core.host.shelfact.ActStage
import io.legado.app.core.host.shelfact.ShelfAction
import io.legado.app.core.host.shelfact.ShelfActBook
import io.legado.app.core.host.shelfact.ShelfactEvent
import io.legado.app.core.host.shelfact.ShelfactHost
import io.legado.app.core.host.shelfact.ShelfactStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架操作可用性单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfactHostTest {

    private fun host() = ShelfactHost()

    private fun gate(h: ShelfactHost, action: ShelfAction) =
        h.state.gates.first { it.action == action }

    @Test
    fun `initial state empty`() {
        val h = host()
        assertEquals(0, h.state.selectedCount)
        assertEquals(ActStage.Empty, h.stage)
    }

    @Test
    fun `single unread uncached book enables core actions`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 1,
        ))
        assertTrue(gate(h, ShelfAction.DELETE).enabled)
        assertTrue(gate(h, ShelfAction.MOVE).enabled)
        assertTrue(gate(h, ShelfAction.CACHE).enabled)
        assertFalse(gate(h, ShelfAction.UNCACHE).enabled)
        assertTrue(gate(h, ShelfAction.MARK_READ).enabled)
        assertEquals(ActStage.Ready, h.stage)
    }

    @Test
    fun `empty selection disables every action`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(books = emptyList(), selectedCount = 0))
        assertTrue(h.state.gates.all { !it.enabled })
        assertTrue(h.state.gates.all { it.reason == ShelfactHost.REASON_EMPTY_SELECTION })
        assertEquals(ActMark.EMPTY_SELECTION, h.lastMark)
        assertEquals(ActStage.Empty, h.stage)
        assertEquals(1, h.stats.emptySelectionCount)
    }

    @Test
    fun `all cached disables cache action`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = true, cached = true)),
            selectedCount = 1,
        ))
        assertFalse(gate(h, ShelfAction.CACHE).enabled)
        assertEquals(ShelfactHost.REASON_ALL_CACHED, gate(h, ShelfAction.CACHE).reason)
        assertTrue(gate(h, ShelfAction.UNCACHE).enabled)
        assertEquals(1, h.stats.allCachedCount)
        assertEquals(ActMark.ALL_CACHED, h.lastMark)
    }

    @Test
    fun `none cached disables uncache action`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 1,
        ))
        assertFalse(gate(h, ShelfAction.UNCACHE).enabled)
        assertEquals(ShelfactHost.REASON_NONE_CACHED, gate(h, ShelfAction.UNCACHE).reason)
        assertTrue(gate(h, ShelfAction.CACHE).enabled)
        assertEquals(1, h.stats.noneCachedCount)
        assertEquals(ActMark.NONE_CACHED, h.lastMark)
    }

    @Test
    fun `all read disables mark read action`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = true, cached = false)),
            selectedCount = 1,
        ))
        assertFalse(gate(h, ShelfAction.MARK_READ).enabled)
        assertEquals(ShelfactHost.REASON_ALL_READ, gate(h, ShelfAction.MARK_READ).reason)
        assertEquals(1, h.stats.allReadCount)
        assertEquals(ActMark.NONE_CACHED, h.lastMark)
    }

    @Test
    fun `mixed books evaluate each gate independently`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(
                ShelfActBook(read = true, cached = true),
                ShelfActBook(read = false, cached = false),
            ),
            selectedCount = 2,
        ))
        assertTrue(gate(h, ShelfAction.CACHE).enabled)
        assertTrue(gate(h, ShelfAction.UNCACHE).enabled)
        assertTrue(gate(h, ShelfAction.MARK_READ).enabled)
        assertEquals(ActStage.Ready, h.stage)
    }

    @Test
    fun `negative selected count invalid failed`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = -1,
        ))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ActMark.INVALID, h.lastMark)
        assertEquals(ActStage.Failed, h.stage)
    }

    @Test
    fun `selected count beyond books invalid failed`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 3,
        ))
        assertEquals(ActStage.Failed, h.stage)
    }

    @Test
    fun `delete and move enabled with one selected book`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = true, cached = true)),
            selectedCount = 1,
        ))
        assertTrue(gate(h, ShelfAction.DELETE).enabled)
        assertTrue(gate(h, ShelfAction.MOVE).enabled)
        assertEquals("", gate(h, ShelfAction.DELETE).reason)
    }

    @Test
    fun `mark read enabled when any unread among read`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(
                ShelfActBook(read = true, cached = true),
                ShelfActBook(read = false, cached = true),
            ),
            selectedCount = 2,
        ))
        assertTrue(gate(h, ShelfAction.MARK_READ).enabled)
    }

    @Test
    fun `reset restores empty selection`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 1,
        ))
        h.dispatch(ShelfactEvent.Reset)
        assertEquals(0, h.state.selectedCount)
        assertEquals(ActStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 1,
        ))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = ShelfactStats.Empty
        assertEquals(0, empty.eventTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    // 主路径：选中数量恰等于书目数属合法边界，不进 Failed。
    @Test
    fun `selected count equal book count is valid`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(
                ShelfActBook(read = false, cached = false),
                ShelfActBook(read = true, cached = true),
            ),
            selectedCount = 2,
        ))
        assertFalse(h.stage == ActStage.Failed)
        assertEquals(2, h.state.selectedCount)
    }

    // 边界：出现过非法数量落 Failed 后，后续合法选中仍粘连在 Failed。
    @Test
    fun `failed stage stays sticky after later valid selection`() {
        val h = host()
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = -1,
        ))
        h.dispatch(ShelfactEvent.SelectionReady(
            books = listOf(ShelfActBook(read = false, cached = false)),
            selectedCount = 1,
        ))
        assertEquals(ActStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }
}
