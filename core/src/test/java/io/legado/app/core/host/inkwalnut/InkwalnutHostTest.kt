package io.legado.app.core.host.inkwalnut

import io.legado.app.core.host.inkwalnut.InkwalnutEvent
import io.legado.app.core.host.inkwalnut.InkwalnutHost
import io.legado.app.core.host.inkwalnut.InkwalnutMark
import io.legado.app.core.host.inkwalnut.InkwalnutStage
import io.legado.app.core.host.inkwalnut.InkwalnutStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胡桃墨皮状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwalnutHostTest {

    @Test
    fun `fresh host starts empty with zero mellowness and no scorch`() {
        val h = InkwalnutHost()
        assertEquals(InkwalnutStage.Empty, h.stage)
        assertEquals(0f, h.state.mellowness, 1e-4f)
        assertFalse(h.state.scorched)
    }

    @Test
    fun `set hull seeds condition and leaves host non empty`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        assertTrue(h.stage != InkwalnutStage.Empty)
        assertEquals(100f, h.state.spec.hullWeightG, 1e-4f)
    }

    @Test
    fun `full hull and moderate force land ready without scorch`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(200f))
        h.dispatch(InkwalnutEvent.SetForce(250f))
        // 200/200×0.6 + 250/500×0.4 = 0.6 + 0.2 = 0.8，不判焦糊。
        assertEquals(0.8f, h.state.mellowness, 1e-4f)
        assertFalse(h.state.scorched)
        assertEquals(InkwalnutStage.Ready, h.stage)
    }

    @Test
    fun `mellowness blends hull and force parts`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(250f))
        // 100/200×0.6 + 250/500×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.mellowness, 1e-4f)
    }

    @Test
    fun `hull below zero clamps to zero and counts clamped`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(-5f))
        assertEquals(0f, h.state.spec.hullWeightG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwalnutMark.CLAMPED, h.lastMark)
        assertEquals(InkwalnutStage.Degraded, h.stage)
    }

    @Test
    fun `hull above two hundred clamps to two hundred`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(260f))
        assertEquals(200f, h.state.spec.hullWeightG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `force below zero clamps to zero`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(-20f))
        assertEquals(0f, h.state.spec.pressForceN, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwalnutMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `force above five hundred clamps to five hundred`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(600f))
        assertEquals(500f, h.state.spec.pressForceN, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `force over four twenty is flagged scorched`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(450f))
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
        assertEquals(InkwalnutMark.SCORCHED, h.lastMark)
        assertEquals(InkwalnutStage.Degraded, h.stage)
    }

    @Test
    fun `force exactly four twenty does not scorch`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(420f))
        assertFalse(h.state.scorched)
        assertEquals(0, h.stats.scorchedCount)
    }

    @Test
    fun `force just over four twenty scorches`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(421f))
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
    }

    @Test
    fun `repeating same hull and force is idempotent`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(250f))
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(250f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwalnutMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.mellowness, 1e-4f)
    }

    @Test
    fun `force before hull is rejected and stays empty`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetForce(250f))
        assertEquals(InkwalnutStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwalnutMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite hull enters failed and later events are rejected`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetHull(Float.NaN))
        assertEquals(InkwalnutStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwalnutEvent.SetForce(250f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwalnutMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite force enters failed`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(Float.POSITIVE_INFINITY))
        assertEquals(InkwalnutStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(250f))
        h.dispatch(InkwalnutEvent.Reset)
        assertEquals(InkwalnutStage.Empty, h.stage)
        assertEquals(0f, h.state.mellowness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(260f))
        h.dispatch(InkwalnutEvent.SetHull(100f))
        assertEquals(InkwalnutStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(260f))
        h.dispatch(InkwalnutEvent.SetForce(450f))
        h.dispatch(InkwalnutEvent.SetForce(450f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["scorchedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkwalnutStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names hull field`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(Float.NaN))
        assertTrue(h.reason!!.contains("果壳量"))
    }

    @Test
    fun `failed reason names force field`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(100f))
        h.dispatch(InkwalnutEvent.SetForce(Float.NaN))
        assertTrue(h.reason!!.contains("压榨力"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwalnutHost()
        h.dispatch(InkwalnutEvent.SetHull(Float.POSITIVE_INFINITY))
        h.dispatch(InkwalnutEvent.Reset)
        assertEquals(InkwalnutStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwalnutMark.PLAIN, h.lastMark)
    }
}
