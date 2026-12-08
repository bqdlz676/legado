package io.legado.app.core.host.readingbibliotheca2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * 藏书阁状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Readingbibliotheca2HostTest {

    private fun fresh(seed: BibliothecaSpec = BibliothecaSpec(shelfCap = 10, catalogDepth = 0.4f)) =
        Readingbibliotheca2Host(seed)

    @Test
    fun `fresh host starts empty with seed reach`() {
        val h = fresh()
        assertEquals(BibliothecaStage.Empty, h.stage)
        assertEquals(10, h.state.spec.shelfCap)
        assertEquals(0, h.state.shelved)
        // 判据配套：空架可达览度 = 0×0.7/10 + 0.4×0.3 = 0.12
        assertEquals(0.12f, h.state.reach, 1e-6f)
    }

    @Test
    fun `shelf cap outside one five hundred is clamped`() {
        val low = Readingbibliotheca2Host(BibliothecaSpec(shelfCap = 0, catalogDepth = 0.4f))
        assertEquals(1, low.state.spec.shelfCap)
        val high = Readingbibliotheca2Host(BibliothecaSpec(shelfCap = 501, catalogDepth = 0.4f))
        assertEquals(500, high.state.spec.shelfCap)
    }

    @Test
    fun `catalog depth outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Readingbibliotheca2Event.Catalog(-0.2f))
        assertEquals(0f, h.state.spec.catalogDepth, 1e-6f)
        h.dispatch(Readingbibliotheca2Event.Catalog(1.6f))
        assertEquals(1f, h.state.spec.catalogDepth, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BibliothecaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `shelve caps at capacity and withdraw floors at zero`() {
        val h = fresh(BibliothecaSpec(shelfCap = 5, catalogDepth = 0.2f))
        h.dispatch(Readingbibliotheca2Event.Shelve(3))
        assertEquals(3, h.state.shelved)
        h.dispatch(Readingbibliotheca2Event.Shelve(5))
        assertEquals(5, h.state.shelved)
        h.dispatch(Readingbibliotheca2Event.Withdraw(9))
        assertEquals(0, h.state.shelved)
    }

    @Test
    fun `shelving up to capacity reaches full`() {
        val h = fresh(BibliothecaSpec(shelfCap = 2, catalogDepth = 0.2f))
        h.dispatch(Readingbibliotheca2Event.Shelve(2))
        assertEquals(BibliothecaStage.Full, h.stage)
        assertEquals(BibliothecaMark.FULL, h.lastMark)
        assertEquals(1, h.stats.fullCount)
    }

    @Test
    fun `full reshelve empty withdraw and repeated catalog are idempotent`() {
        val h = fresh(BibliothecaSpec(shelfCap = 2, catalogDepth = 0.3f))
        h.dispatch(Readingbibliotheca2Event.Shelve(2))
        h.dispatch(Readingbibliotheca2Event.Shelve(3))
        assertEquals(2, h.state.shelved)
        h.dispatch(Readingbibliotheca2Event.Withdraw(4))
        assertEquals(0, h.state.shelved)
        h.dispatch(Readingbibliotheca2Event.Withdraw(4))
        assertEquals(0, h.state.shelved)
        h.dispatch(Readingbibliotheca2Event.Catalog(0.3f))
        h.dispatch(Readingbibliotheca2Event.Catalog(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(BibliothecaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `four stages empty shelving full sealed are reachable`() {
        val h = fresh(BibliothecaSpec(shelfCap = 3, catalogDepth = 0.2f))
        assertEquals(BibliothecaStage.Empty, h.stage)
        h.dispatch(Readingbibliotheca2Event.Shelve(1))
        assertEquals(BibliothecaStage.Shelving, h.stage)
        h.dispatch(Readingbibliotheca2Event.Shelve(2))
        assertEquals(BibliothecaStage.Full, h.stage)
        h.dispatch(Readingbibliotheca2Event.Reset)
        assertEquals(BibliothecaStage.Sealed, h.stage)
    }

    @Test
    fun `lower edge cap one depth zero keeps reach in band`() {
        val h = fresh(BibliothecaSpec(shelfCap = 1, catalogDepth = 0f))
        h.dispatch(Readingbibliotheca2Event.Shelve(1))
        assertEquals(BibliothecaStage.Full, h.stage)
        assertEquals(0.7f, h.state.reach, 1e-6f)
    }

    @Test
    fun `upper edge cap five hundred depth one keeps reach in band`() {
        val h = fresh(BibliothecaSpec(shelfCap = 500, catalogDepth = 1f))
        assertEquals(500, h.state.spec.shelfCap)
        assertEquals(1f, h.state.spec.catalogDepth, 1e-6f)
        assertTrue(h.state.reach <= 1f)
    }

    @Test
    fun `reach blends shelved bulk seventy and catalog depth thirty`() {
        val h = fresh(BibliothecaSpec(shelfCap = 10, catalogDepth = 1f))
        h.dispatch(Readingbibliotheca2Event.Shelve(10))
        // 判据配套：min(1, 10/10×0.7 + 1×0.3) = 1.0
        assertEquals(1f, h.state.reach, 1e-6f)
    }

    @Test
    fun `reset seals gallery but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Readingbibliotheca2Event.Shelve(4))
        h.dispatch(Readingbibliotheca2Event.Withdraw(1))
        h.dispatch(Readingbibliotheca2Event.Reset)
        assertEquals(BibliothecaStage.Sealed, h.stage)
        assertEquals(0, h.state.shelved)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Readingbibliotheca2Event.Shelve(4))
        h.dispatch(Readingbibliotheca2Event.Catalog(1.6f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Readingbibliotheca2Stats.Empty.bump("successCount").bump("fullCount")
        val b = Readingbibliotheca2Stats.Empty.bump("successCount")
        val c = Readingbibliotheca2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Readingbibliotheca2Stats.Empty.merge(a))
        assertTrue(Readingbibliotheca2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = fresh()
        h.dispatch(Readingbibliotheca2Event.Shelve(4))
        h.dispatch(Readingbibliotheca2Event.Withdraw(1))
        h.dispatch(Readingbibliotheca2Event.Catalog(0.7f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `non finite catalog lands invalid and counts invalid`() {
        val h = fresh()
        h.dispatch(Readingbibliotheca2Event.Catalog(Float.NaN))
        assertEquals(BibliothecaMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.shelved)
    }
}
