package io.legado.app.core.host.tablecite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地址互转单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TableciteHostTest {

    private fun host() = TableciteHost()

    @Test
    fun `encode origin to A1`() {
        val h = host()
        val state = h.encode(0, 0, 1000L)
        val ready = state as TableciteState.Ready
        assertEquals("A1", ready.address)
        assertEquals(0, ready.ref.col)
        assertEquals(0, ready.ref.row)
    }

    @Test
    fun `encode last single letter column`() {
        val h = host()
        val state = h.encode(25, 25, 1000L)
        val ready = state as TableciteState.Ready
        assertEquals("Z26", ready.address)
    }

    @Test
    fun `encode two letter column AA`() {
        val h = host()
        val state = h.encode(26, 26, 1000L)
        val ready = state as TableciteState.Ready
        assertEquals("AA27", ready.address)
    }

    @Test
    fun `decode A1 to origin`() {
        val h = host()
        val state = h.decode("A1", 1000L)
        val ready = state as TableciteState.Ready
        assertEquals(0, ready.ref.col)
        assertEquals(0, ready.ref.row)
        assertEquals("A1", ready.address)
    }

    @Test
    fun `decode Z26 to last single letter`() {
        val h = host()
        val state = h.decode("Z26", 1000L)
        val ready = state as TableciteState.Ready
        assertEquals(25, ready.ref.col)
        assertEquals(25, ready.ref.row)
    }

    @Test
    fun `decode AA27 to two letter column`() {
        val h = host()
        val state = h.decode("AA27", 1000L)
        val ready = state as TableciteState.Ready
        assertEquals(26, ready.ref.col)
        assertEquals(26, ready.ref.row)
    }

    @Test
    fun `encode decode round trip exact`() {
        val h = host()
        val encoded = h.encode(30, 40, 1000L) as TableciteState.Ready
        val decoded = h.decode(encoded.address, 1000L) as TableciteState.Ready
        assertEquals(30, decoded.ref.col)
        assertEquals(40, decoded.ref.row)
        assertEquals(encoded.address, decoded.address)
    }

    @Test
    fun `lowercase address degrades after normalization`() {
        val h = host()
        val state = h.decode("aa27", 1000L)
        val degraded = state as TableciteState.Degraded
        assertEquals(26, degraded.ref.col)
        assertEquals("AA27", degraded.address)
        assertTrue(degraded.note.contains("normalized"))
    }

    @Test
    fun `padded address degrades after trim`() {
        val h = host()
        val state = h.decode("  B3 ", 1000L)
        val degraded = state as TableciteState.Degraded
        assertEquals(1, degraded.ref.col)
        assertEquals(2, degraded.ref.row)
        assertEquals("B3", degraded.address)
    }

    @Test
    fun `negative index encode fails`() {
        val h = host()
        val state = h.encode(-1, 0, 1000L)
        val failed = state as TableciteState.Failed
        assertTrue(failed.reason.contains("negative"))
        assertEquals(TableciteStage.Failed, h.stage())
    }

    @Test
    fun `zero row address fails`() {
        val h = host()
        val state = h.decode("A0", 1000L)
        assertTrue(state is TableciteState.Failed)
    }

    @Test
    fun `digits before letters address fails`() {
        val h = host()
        val state = h.decode("1A", 1000L)
        assertTrue(state is TableciteState.Failed)
    }

    @Test
    fun `blank address yields empty state`() {
        val h = host()
        val state = h.decode("   ", 1000L)
        assertTrue(state is TableciteState.Empty)
        assertEquals(TableciteStage.Empty, h.stage())
    }

    @Test
    fun `hit stats accumulate encode decode and probe time`() {
        val h = host()
        h.encode(0, 0, 1000L)
        h.decode("B2", 1000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(1, snap.encoded)
        assertEquals(1, snap.decoded)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = TableciteStats.Empty.bumpProbe(1000L).bumpEncoded()
        val b = TableciteStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(
            TableciteSnapshot(probes = 2, encoded = 1, decoded = 0, misses = 1, lastProbeMs = 2000L),
            merged.snapshot(),
        )
    }
}
