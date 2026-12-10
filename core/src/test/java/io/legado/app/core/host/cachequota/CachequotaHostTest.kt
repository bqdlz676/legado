package io.legado.app.core.host.cachequota

import io.legado.app.core.host.cachequota.CachequotaHost
import io.legado.app.core.host.cachequota.QuotaBook
import io.legado.app.core.host.cachequota.QuotaEvent
import io.legado.app.core.host.cachequota.QuotaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 配额切分状态机单测：断言均为具体值——改坏行为即变红。 */
class CachequotaHostTest {
    private fun host() = CachequotaHost()
    private fun book(id: String, size: Int, weight: Int) = QuotaBook(id, size, weight)

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(QuotaStage.Empty, h.stage)
        assertTrue(h.state.allocations.isEmpty())
    }

    @Test
    fun `equal weight books split total equally`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 1, 1000L))
        assertEquals(5, h.state.allocations["a"])
        assertEquals(5, h.state.allocations["b"])
        assertEquals(10, h.state.allocations.values.sum())
    }

    @Test
    fun `every book keeps at least the floor`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 1, 1000L))
        assertTrue((h.state.allocations["a"] ?: 0) >= 1)
        assertTrue((h.state.allocations["b"] ?: 0) >= 1)
    }

    @Test
    fun `bigger size weight earns larger share`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 30, 1), book("b", 10, 1)), 10, 1, 1000L))
        assertEquals(7, h.state.allocations["a"])
        assertEquals(3, h.state.allocations["b"])
    }

    @Test
    fun `zero weight book keeps floor only`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 0)), 10, 1, 1000L))
        assertEquals(9, h.state.allocations["a"])
        assertEquals(1, h.state.allocations["b"])
    }

    @Test
    fun `all zero weight splits remainder round robin`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(
            listOf(book("a", 10, 0), book("b", 10, 0), book("c", 10, 0)),
            10, 1, 1000L,
        ))
        assertEquals(4, h.state.allocations["a"])
        assertEquals(3, h.state.allocations["b"])
        assertEquals(3, h.state.allocations["c"])
        assertEquals(10, h.state.allocations.values.sum())
    }

    @Test
    fun `invalid books are excluded and counted`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(
            listOf(
                book("  ", 10, 1),
                book("b", 0, 1),
                book("c", 10, -1),
                book("d", 10, 1),
                book("d", 10, 1),
            ), 10, 1, 1000L,
        ))
        assertEquals(4, h.stats.invalidCount)
        assertEquals(1, h.state.allocations.size)
        assertEquals(QuotaStage.Degraded, h.stage)
    }

    @Test
    fun `total below book count is invalid and leaves table untouched`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(
            listOf(book("a", 10, 1), book("b", 10, 1), book("c", 10, 1)),
            2, 1, 1000L,
        ))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.allocations.isEmpty())
    }

    @Test
    fun `floor below one is clamped to one`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 0, 1000L))
        assertEquals(1, h.stats.clampedCount)
        assertEquals(5, h.state.allocations["a"])
        assertEquals(QuotaStage.Degraded, h.stage)
    }

    @Test
    fun `floor too high is pressed down and sum stays correct`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 9, 1000L))
        assertEquals(1, h.stats.clampedCount)
        assertEquals(5, h.state.allocations["a"])
        assertEquals(5, h.state.allocations["b"])
        assertEquals(10, h.state.allocations.values.sum())
    }

    @Test
    fun `leftover unit goes to largest fractional share`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 1, 3), book("b", 1, 2)), 6, 1, 1000L))
        assertEquals(3, h.state.allocations["a"])
        assertEquals(3, h.state.allocations["b"])
        assertEquals(1, h.stats.leftoverUnits)
    }

    @Test
    fun `fail enters failed stage and keeps table`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 1, 1000L))
        h.dispatch(QuotaEvent.Fail("alloc-error"))
        assertEquals(QuotaStage.Failed, h.stage)
        assertEquals(5, h.state.allocations["a"])
        assertEquals("alloc-error", h.reason)
    }

    @Test
    fun `reset clears table but keeps cumulative stats`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1)), 10, 1, 1000L))
        h.dispatch(QuotaEvent.Reset)
        assertEquals(QuotaStage.Empty, h.stage)
        assertTrue(h.state.allocations.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1)), 10, 1, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["allocatedCount"])
        assertTrue((snap["leftoverUnits"] ?: 0) >= 0)
    }

    @Test
    fun `non positive total is invalid and leaves table empty`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1)), 0, 1, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.allocations.isEmpty())
        assertEquals(QuotaStage.Empty, h.stage)
    }

    @Test
    fun `all books invalid leaves empty table`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(
            listOf(book("  ", 10, 1), book("b", 0, 1), book("c", 10, -1)),
            10, 1, 1000L,
        ))
        assertEquals(3, h.stats.invalidCount)
        assertTrue(h.state.allocations.isEmpty())
        assertEquals(QuotaStage.Empty, h.stage)
    }

    @Test
    fun `reset retains cumulative counts and clears reason`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1)), 10, 1, 1000L))
        h.dispatch(QuotaEvent.Register(listOf(book("  ", 10, 1)), 10, 1, 1000L))
        h.dispatch(QuotaEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.allocatedCount)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.allocations.isEmpty())
        assertEquals("", h.reason)
    }

    @Test
    fun `snapshot records zero leftover for equal split`() {
        val h = host()
        h.dispatch(QuotaEvent.Register(listOf(book("a", 10, 1), book("b", 10, 1)), 10, 1, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["allocatedCount"])
        assertEquals(0, snap["leftoverUnits"])
    }
}
