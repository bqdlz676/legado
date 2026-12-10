package io.legado.app.core.host.chronoscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 事件扫描状态机单测：逐条对照派单主题判据，断言均为具体值——改坏行为即变红。
 */
class ChronoscanHostTest {

    private fun ev(id: String, label: String = "事件", year: Int? = 0): ScanEvent =
        ScanEvent(id = id, label = label, year = year)

    private fun hostWith(vararg items: ScanEvent): ChronoscanHost {
        val h = ChronoscanHost()
        h.dispatch(ChronoscanEvent.DataReady(items.toList()))
        return h
    }

    @Test
    fun `known years sort ascending`() {
        val h = hostWith(ev("c", year = 1127), ev("a", year = 618), ev("b", year = 960))
        assertEquals(listOf("a", "b", "c"), h.state.entries.map { it.event.id })
        assertEquals(3, h.state.knownCount)
        assertEquals(0, h.state.unknownCount)
    }

    @Test
    fun `unknown years go to tail and carry Unknown label`() {
        val h = hostWith(ev("u1", year = null), ev("k1", year = 100), ev("u2", year = null))
        assertEquals(listOf("k1", "u1", "u2"), h.state.entries.map { it.event.id })
        assertTrue(h.state.entries[1].unknown)
        assertTrue(h.state.entries[2].unknown)
        assertEquals(ChronoscanHost.LABEL_UNKNOWN, h.state.entries[1].yearLabel)
        assertEquals(1, h.state.knownCount)
        assertEquals(2, h.state.unknownCount)
    }

    @Test
    fun `same year keeps source order`() {
        val h = hostWith(ev("first", year = 1000), ev("second", year = 1000), ev("third", year = 1000))
        assertEquals(listOf("first", "second", "third"), h.state.entries.map { it.event.id })
        assertEquals(listOf(0, 1, 2), h.state.entries.map { it.sourceIndex })
    }

    @Test
    fun `negative year renders before christ label`() {
        val h = hostWith(ev("bc", year = -221))
        assertEquals("公元前 221 年", h.state.entries.first().yearLabel)
    }

    @Test
    fun `zero year renders ad zero label`() {
        val h = hostWith(ev("zero", year = 0))
        assertEquals("公元 0 年", h.state.entries.first().yearLabel)
    }

    @Test
    fun `duplicate id keeps first and degrades`() {
        val h = hostWith(ev("a", "首条"), ev("a", "重复"))
        assertEquals(1, h.state.entries.size)
        assertEquals("首条", h.state.entries.first().event.label)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ScanStage.Degraded, h.stage)
    }

    @Test
    fun `blank id or blank label rejected`() {
        val h = hostWith(ev("", "无 id"), ev(" ", "空白 id"), ev("ok", "有值"), ev("nolabel", "  "))
        assertEquals(listOf("ok"), h.state.entries.map { it.event.id })
        assertEquals(3, h.stats.rejectedCount)
        assertEquals(ScanStage.Degraded, h.stage)
    }

    @Test
    fun `empty input lands empty stage`() {
        val h = ChronoscanHost()
        h.dispatch(ChronoscanEvent.DataReady(emptyList()))
        assertEquals(ScanStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(ev("a", year = 100))
        h.dispatch(ChronoscanEvent.DataMissing("事件源断了"))
        assertEquals(ScanStage.Failed, h.stage)
        assertEquals("事件源断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(ev("a", year = 1), ev("b", year = null))
        h.dispatch(ChronoscanEvent.Reset)
        assertEquals(ScanStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertTrue(h.state.knownCount == 0)
        assertTrue(h.state.unknownCount == 0)
    }

    @Test
    fun `mixed list keeps known ahead of unknown`() {
        val h = hostWith(ev("u1", year = null), ev("k2", year = 1200), ev("k1", year = 300), ev("u2", year = null))
        assertEquals(listOf("k1", "k2", "u1", "u2"), h.state.entries.map { it.event.id })
    }

    @Test
    fun `unknown events preserve their own source order`() {
        val h = hostWith(ev("u2", year = null), ev("k", year = 5), ev("u1", year = null))
        assertEquals(listOf("u2", "u1"), h.state.entries.drop(1).map { it.event.id })
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(ev("a", year = 1), ev("a", year = 2), ev("", year = 3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        val empty = ChronoscanStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
        assertFalse(empty.values.any { it != 0 })
    }

    @Test
    fun `reset retains rejected deduped unknown counters`() {
        val h = hostWith(ev("a", year = 1), ev("a", year = 2), ev("", year = 3), ev("u", year = null))
        h.dispatch(ChronoscanEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(1, h.stats.unknownCount)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(ScanStage.Empty, h.stage)
    }

    @Test
    fun `clean list lands ready with zero rejected deduped`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = 200))
        assertEquals(ScanStage.Ready, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.stats.dedupedCount)
    }

    @Test
    fun `snapshot unknown and invalid tallies`() {
        val h = hostWith(ev("u", year = null))
        assertEquals(1, h.stats.snapshot()["unknownCount"])
        h.dispatch(ChronoscanEvent.DataMissing("事件源断了"))
        assertEquals(1, h.stats.snapshot()["invalidCount"])
    }
}
