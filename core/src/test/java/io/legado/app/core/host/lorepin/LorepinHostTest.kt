package io.legado.app.core.host.lorepin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物定位回源单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LorepinHostTest {

    private fun host() = LorepinHost()

    @Test
    fun `single match resolves with half open interval`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("e1", "abc李白def")), 1000L)
        val ready = state as LorepinState.Ready
        assertEquals("e1", ready.hit.entryId)
        assertEquals(3, ready.hit.start)
        assertEquals(5, ready.hit.end)
    }

    @Test
    fun `match at text start gives zero start`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("e1", "李白字太白")), 2000L)
        val ready = state as LorepinState.Ready
        assertEquals(0, ready.hit.start)
        assertEquals(2, ready.hit.end)
    }

    @Test
    fun `match mid text offsets computed`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("e1", "z李白z")), 3000L)
        val ready = state as LorepinState.Ready
        assertEquals(1, ready.hit.start)
        assertEquals(3, ready.hit.end)
    }

    @Test
    fun `match in two entries marks ambiguous degraded`() {
        val h = host()
        val state = h.locate("李白", listOf(
            PinEntry("e1", "李白居于蜀"),
            PinEntry("e2", "又见李白于长安"),
        ), 4000L)
        val degraded = state as LorepinState.Degraded
        assertEquals(2, degraded.hits.size)
        assertEquals("e1", degraded.hits.first().entryId)
        assertEquals("e2", degraded.hits.last().entryId)
    }

    @Test
    fun `no match yields Empty`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("e1", "abc")), 5000L)
        assertTrue(state is LorepinState.Empty)
    }

    @Test
    fun `empty candidate list yields Empty`() {
        val h = host()
        val state = h.locate("李白", emptyList(), 6000L)
        assertTrue(state is LorepinState.Empty)
    }

    @Test
    fun `blank mention yields Failed`() {
        val h = host()
        val state = h.locate("  ", listOf(PinEntry("e1", "李白")), 7000L)
        val failed = state as LorepinState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank entry id yields Failed`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("", "李白")), 8000L)
        assertTrue(state is LorepinState.Failed)
    }

    @Test
    fun `blank entry text yields Failed`() {
        val h = host()
        val state = h.locate("李白", listOf(PinEntry("e1", "  ")), 9000L)
        assertTrue(state is LorepinState.Failed)
    }

    @Test
    fun `mention longer than text yields Empty`() {
        val h = host()
        val state = h.locate("甲乙", listOf(PinEntry("e1", "甲")), 10000L)
        assertTrue(state is LorepinState.Empty)
    }

    @Test
    fun `hit end equals start plus mention length`() {
        val h = host()
        val state = h.locate("太白", listOf(PinEntry("e1", "字太白")), 11000L)
        val ready = state as LorepinState.Ready
        assertEquals(1, ready.hit.start)
        assertEquals(3, ready.hit.end)
    }

    @Test
    fun `stats snapshot accumulates probes hits ambiguous and misses`() {
        val h = host()
        h.locate("李白", listOf(PinEntry("e1", "李白")), 12000L)
        h.locate("李白", listOf(PinEntry("e1", "李白"), PinEntry("e2", "李白")), 13000L)
        h.locate("杜甫", listOf(PinEntry("e1", "李白")), 14000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.probes)
        assertEquals(3, snap.emitted)
        assertEquals(1, snap.ambiguous)
        assertEquals(1, snap.misses)
        assertEquals(14000L, snap.lastMs)
    }

    @Test
    fun `stage maps Degraded after ambiguity`() {
        val h = host()
        h.locate("李白", listOf(PinEntry("e1", "李白"), PinEntry("e2", "李白")), 15000L)
        assertEquals(LorepinStage.Degraded, h.stage())
    }
}
