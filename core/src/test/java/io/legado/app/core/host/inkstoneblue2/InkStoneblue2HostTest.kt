package io.legado.app.core.host.inkstoneblue2

import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Event
import io.legado.app.core.host.inkstoneblue2.InkStoneblue2Host
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Mark
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Stage
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石青蓝状态机单测：正例（矿份石青比齐备落 Ready、青灰调折算）/ 边界（显粒闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设矿份先报石青比、NaN 与 ±Inf 落 Failed）三类齐，断言均为具体值。
 */
class InkStoneblue2HostTest {

    private fun host() = InkStoneblue2Host()

    @Test
    fun `fresh host starts empty with zero slate and not grainy`() {
        val h = host()
        assertEquals(Inkstoneblue2Stage.Empty, h.stage)
        assertEquals(0f, h.state.slate, 1e-6f)
        assertFalse(h.state.grainy)
        assertNull(h.reason)
    }

    @Test
    fun `set mineral seeds condition and leaves host non empty`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        assertTrue(h.stage != Inkstoneblue2Stage.Empty)
        assertEquals(10, h.state.spec.mineral)
        assertFalse(h.state.grainy)
    }

    @Test
    fun `full mineral and full azurite cap slate at one`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(20))
        h.dispatch(Inkstoneblue2Event.SetAzurite(1f))
        // 20/20×0.6 + 1×0.4 = 0.6 + 0.4 = 1.0；1 不低于闸门，不显粒。
        assertEquals(1f, h.state.slate, 1e-6f)
        assertFalse(h.state.grainy)
        assertEquals(Inkstoneblue2Stage.Ready, h.stage)
    }

    @Test
    fun `zero mineral and zero azurite reads zero slate`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(0))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0f))
        assertEquals(0f, h.state.slate, 1e-6f)
        assertTrue(h.state.grainy)
    }

    @Test
    fun `half mineral and half azurite land at half slate`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        // 10/20×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.slate, 1e-6f)
        assertFalse(h.state.grainy)
    }

    @Test
    fun `azurite below eighteen hundredths marks grainy`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.15f))
        assertTrue(h.state.grainy)
        assertEquals(1, h.stats.grainyCount)
        assertEquals(Inkstoneblue2Mark.GRAINY, h.lastMark)
        assertEquals(Inkstoneblue2Stage.Degraded, h.stage)
    }

    @Test
    fun `azurite at eighteen hundredths stays not grainy`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.18f))
        assertFalse(h.state.grainy)
        assertEquals(0, h.stats.grainyCount)
    }

    @Test
    fun `mineral below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(-3))
        assertEquals(0, h.state.spec.mineral)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkstoneblue2Mark.CLAMPED, h.lastMark)
        assertEquals(Inkstoneblue2Stage.Degraded, h.stage)
    }

    @Test
    fun `mineral above twenty clamps to maximum`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(30))
        assertEquals(20, h.state.spec.mineral)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `azurite below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(-0.2f))
        assertEquals(0f, h.state.spec.azuriteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `azurite above one clamps to maximum`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(1.2f))
        assertEquals(1f, h.state.spec.azuriteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `azurite before mineral is rejected and stays empty`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        assertEquals(Inkstoneblue2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstoneblue2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same mineral repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.slate, 1e-6f)
    }

    @Test
    fun `same azurite repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.azuriteRatio, 1e-6f)
    }

    @Test
    fun `first field set alone does not judge grainy`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(20))
        assertFalse(h.state.grainy)
        // 判据③：slate = 矿份/20×0.6 + 石青比×0.4；仅设满矿份、石青比未设为 0，得 0.6。
        assertEquals(0.6f, h.state.slate, 1e-6f)
    }

    @Test
    fun `nan azurite enters failed and later events are rejected`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(Float.NaN))
        assertEquals(Inkstoneblue2Stage.Failed, h.stage)
        assertEquals(Inkstoneblue2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstoneblue2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite azurite enters failed and stays failed`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(Float.POSITIVE_INFINITY))
        assertEquals(Inkstoneblue2Stage.Failed, h.stage)
        assertEquals(Inkstoneblue2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        assertEquals(Inkstoneblue2Stage.Failed, h.stage)
    }

    @Test
    fun `negative infinite azurite enters failed and stays failed`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(Float.NEGATIVE_INFINITY))
        assertEquals(Inkstoneblue2Stage.Failed, h.stage)
        assertEquals(Inkstoneblue2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(30))
        h.dispatch(Inkstoneblue2Event.SetAzurite(1.2f))
        h.dispatch(Inkstoneblue2Event.Reset)
        assertEquals(Inkstoneblue2Stage.Empty, h.stage)
        assertEquals(0f, h.state.slate, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(30))
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        assertEquals(Inkstoneblue2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetMineral(10))
        h.dispatch(Inkstoneblue2Event.SetAzurite(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("grainyCount"))
        val emptySnap = Inkstoneblue2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names azurite field`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(Float.NaN))
        assertTrue(h.reason!!.contains("石青比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inkstoneblue2Event.SetAzurite(Float.POSITIVE_INFINITY))
        h.dispatch(Inkstoneblue2Event.Reset)
        assertEquals(Inkstoneblue2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkstoneblue2Mark.PLAIN, h.lastMark)
    }
}
