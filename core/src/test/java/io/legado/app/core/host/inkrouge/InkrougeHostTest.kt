package io.legado.app.core.host.inkrouge

import io.legado.app.core.host.inkrouge.InkrougeEvent
import io.legado.app.core.host.inkrouge.InkrougeHost
import io.legado.app.core.host.inkrouge.InkrougeMark
import io.legado.app.core.host.inkrouge.InkrougeStage
import io.legado.app.core.host.inkrouge.InkrougeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胭脂墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkrougeHostTest {

    @Test
    fun `fresh host is empty with zero vividness`() {
        val h = InkrougeHost()
        assertEquals(InkrougeStage.Empty, h.stage)
        assertEquals(0f, h.state.vividness, 1e-6f)
        assertFalse(h.state.sluggish)
    }

    @Test
    fun `set cinnabar lands ready with stored ratio`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        assertEquals(InkrougeStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.cinnabarRatio, 1e-6f)
    }

    @Test
    fun `glue before cinnabar is rejected`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetGlue(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrougeMark.REJECTED, h.lastMark)
        assertEquals(InkrougeStage.Empty, h.stage)
    }

    @Test
    fun `cinnabar below lower bound clamps to zero`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(-0.2f))
        assertEquals(0f, h.state.spec.cinnabarRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkrougeMark.CLAMPED, h.lastMark)
        assertEquals(InkrougeStage.Degraded, h.stage)
    }

    @Test
    fun `cinnabar above upper bound clamps to one`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(1.3f))
        assertEquals(1f, h.state.spec.cinnabarRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue below lower bound clamps to zero`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueConcentration, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkrougeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `glue above upper bound clamps to one`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(1.3f))
        assertEquals(1f, h.state.spec.glueConcentration, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue above point eight flags sluggish`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.9f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
        assertEquals(InkrougeMark.SLUGGISH, h.lastMark)
        assertEquals(InkrougeStage.Degraded, h.stage)
    }

    @Test
    fun `glue at point eight does not sluggish`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.8f))
        assertFalse(h.state.sluggish)
        assertEquals(0, h.stats.sluggishCount)
        assertEquals(InkrougeStage.Ready, h.stage)
    }

    @Test
    fun `vividness formula matches manual value`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.5f))
        assertEquals(0.5f, h.state.vividness, 1e-6f)
    }

    @Test
    fun `same cinnabar and glue repeated is idempotent`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.5f))
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkrougeMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite cinnabar fails to failed`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(Float.NaN))
        assertEquals(InkrougeStage.Failed, h.stage)
        assertEquals(InkrougeMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `non finite glue fails to failed`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(InkrougeStage.Failed, h.stage)
        assertEquals(InkrougeMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(Float.NaN))
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrougeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.5f))
        h.dispatch(InkrougeEvent.Reset)
        assertEquals(InkrougeStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.cinnabarRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkrougeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `cinnabar event does not double count sluggish`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(0.9f))
        h.dispatch(InkrougeEvent.SetCinnabar(0.6f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
    }

    @Test
    fun `failed reason names cinnabar field`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(Float.NaN))
        assertTrue(h.reason!!.contains("朱砂"))
    }

    @Test
    fun `failed reason names glue field`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(0.5f))
        h.dispatch(InkrougeEvent.SetGlue(Float.NaN))
        assertTrue(h.reason!!.contains("胶浓度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkrougeHost()
        h.dispatch(InkrougeEvent.SetCinnabar(Float.POSITIVE_INFINITY))
        h.dispatch(InkrougeEvent.Reset)
        assertEquals(InkrougeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkrougeMark.PLAIN, h.lastMark)
    }
}
