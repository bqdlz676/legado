package io.legado.app.core.host.inkgranule

import io.legado.app.core.host.inkgranule.InkgranuleEvent
import io.legado.app.core.host.inkgranule.InkgranuleHost
import io.legado.app.core.host.inkgranule.InkgranuleMark
import io.legado.app.core.host.inkgranule.InkgranuleStage
import io.legado.app.core.host.inkgranule.InkgranuleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨粒状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgranuleHostTest {

    @Test
    fun `fresh host starts empty with zero fineness and not needing more grind`() {
        val h = InkgranuleHost()
        assertEquals(InkgranuleStage.Empty, h.stage)
        assertEquals(0f, h.state.fineness, 1e-4f)
        assertFalse(h.state.grindMore)
    }

    @Test
    fun `set grind seeds condition and lands ready`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        assertEquals(InkgranuleStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.grindMin, 1e-4f)
        // fineness=20/45×0.7+0×0.6≈0.3111（Host.kt:210-212）；<0.5 判 grindMore
        assertEquals(0.3111f, h.state.fineness, 1e-4f)
        assertTrue(h.state.grindMore)
    }

    @Test
    fun `grind below zero clamps to zero and counts clamped`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(-5f))
        assertEquals(0f, h.state.spec.grindMin, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkgranuleMark.CLAMPED, h.lastMark)
        assertEquals(InkgranuleStage.Degraded, h.stage)
    }

    @Test
    fun `grind above sixty clamps to sixty`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(90f))
        assertEquals(60f, h.state.spec.grindMin, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue below zero clamps to zero`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        h.dispatch(InkgranuleEvent.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue above half clamps to half`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        h.dispatch(InkgranuleEvent.SetGlue(0.8f))
        assertEquals(0.5f, h.state.spec.glueRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero grind and zero glue needs more and counts grind more`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(0f))
        h.dispatch(InkgranuleEvent.SetGlue(0f))
        assertEquals(0f, h.state.fineness, 1e-4f)
        assertTrue(h.state.grindMore)
        assertEquals(1, h.stats.grindMoreCount)
        assertEquals(InkgranuleMark.GRIND_MORE, h.lastMark)
        assertEquals(InkgranuleStage.Degraded, h.stage)
    }

    @Test
    fun `full grind with rich glue reaches full fineness`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(45f))
        h.dispatch(InkgranuleEvent.SetGlue(0.5f))
        assertEquals(1f, h.state.fineness, 1e-4f)
        assertFalse(h.state.grindMore)
        assertEquals(InkgranuleStage.Ready, h.stage)
    }

    @Test
    fun `long grind alone stays fine`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(45f))
        h.dispatch(InkgranuleEvent.SetGlue(0f))
        assertEquals(0.7f, h.state.fineness, 1e-4f)
        assertFalse(h.state.grindMore)
    }

    @Test
    fun `fineness exactly half does not need more grind`() {
        val h = InkgranuleHost()
        // 22.5 / 45 × 0.7 + 0.25 × 0.6 = 0.5，恰等于阈值，严格小于才需再研。
        h.dispatch(InkgranuleEvent.SetGrind(22.5f))
        h.dispatch(InkgranuleEvent.SetGlue(0.25f))
        assertFalse(h.state.grindMore)
        assertEquals(0.5f, h.state.fineness, 1e-4f)
    }

    @Test
    fun `repeating same grind and glue is idempotent`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        h.dispatch(InkgranuleEvent.SetGlue(0.2f))
        h.dispatch(InkgranuleEvent.SetGlue(0.2f))
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkgranuleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set glue before grind is rejected and stays empty`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGlue(0.2f))
        assertEquals(InkgranuleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgranuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite grind enters failed and later events are rejected`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(Float.POSITIVE_INFINITY))
        assertEquals(InkgranuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgranuleEvent.SetGlue(0.2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgranuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        h.dispatch(InkgranuleEvent.SetGlue(0.2f))
        h.dispatch(InkgranuleEvent.Reset)
        assertEquals(InkgranuleStage.Empty, h.stage)
        assertEquals(0f, h.state.fineness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(90f))
        h.dispatch(InkgranuleEvent.SetGrind(90f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkgranuleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names grind field`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("时长"))
    }

    @Test
    fun `failed reason names glue field`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(20f))
        h.dispatch(InkgranuleEvent.SetGlue(Float.NaN))
        assertEquals(InkgranuleStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("胶重比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(Float.NaN))
        h.dispatch(InkgranuleEvent.Reset)
        assertEquals(InkgranuleStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgranuleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second grind dispatch does not double count grind more`() {
        val h = InkgranuleHost()
        h.dispatch(InkgranuleEvent.SetGrind(0f))
        h.dispatch(InkgranuleEvent.SetGlue(0f))
        assertEquals(1, h.stats.grindMoreCount)
        h.dispatch(InkgranuleEvent.SetGrind(5f))
        assertEquals(1, h.stats.grindMoreCount)
    }
}
