package io.legado.app.core.host.readingatrium

import io.legado.app.core.host.readingatrium.ReadingatriumEvent
import io.legado.app.core.host.readingatrium.ReadingatriumHost
import io.legado.app.core.host.readingatrium.ReadingatriumMark
import io.legado.app.core.host.readingatrium.ReadingatriumStage
import io.legado.app.core.host.readingatrium.ReadingatriumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读中庭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingatriumHostTest {

    @Test
    fun `fresh host starts empty with zero flux and no gloom`() {
        val h = ReadingatriumHost()
        assertEquals(ReadingatriumStage.Empty, h.stage)
        assertEquals(0f, h.state.flux, 1e-4f)
        assertFalse(h.state.gloom)
    }

    @Test
    fun `set area seeds condition and leaves host non empty`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        assertTrue(h.stage != ReadingatriumStage.Empty)
        assertEquals(400000f, h.state.spec.atriumAreaDp2, 1e-4f)
    }

    @Test
    fun `full area and half skylight compute point six flux without gloom`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        // 0.5×0.8 + 1.0×0.2 = 0.4 + 0.2 = 0.6，不判幽暗；无 clamped / gloom 不降级，落 Ready。
        assertEquals(0.6f, h.state.flux, 1e-4f)
        assertFalse(h.state.gloom)
        assertEquals(ReadingatriumStage.Ready, h.stage)
    }

    @Test
    fun `tiny area and zero skylight yield low flux and gloom`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(10000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0f))
        // 0×0.8 + 10000/400000×0.2 = 0.005，低于 0.25 判幽暗。
        assertEquals(0.005f, h.state.flux, 1e-4f)
        assertTrue(h.state.gloom)
        assertEquals(1, h.stats.gloomCount)
        assertEquals(ReadingatriumMark.GLOOM, h.lastMark)
        assertEquals(ReadingatriumStage.Degraded, h.stage)
    }

    @Test
    fun `flux exactly point two five does not gloom but below does`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0.0625f))
        // 0.0625×0.8 + 1.0×0.2 = 0.05 + 0.2 = 0.25，严格小于才判幽暗。
        assertFalse(h.state.gloom)
        assertEquals(0.25f, h.state.flux, 1e-4f)
        h.dispatch(ReadingatriumEvent.SetSkylight(0.05f))
        assertTrue(h.state.gloom)
        assertEquals(0.24f, h.state.flux, 1e-4f)
    }

    @Test
    fun `area below ten thousand clamps to ten thousand and counts clamped`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(-5000f))
        assertEquals(10000f, h.state.spec.atriumAreaDp2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingatriumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingatriumStage.Degraded, h.stage)
    }

    @Test
    fun `area above four hundred thousand clamps to four hundred thousand`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(500000f))
        assertEquals(400000f, h.state.spec.atriumAreaDp2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `skylight below zero clamps to zero`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(-0.2f))
        assertEquals(0f, h.state.spec.skylightRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingatriumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `skylight above one clamps to one`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(1.5f))
        assertEquals(1f, h.state.spec.skylightRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same area and skylight is idempotent`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingatriumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.6f, h.state.flux, 1e-4f)
    }

    @Test
    fun `skylight before area is rejected and stays empty`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        assertEquals(ReadingatriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingatriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite area enters failed and later events are rejected`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(Float.NaN))
        assertEquals(ReadingatriumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingatriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        h.dispatch(ReadingatriumEvent.Reset)
        assertEquals(ReadingatriumStage.Empty, h.stage)
        assertEquals(0f, h.state.flux, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(-5000f))
        h.dispatch(ReadingatriumEvent.SetArea(-5000f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingatriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `gloom clears when skylight raised`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(10000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0f))
        assertTrue(h.state.gloom)
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        assertFalse(h.state.gloom)
        assertEquals(1, h.stats.gloomCount)
        assertEquals(0.405f, h.state.flux, 1e-4f)
        assertEquals(ReadingatriumStage.Degraded, h.stage)
    }

    @Test
    fun `non finite skylight fails and event total`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(400000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(Float.NaN))
        assertEquals(ReadingatriumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.eventTotal)
        h.dispatch(ReadingatriumEvent.SetSkylight(0.5f))
        assertEquals(ReadingatriumStage.Failed, h.stage)
    }

    @Test
    fun `remaining gloom on second setter does not increment gloom count again`() {
        val h = ReadingatriumHost()
        h.dispatch(ReadingatriumEvent.SetArea(10000f))
        h.dispatch(ReadingatriumEvent.SetSkylight(0f))
        assertTrue(h.state.gloom)
        assertEquals(1, h.stats.gloomCount)
        // 天窗比调到 0.1：通量 0.085 仍低于 0.25，幽暗状态延续，不再二次累计。
        h.dispatch(ReadingatriumEvent.SetSkylight(0.1f))
        assertTrue(h.state.gloom)
        assertEquals(1, h.stats.gloomCount)
    }
}
