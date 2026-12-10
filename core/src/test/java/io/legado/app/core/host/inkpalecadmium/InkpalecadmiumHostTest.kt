package io.legado.app.core.host.inkpalecadmium

import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumEvent
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumHost
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumMark
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumStage
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡镉黄状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpalecadmiumHostTest {

    @Test
    fun `fresh host starts empty with zero softness and no pinkening`() {
        val h = InkpalecadmiumHost()
        assertEquals(InkpalecadmiumStage.Empty, h.stage)
        assertEquals(0f, h.state.softness, 1e-4f)
        assertFalse(h.state.pinkening)
    }

    @Test
    fun `set cadmium seeds condition and leaves host non empty`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        assertTrue(h.stage != InkpalecadmiumStage.Empty)
        assertEquals(0.5f, h.state.spec.cadmiumRatio, 1e-4f)
        assertFalse(h.state.pinkening)
    }

    @Test
    fun `full cadmium with seven tenths white stays ready`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(1f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.7f))
        // 1×0.65 + 0.7×0.35 = 0.65 + 0.245 = 0.895；0.7 不大于阈值，不发粉。
        assertEquals(0.895f, h.state.softness, 1e-4f)
        assertFalse(h.state.pinkening)
        assertEquals(InkpalecadmiumStage.Ready, h.stage)
    }

    @Test
    fun `full white reaches full softness and pinkens`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(1f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(1f))
        // 1×0.65 + 1×0.35 = 1.0；调白 1>0.7 判发粉。
        assertEquals(1f, h.state.softness, 1e-4f)
        assertTrue(h.state.pinkening)
        assertEquals(1, h.stats.pinkeningCount)
        assertEquals(InkpalecadmiumMark.PINKENING, h.lastMark)
        assertEquals(InkpalecadmiumStage.Degraded, h.stage)
    }

    @Test
    fun `half cadmium and half white land at half softness`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.5f))
        // 0.5×0.65 + 0.5×0.35 = 0.325 + 0.175 = 0.5。
        assertEquals(0.5f, h.state.softness, 1e-4f)
        assertFalse(h.state.pinkening)
    }

    @Test
    fun `white at seven tenths does not pinken while eight tenths does`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.7f))
        assertFalse(h.state.pinkening)
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.8f))
        assertTrue(h.state.pinkening)
    }

    @Test
    fun `ratio below zero clamps to zero and counts clamped`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(-0.3f))
        assertEquals(0f, h.state.spec.cadmiumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpalecadmiumMark.CLAMPED, h.lastMark)
        assertEquals(InkpalecadmiumStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above one clamps to one`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(1.5f))
        assertEquals(1f, h.state.spec.cadmiumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `white below zero clamps to zero`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(-0.2f))
        assertEquals(0f, h.state.spec.whitening, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpalecadmiumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `white above one clamps to one`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(1.3f))
        assertEquals(1f, h.state.spec.whitening, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same cadmium and white is idempotent`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkpalecadmiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.softness, 1e-4f)
    }

    @Test
    fun `white before cadmium is rejected and stays empty`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.5f))
        assertEquals(InkpalecadmiumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalecadmiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite cadmium enters failed and later events are rejected`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(Float.NaN))
        assertEquals(InkpalecadmiumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkpalecadmiumEvent.SetWhite(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalecadmiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(1f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(1f))
        h.dispatch(InkpalecadmiumEvent.Reset)
        assertEquals(InkpalecadmiumStage.Empty, h.stage)
        assertEquals(0f, h.state.softness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(1.5f))
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        assertEquals(InkpalecadmiumStage.Degraded, h.stage)
        h.dispatch(InkpalecadmiumEvent.Reset)
        assertEquals(InkpalecadmiumStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(-0.3f))
        h.dispatch(InkpalecadmiumEvent.SetCadmium(-0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 幂等需 rawWhite!=null（Host.kt:123），本用例未设调白，第二次重复镉黄非幂等、再次计钳制 → clampedCount=2、idempotentCount=0
        assertEquals(2, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = InkpalecadmiumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names cadmium field`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(Float.NaN))
        assertTrue(h.reason!!.contains("镉黄"))
    }

    @Test
    fun `failed reason names white field`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(0.5f))
        h.dispatch(InkpalecadmiumEvent.SetWhite(Float.NaN))
        assertTrue(h.reason!!.contains("调白"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpalecadmiumHost()
        h.dispatch(InkpalecadmiumEvent.SetCadmium(Float.POSITIVE_INFINITY))
        h.dispatch(InkpalecadmiumEvent.Reset)
        assertEquals(InkpalecadmiumStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpalecadmiumMark.PLAIN, h.lastMark)
    }
}
