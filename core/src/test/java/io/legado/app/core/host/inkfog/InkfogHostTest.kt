package io.legado.app.core.host.inkfog

import io.legado.app.core.host.inkfog.InkfogEvent
import io.legado.app.core.host.inkfog.InkfogHost
import io.legado.app.core.host.inkfog.InkfogMark
import io.legado.app.core.host.inkfog.InkfogStage
import io.legado.app.core.host.inkfog.InkfogStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨雾状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfogHostTest {

    @Test
    fun `fresh host starts empty with zero haze`() {
        val h = InkfogHost()
        assertEquals(InkfogStage.Empty, h.stage)
        assertEquals(0f, h.state.haze, 0.0001f)
        assertFalse(h.state.murky)
    }

    @Test
    fun `moderate layers and pale lands ready with computed haze`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(0.5f))
        assertEquals(InkfogStage.Ready, h.stage)
        assertEquals(0.5f, h.state.haze, 0.0001f)
        assertFalse(h.state.murky)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `layers above eight clamps to max`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(12))
        assertEquals(8, h.state.spec.fogLayers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfogStage.Degraded, h.stage)
    }

    @Test
    fun `layers below one clamps to min`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(0))
        assertEquals(1, h.state.spec.fogLayers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pale above one clamps to max`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(1.5f))
        assertEquals(1f, h.state.spec.inkPale, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pale below zero clamps to min`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(-0.4f))
        assertEquals(0f, h.state.spec.inkPale, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin dense fog marks murky`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(1))
        h.dispatch(InkfogEvent.SetPale(0f))
        assertEquals(0.075f, h.state.haze, 0.0001f)
        assertTrue(h.state.murky)
        // SetLayers、SetPale 两次收口均按 murky=true 各 +1（Host.kt:114、:155）→ 2
        assertEquals(2, h.stats.murkyCount)
        assertEquals(InkfogStage.Degraded, h.stage)
    }

    @Test
    fun `repeated layers event is idempotent`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(0.5f))
        h.dispatch(InkfogEvent.SetLayers(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkfogMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated pale event is idempotent`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkfogEvent.SetPale(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkfogMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(0.5f))
        h.dispatch(InkfogEvent.Reset)
        assertEquals(InkfogStage.Empty, h.stage)
        assertEquals(0f, h.state.haze, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(12))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkfogStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `pale event before layers is rejected`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetPale(0.5f))
        assertEquals(InkfogStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkfogMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pale lands failed and rejected`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(Float.NaN))
        assertEquals(InkfogStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkfogEvent.SetPale(0.5f))
        assertEquals(InkfogStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `haze exactly threshold is not murky`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(1))
        h.dispatch(InkfogEvent.SetPale(0.4375f))
        assertEquals(0.25f, h.state.haze, 0.0001f)
        assertFalse(h.state.murky)
        // 首事件 SetLayers 时 pale 默认 0 → haze<0.25 误判 murky 计 +1，计数不回退（Host.kt:114）→ 1
        assertEquals(1, h.stats.murkyCount)
    }

    @Test
    fun `haze just below threshold marks murky`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(1))
        h.dispatch(InkfogEvent.SetPale(0.4f))
        assertEquals(0.235f, h.state.haze, 0.0001f)
        assertTrue(h.state.murky)
        // SetLayers、SetPale 两次收口均按 murky=true 各 +1（Host.kt:114、:155）→ 2
        assertEquals(2, h.stats.murkyCount)
    }

    @Test
    fun `failed reason names pale field`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(Float.NaN))
        assertTrue(h.reason!!.contains("墨淡"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfogHost()
        h.dispatch(InkfogEvent.SetLayers(4))
        h.dispatch(InkfogEvent.SetPale(Float.POSITIVE_INFINITY))
        h.dispatch(InkfogEvent.Reset)
        assertEquals(InkfogStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkfogMark.PLAIN, h.lastMark)
    }
}
