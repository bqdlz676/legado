package io.legado.app.core.host.inlaycut

import io.legado.app.core.host.inlaycut.CutQuery
import io.legado.app.core.host.inlaycut.InlaycutHost
import io.legado.app.core.host.inlaycut.InlaycutStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 挖槽公差单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class InlaycutHostTest {

    private fun run(host: InlaycutHost, w: Int, h: Int, sw: Int, sh: Int, tol: Int, nowMs: Long = 0L) {
        host.evaluate(CutQuery(w, h, sw, sh, tol, nowMs))
    }

    @Test
    fun `exact match fits ready with zero interference`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, 80, 2)
        assertEquals(InlaycutStage.Ready, h.stage)
        assertEquals(0, h.state.interferenceW)
        assertEquals(0, h.state.interferenceH)
        assertFalse(h.state.needTrim)
        assertEquals(104, h.state.suggestSlotW)
        assertEquals(84, h.state.suggestSlotH)
    }

    @Test
    fun `interference two within tolerance stays ready`() {
        val h = InlaycutHost()
        run(h, 100, 80, 98, 78, 2)
        assertEquals(InlaycutStage.Ready, h.stage)
        assertEquals(2, h.state.interferenceW)
        assertEquals(2, h.state.interferenceH)
        assertFalse(h.state.needTrim)
    }

    @Test
    fun `negative interference two within tolerance stays ready`() {
        val h = InlaycutHost()
        run(h, 100, 80, 102, 82, 2)
        assertEquals(InlaycutStage.Ready, h.stage)
        assertEquals(-2, h.state.interferenceW)
        assertEquals(-2, h.state.interferenceH)
        assertFalse(h.state.needTrim)
    }

    @Test
    fun `boundary interference equal tolerance is ready`() {
        val h = InlaycutHost()
        run(h, 100, 80, 98, 80, 2)
        assertEquals(InlaycutStage.Ready, h.stage)
        assertEquals(2, h.state.interferenceW)
        assertFalse(h.state.needTrim)
    }

    @Test
    fun `width interference three over tolerance degrades and trims`() {
        val h = InlaycutHost()
        run(h, 100, 80, 97, 80, 2)
        assertEquals(InlaycutStage.Degraded, h.stage)
        assertEquals(3, h.state.interferenceW)
        assertTrue(h.state.needTrim)
    }

    @Test
    fun `height interference three over tolerance degrades and trims`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, 77, 2)
        assertEquals(InlaycutStage.Degraded, h.stage)
        assertEquals(3, h.state.interferenceH)
        assertTrue(h.state.needTrim)
    }

    @Test
    fun `negative interference four over tolerance degrades`() {
        val h = InlaycutHost()
        run(h, 100, 80, 104, 80, 2)
        assertEquals(InlaycutStage.Degraded, h.stage)
        assertEquals(-4, h.state.interferenceW)
        assertTrue(h.state.needTrim)
    }

    @Test
    fun `suggest slot keeps two sided allowance`() {
        val h = InlaycutHost()
        run(h, 120, 90, 120, 90, 3)
        assertEquals(126, h.state.suggestSlotW)
        assertEquals(96, h.state.suggestSlotH)
    }

    @Test
    fun `inlay width zero is empty`() {
        val h = InlaycutHost()
        run(h, 0, 80, 100, 80, 2)
        assertEquals(InlaycutStage.Empty, h.stage)
        assertEquals(0, h.state.suggestSlotW)
    }

    @Test
    fun `inlay height zero is empty`() {
        val h = InlaycutHost()
        run(h, 100, 0, 100, 80, 2)
        assertEquals(InlaycutStage.Empty, h.stage)
    }

    @Test
    fun `negative tolerance fails`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, 80, -1)
        assertEquals(InlaycutStage.Failed, h.stage)
    }

    @Test
    fun `negative inlay width fails`() {
        val h = InlaycutHost()
        run(h, -5, 80, 100, 80, 2)
        assertEquals(InlaycutStage.Failed, h.stage)
    }

    @Test
    fun `negative slot height fails`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, -1, 2)
        assertEquals(InlaycutStage.Failed, h.stage)
    }

    @Test
    fun `tolerance over upper bound fails`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, 80, 1001)
        assertEquals(InlaycutStage.Failed, h.stage)
    }

    @Test
    fun `stats count each stage separately`() {
        val h = InlaycutHost()
        run(h, 100, 80, 100, 80, 2)
        run(h, 100, 80, 97, 80, 2)
        run(h, 0, 80, 100, 80, 2)
        run(h, 100, 80, 100, 80, -1)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.trimCount)
    }

    @Test
    fun `abs helper returns absolute integer`() {
        assertEquals(7, InlaycutHost.abs(-7))
        assertEquals(7, InlaycutHost.abs(7))
        assertEquals(0, InlaycutHost.abs(0))
    }

    @Test
    fun `over helper compares absolute interference to tolerance`() {
        assertTrue(InlaycutHost.over(3, 2))
        assertFalse(InlaycutHost.over(2, 2))
        assertFalse(InlaycutHost.over(-2, 2))
        assertTrue(InlaycutHost.over(-3, 2))
    }
}
