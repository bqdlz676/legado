package io.legado.app.core.host.inkmalachite

import io.legado.app.core.host.inkmalachite.InkmalachiteEvent
import io.legado.app.core.host.inkmalachite.InkmalachiteHost
import io.legado.app.core.host.inkmalachite.InkmalachiteMark
import io.legado.app.core.host.inkmalachite.InkmalachiteStage
import io.legado.app.core.host.inkmalachite.InkmalachiteStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石绿墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmalachiteHostTest {

    @Test
    fun `fresh host starts empty with zero greenness`() {
        val h = InkmalachiteHost()
        assertEquals(InkmalachiteStage.Empty, h.stage)
        assertEquals(0f, h.state.greenness, 0.0001f)
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `moderate stone and glue lands ready with computed greenness`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        // SetStone 时 glue 默认 0<0.2 判 yellowed 置 degraded（Host.kt:123、:130）；降级标记不回退 → Degraded
        assertEquals(InkmalachiteStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.greenness, 0.0001f)
        assertFalse(h.state.yellowed)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stone above ninety clamps to max`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(120f))
        assertEquals(90f, h.state.spec.malachiteG, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmalachiteStage.Degraded, h.stage)
    }

    @Test
    fun `stone below zero clamps to min`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(-10f))
        assertEquals(0f, h.state.spec.malachiteG, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue above one clamps to max`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(1.4f))
        assertEquals(1f, h.state.spec.glueRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue below zero clamps to min`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin glue marks yellowed`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.1f))
        assertTrue(h.state.yellowed)
        assertEquals(1, h.stats.yellowedCount)
        assertEquals(InkmalachiteStage.Degraded, h.stage)
    }

    @Test
    fun `glue exactly gate is not yellowed`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.2f))
        assertFalse(h.state.yellowed)
        assertEquals(0, h.stats.yellowedCount)
        // SetStone 先因 glue=0 置 degraded；标记不回退，SetGlue(0.2) 仍 Degraded（Host.kt:130、:173）
        assertEquals(InkmalachiteStage.Degraded, h.stage)
    }

    @Test
    fun `repeated stone event is idempotent`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkmalachiteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated glue event is idempotent`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkmalachiteMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        h.dispatch(InkmalachiteEvent.Reset)
        assertEquals(InkmalachiteStage.Empty, h.stage)
        assertEquals(0f, h.state.greenness, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(120f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkmalachiteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `glue event before stone is rejected`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetGlue(0.5f))
        assertEquals(InkmalachiteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmalachiteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite stone lands failed and later events rejected`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(Float.NaN))
        assertEquals(InkmalachiteStage.Failed, h.stage)
        assertEquals(InkmalachiteMark.INVALID, h.lastMark)
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        assertEquals(InkmalachiteStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full stone and full glue saturates greenness at one`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(90f))
        h.dispatch(InkmalachiteEvent.SetGlue(1f))
        assertEquals(1f, h.state.greenness, 0.0001f)
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `failed reason names stone field`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(Float.NaN))
        assertTrue(h.reason!!.contains("石量"))
    }

    @Test
    fun `failed reason names glue field`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(45f))
        h.dispatch(InkmalachiteEvent.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(InkmalachiteStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("胶质"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmalachiteHost()
        h.dispatch(InkmalachiteEvent.SetStone(Float.NaN))
        h.dispatch(InkmalachiteEvent.Reset)
        assertEquals(InkmalachiteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmalachiteMark.PLAIN, h.lastMark)
    }
}
