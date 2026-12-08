package io.legado.app.core.host.shelfcymatium5

import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Event
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Host
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Mark
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Stage
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波状檐口状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfcymatium5HostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and not noisy`() {
        val h = Shelfcymatium5Host()
        assertEquals(Shelfcymatium5Stage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-6f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `set wave lands ready with configured wave`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        assertEquals(Shelfcymatium5Stage.Ready, h.stage)
        assertEquals(16, h.state.spec.waveMm)
    }

    @Test
    fun `full wave and short pitch computes full rhythm`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(30))
        h.dispatch(Shelfcymatium5Event.SetPitch(10))
        assertEquals(1f, h.state.rhythm, 1e-6f)
        // 判据④：波距 30>24 判 noisy 置 degraded（主件 Shelfcymatium5Host.kt:139、146-147），stage 落 Degraded。
        assertEquals(Shelfcymatium5Stage.Degraded, h.stage)
    }

    @Test
    fun `min wave and long pitch computes low rhythm`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(2))
        h.dispatch(Shelfcymatium5Event.SetPitch(120))
        assertEquals(0.0333f, h.state.rhythm, 1e-3f)
    }

    @Test
    fun `mid wave and mid pitch computes halfish rhythm`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        h.dispatch(Shelfcymatium5Event.SetPitch(65))
        assertEquals(0.5167f, h.state.rhythm, 1e-3f)
    }

    @Test
    fun `wave below two and above thirty both clamp`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(-1))
        assertEquals(2, h.state.spec.waveMm)
        h.dispatch(Shelfcymatium5Event.SetWave(31))
        assertEquals(30, h.state.spec.waveMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfcymatium5Stage.Degraded, h.stage)
    }

    @Test
    fun `pitch below ten and above one twenty both clamp`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        h.dispatch(Shelfcymatium5Event.SetPitch(5))
        assertEquals(10, h.state.spec.pitchMm)
        h.dispatch(Shelfcymatium5Event.SetPitch(130))
        assertEquals(120, h.state.spec.pitchMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wave above twenty four marks noisy and counts`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(25))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(Shelfcymatium5Stage.Degraded, h.stage)
        assertEquals(Shelfcymatium5Mark.NOISY, h.lastMark)
    }

    @Test
    fun `pitch event keeps noisy mark without double count`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(25))
        assertTrue(h.state.noisy)
        h.dispatch(Shelfcymatium5Event.SetPitch(30))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
    }

    @Test
    fun `wave at twenty four stays not noisy`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(24))
        assertFalse(h.state.noisy)
        assertEquals(0, h.stats.noisyCount)
    }

    @Test
    fun `repeated same wave is idempotent and state unchanged`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        h.dispatch(Shelfcymatium5Event.SetPitch(65))
        val before = h.state.rhythm
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfcymatium5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.rhythm, 1e-6f)
        assertEquals(16, h.state.spec.waveMm)
    }

    @Test
    fun `repeated same pitch is idempotent`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(16))
        h.dispatch(Shelfcymatium5Event.SetPitch(65))
        h.dispatch(Shelfcymatium5Event.SetPitch(65))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(65, h.state.spec.pitchMm)
    }

    @Test
    fun `pitch before wave is rejected and stays empty`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetPitch(65))
        assertEquals(Shelfcymatium5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfcymatium5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(-1))
        h.dispatch(Shelfcymatium5Event.SetPitch(130))
        h.dispatch(Shelfcymatium5Event.Reset)
        assertEquals(Shelfcymatium5Stage.Empty, h.stage)
        assertEquals(2, h.state.spec.waveMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfcymatium5Host()
        h.dispatch(Shelfcymatium5Event.SetWave(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfcymatium5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
