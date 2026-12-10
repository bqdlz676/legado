package io.legado.app.core.host.inkterreverte

import io.legado.app.core.host.inkterreverte.InkterreverteEvent
import io.legado.app.core.host.inkterreverte.InkterreverteHost
import io.legado.app.core.host.inkterreverte.InkterreverteMark
import io.legado.app.core.host.inkterreverte.InkterreverteStage
import io.legado.app.core.host.inkterreverte.InkterreverteStats
import io.legado.app.core.host.inkterreverte.TerreverteSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绿土墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkterreverteHostTest {

    @Test
    fun `fresh host starts empty with zero undertone and no yellowing`() {
        val h = InkterreverteHost()
        assertEquals(InkterreverteStage.Empty, h.stage)
        assertEquals(0f, h.state.undertone, 1e-4f)
        assertFalse(h.state.yellowed)
        assertEquals(0f, h.state.spec.glauconiteRatio, 1e-4f)
        assertEquals(0, h.state.spec.grindMinutes)
    }

    @Test
    fun `set ratio seeds condition and lands ready`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        assertEquals(InkterreverteStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.glauconiteRatio, 1e-4f)
        assertEquals(0.3f, h.state.undertone, 1e-4f)
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `grind minutes blend into undertone`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(60))
        assertEquals(0.5f, h.state.undertone, 1e-4f)
    }

    @Test
    fun `ratio out of range clamps to bounds`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(-0.2f))
        assertEquals(0f, h.state.spec.glauconiteRatio, 1e-4f)
        h.dispatch(InkterreverteEvent.SetGlauconite(1.5f))
        assertEquals(1f, h.state.spec.glauconiteRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkterreverteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `minutes out of range clamps to bounds`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(-5))
        assertEquals(0, h.state.spec.grindMinutes)
        h.dispatch(InkterreverteEvent.SetMinutes(150))
        assertEquals(120, h.state.spec.grindMinutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `minutes over ninety flag yellowing and count it`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(95))
        assertTrue(h.state.yellowed)
        assertEquals(1, h.stats.yellowedCount)
        assertEquals(InkterreverteMark.YELLOWED, h.lastMark)
        assertEquals(InkterreverteStage.Degraded, h.stage)
    }

    @Test
    fun `minutes exactly ninety does not yellow`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(90))
        assertFalse(h.state.yellowed)
        assertEquals(0, h.stats.yellowedCount)
    }

    @Test
    fun `set minutes before ratio is rejected and stays empty`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetMinutes(30))
        assertEquals(InkterreverteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkterreverteMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.grindMinutes)
    }

    @Test
    fun `repeating same ratio and minutes is idempotent`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(60))
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetMinutes(60))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkterreverteMark.IDEMPOTENT, h.lastMark)
        assertEquals(60, h.state.spec.grindMinutes)
    }

    @Test
    fun `resubmitting a clamped ratio still counts clamped not idempotent`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(-0.2f))
        h.dispatch(InkterreverteEvent.SetGlauconite(-0.2f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `max terms reach full undertone`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(1f))
        h.dispatch(InkterreverteEvent.SetMinutes(120))
        assertEquals(1f, h.state.undertone, 1e-4f)
        assertTrue(h.state.yellowed)
    }

    @Test
    fun `min terms keep minimal undertone`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0f))
        h.dispatch(InkterreverteEvent.SetMinutes(0))
        assertEquals(0f, h.state.undertone, 1e-4f)
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.8f))
        h.dispatch(InkterreverteEvent.SetMinutes(100))
        h.dispatch(InkterreverteEvent.Reset)
        assertEquals(InkterreverteStage.Empty, h.stage)
        assertFalse(h.state.yellowed)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite ratio enters failed and later events are rejected`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(Float.NaN))
        assertEquals(InkterreverteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkterreverteEvent.SetMinutes(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkterreverteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(0.5f))
        h.dispatch(InkterreverteEvent.SetGlauconite(Float.POSITIVE_INFINITY))
        assertEquals(InkterreverteStage.Failed, h.stage)
        h.dispatch(InkterreverteEvent.Reset)
        assertEquals(InkterreverteStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(-0.2f))
        h.dispatch(InkterreverteEvent.SetGlauconite(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkterreverteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(TerreverteSpec(0f, 0), h.state.spec)
    }

    @Test
    fun `failed reason names glauconite field`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(Float.NaN))
        assertTrue(h.reason!!.contains("绿泥比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkterreverteHost()
        h.dispatch(InkterreverteEvent.SetGlauconite(Float.POSITIVE_INFINITY))
        h.dispatch(InkterreverteEvent.Reset)
        assertEquals(InkterreverteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkterreverteMark.PLAIN, h.lastMark)
    }
}
