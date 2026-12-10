package io.legado.app.core.host.inkpalegold

import io.legado.app.core.host.inkpalegold.InkpalegoldEvent
import io.legado.app.core.host.inkpalegold.InkpalegoldHost
import io.legado.app.core.host.inkpalegold.InkpalegoldMark
import io.legado.app.core.host.inkpalegold.InkpalegoldStage
import io.legado.app.core.host.inkpalegold.InkpalegoldStats
import io.legado.app.core.host.inkpalegold.PalegoldSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡金状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpalegoldHostTest {

    @Test
    fun `fresh host starts empty with zero luster and no greying`() {
        val h = InkpalegoldHost()
        assertEquals(InkpalegoldStage.Empty, h.stage)
        assertEquals(0f, h.state.luster, 1e-4f)
        assertFalse(h.state.greyed)
        assertEquals(0f, h.state.spec.goldRatio, 1e-4f)
        assertEquals(0f, h.state.spec.glueViscosity, 1e-4f)
    }

    @Test
    fun `set gold seeds condition and lands ready`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        assertEquals(InkpalegoldStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.goldRatio, 1e-4f)
    }

    @Test
    fun `glue blends into luster`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.5f))
        assertEquals(0.5f, h.state.luster, 1e-4f)
    }

    @Test
    fun `gold out of range clamps to bounds`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(-1f))
        assertEquals(0f, h.state.spec.goldRatio, 1e-4f)
        h.dispatch(InkpalegoldEvent.SetGold(2f))
        assertEquals(1f, h.state.spec.goldRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkpalegoldMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `glue out of range clamps to bounds`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(-1f))
        assertEquals(0f, h.state.spec.glueViscosity, 1e-4f)
        h.dispatch(InkpalegoldEvent.SetGlue(2f))
        assertEquals(1f, h.state.spec.glueViscosity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high glue flags greyed and degrades`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.9f))
        assertTrue(h.state.greyed)
        assertEquals(1, h.stats.greyedCount)
        assertEquals(InkpalegoldMark.GREYED, h.lastMark)
        assertEquals(InkpalegoldStage.Degraded, h.stage)
    }

    @Test
    fun `set glue before gold is rejected and stays empty`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGlue(0.5f))
        assertEquals(InkpalegoldStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalegoldMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.glueViscosity, 1e-4f)
    }

    @Test
    fun `repeating same gold and glue is idempotent`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.5f))
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkpalegoldMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.goldRatio, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped gold still counts clamped not idempotent`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(-1f))
        h.dispatch(InkpalegoldEvent.SetGold(-1f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `glue exactly eight tenths does not grey`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.8f))
        assertFalse(h.state.greyed)
        assertEquals(0, h.stats.greyedCount)
    }

    @Test
    fun `glue just above eight tenths greys`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.81f))
        assertTrue(h.state.greyed)
    }

    @Test
    fun `max terms reach full luster`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(1f))
        h.dispatch(InkpalegoldEvent.SetGlue(1f))
        assertEquals(1f, h.state.luster, 1e-4f)
        assertTrue(h.state.greyed)
    }

    @Test
    fun `min terms keep minimal luster`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0f))
        h.dispatch(InkpalegoldEvent.SetGlue(0f))
        assertEquals(0f, h.state.luster, 1e-4f)
        assertFalse(h.state.greyed)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(0.9f))
        h.dispatch(InkpalegoldEvent.Reset)
        assertEquals(InkpalegoldStage.Empty, h.stage)
        assertFalse(h.state.greyed)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(-1f))
        h.dispatch(InkpalegoldEvent.SetGold(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkpalegoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(PalegoldSpec(0f, 0f), h.state.spec)
    }

    @Test
    fun `non-finite gold lands failed and later events are rejected`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(Float.POSITIVE_INFINITY))
        assertEquals(InkpalegoldStage.Failed, h.stage)
        assertEquals(InkpalegoldMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non-finite glue lands failed`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(Float.NaN))
        assertEquals(InkpalegoldStage.Failed, h.stage)
        assertEquals(InkpalegoldMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
    }

    @Test
    fun `clamped glue to upper bound still greys`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(2f))
        assertEquals(1f, h.state.spec.glueViscosity, 1e-4f)
        assertTrue(h.state.greyed)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.greyedCount)
    }

    @Test
    fun `failed reason names gold field`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(Float.NaN))
        assertTrue(h.reason!!.contains("gold"))
    }

    @Test
    fun `failed reason names glue field`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(0.5f))
        h.dispatch(InkpalegoldEvent.SetGlue(Float.NaN))
        assertTrue(h.reason!!.contains("glue"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpalegoldHost()
        h.dispatch(InkpalegoldEvent.SetGold(Float.POSITIVE_INFINITY))
        h.dispatch(InkpalegoldEvent.Reset)
        assertEquals(InkpalegoldStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpalegoldMark.PLAIN, h.lastMark)
    }
}
