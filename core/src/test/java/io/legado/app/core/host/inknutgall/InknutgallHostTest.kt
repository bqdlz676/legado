package io.legado.app.core.host.inknutgall

import io.legado.app.core.host.inknutgall.InknutgallEvent
import io.legado.app.core.host.inknutgall.InknutgallHost
import io.legado.app.core.host.inknutgall.InknutgallMark
import io.legado.app.core.host.inknutgall.InknutgallStage
import io.legado.app.core.host.inknutgall.InknutgallStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五倍子墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InknutgallHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InknutgallHost()
        assertEquals(InknutgallStage.Empty, h.stage)
        assertEquals(0f, h.state.inkBlack, 1e-4f)
        assertFalse(h.state.sediment)
    }

    @Test
    fun `set tannin and iron yields ready ink black zero five`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        assertEquals(InknutgallStage.Ready, h.stage)
        assertEquals(0.5f, h.state.inkBlack, 1e-4f)
        assertFalse(h.state.sediment)
    }

    @Test
    fun `ink black caps at one`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(1f))
        h.dispatch(InknutgallEvent.SetIron(1f))
        assertEquals(1.0f, h.state.inkBlack, 1e-4f)
        assertFalse(h.state.sediment)
    }

    @Test
    fun `tannin below min and above max are clamped and degraded`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(-0.2f))
        assertEquals(0f, h.state.spec.tanninRatio, 1e-4f)
        h.dispatch(InknutgallEvent.SetTannin(1.2f))
        assertEquals(1f, h.state.spec.tanninRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InknutgallStage.Degraded, h.stage)
    }

    @Test
    fun `iron below min and above max are clamped and degraded`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(-0.1f))
        assertEquals(0f, h.state.spec.ironSaltRatio, 1e-4f)
        h.dispatch(InknutgallEvent.SetIron(1.1f))
        assertEquals(1f, h.state.spec.ironSaltRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InknutgallStage.Degraded, h.stage)
    }

    @Test
    fun `high iron sediments and degrades`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.9f))
        assertTrue(h.state.sediment)
        assertEquals(1, h.stats.sedimentCount)
        assertEquals(InknutgallMark.SEDIMENT, h.lastMark)
        assertEquals(InknutgallStage.Degraded, h.stage)
    }

    @Test
    fun `sediment boundary excludes exactly zero seven five`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.75f))
        assertFalse(h.state.sediment)
        assertEquals(0, h.stats.sedimentCount)
    }

    @Test
    fun `repeated identical tannin is idempotent`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InknutgallMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical iron is idempotent`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InknutgallMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting iron before tannin stays empty`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        assertEquals(InknutgallStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InknutgallMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        h.dispatch(InknutgallEvent.Reset)
        assertEquals(InknutgallStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite tannin enters failed and later events rejected`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(Float.POSITIVE_INFINITY))
        assertEquals(InknutgallStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InknutgallEvent.SetTannin(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InknutgallMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite iron enters failed`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetIron(Float.NaN))
        assertEquals(InknutgallStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(1.2f))
        h.dispatch(InknutgallEvent.SetIron(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InknutgallStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names tannin field`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(Float.NaN))
        assertTrue(h.reason!!.contains("单宁"))
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁盐"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InknutgallHost()
        h.dispatch(InknutgallEvent.SetTannin(Float.POSITIVE_INFINITY))
        h.dispatch(InknutgallEvent.Reset)
        assertEquals(InknutgallStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InknutgallMark.PLAIN, h.lastMark)
    }
}
