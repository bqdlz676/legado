package io.legado.app.core.host.readingbower

import io.legado.app.core.host.readingbower.ReadingbowerEvent
import io.legado.app.core.host.readingbower.ReadingbowerHost
import io.legado.app.core.host.readingbower.ReadingbowerMark
import io.legado.app.core.host.readingbower.ReadingbowerStage
import io.legado.app.core.host.readingbower.ReadingbowerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读凉棚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbowerHostTest {

    @Test
    fun `fresh host starts empty with zero shadow and no stuffy`() {
        val h = ReadingbowerHost()
        assertEquals(ReadingbowerStage.Empty, h.stage)
        assertEquals(0f, h.state.shadow, 1e-4f)
        assertFalse(h.state.stuffy)
        assertEquals(300f, h.state.spec.frameHeightDp, 1e-4f)
        assertEquals(0f, h.state.spec.shadeRatio, 1e-4f)
    }

    @Test
    fun `set frame seeds condition and lands ready`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        assertEquals(ReadingbowerStage.Ready, h.stage)
        assertEquals(700f, h.state.spec.frameHeightDp, 1e-4f)
        assertEquals(0.3f, h.state.shadow, 1e-4f)
    }

    @Test
    fun `frame out of range clamps to bounds`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(100f))
        assertEquals(300f, h.state.spec.frameHeightDp, 1e-4f)
        h.dispatch(ReadingbowerEvent.SetFrame(1500f))
        assertEquals(1200f, h.state.spec.frameHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingbowerMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `shade out of range clamps to bounds`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        h.dispatch(ReadingbowerEvent.SetShade(-0.2f))
        assertEquals(0f, h.state.spec.shadeRatio, 1e-4f)
        h.dispatch(ReadingbowerEvent.SetShade(1.2f))
        assertEquals(1f, h.state.spec.shadeRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low frame with heavy shade flags stuffy and counts it`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        assertEquals(0.8364f, h.state.shadow, 1e-4f)
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingbowerMark.STUFFY, h.lastMark)
        assertEquals(ReadingbowerStage.Degraded, h.stage)
    }

    @Test
    fun `set shade before frame set is rejected and stays empty`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertEquals(ReadingbowerStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbowerMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.shadeRatio, 1e-4f)
    }

    @Test
    fun `repeating same frame and shade is idempotent and keeps state`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingbowerMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.shadeRatio, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(100f))
        h.dispatch(ReadingbowerEvent.SetFrame(100f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `heavy shade on tall frame does not stuffy`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(600f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        assertFalse(h.state.stuffy)
        assertEquals(0, h.stats.stuffyCount)
    }

    @Test
    fun `shade at exactly ninety percent does not stuffy on low frame`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.9f))
        assertFalse(h.state.stuffy)
        assertEquals(0, h.stats.stuffyCount)
    }

    @Test
    fun `shadow blends shade and frame terms`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertEquals(0.65f, h.state.shadow, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        h.dispatch(ReadingbowerEvent.Reset)
        assertEquals(ReadingbowerStage.Empty, h.stage)
        assertFalse(h.state.stuffy)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite frame enters failed and later events are rejected`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(Float.POSITIVE_INFINITY))
        assertEquals(ReadingbowerStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbowerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(100f))
        h.dispatch(ReadingbowerEvent.SetFrame(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingbowerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(700f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stuffy clears when frame raised`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        assertTrue(h.state.stuffy)
        h.dispatch(ReadingbowerEvent.SetFrame(600f))
        assertFalse(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingbowerStage.Degraded, h.stage)
    }

    @Test
    fun `stuffy persists across second legal submit and counts once`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        assertTrue(h.state.stuffy)
        h.dispatch(ReadingbowerEvent.SetFrame(450f))
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
    }

    @Test
    fun `stuffy re-entry after clear counts a second transition`() {
        val h = ReadingbowerHost()
        h.dispatch(ReadingbowerEvent.SetFrame(400f))
        h.dispatch(ReadingbowerEvent.SetShade(0.95f))
        h.dispatch(ReadingbowerEvent.SetShade(0.5f))
        assertFalse(h.state.stuffy)
        h.dispatch(ReadingbowerEvent.SetShade(0.97f))
        assertTrue(h.state.stuffy)
        assertEquals(2, h.stats.stuffyCount)
    }
}
