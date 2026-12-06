package io.legado.app.core.host.audiobar

import io.legado.app.core.host.audiobar.AudioEvent
import io.legado.app.core.host.audiobar.AudioMark
import io.legado.app.core.host.audiobar.AudioStage
import io.legado.app.core.host.audiobar.TrackStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配乐播放条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AudioBarHostTest {

    private fun host() = AudioBarHost()

    @Test
    fun `initial empty not playing with zero progress`() {
        val h = host()
        assertFalse(h.state.playing)
        assertEquals(0L, h.state.progressMs)
        assertEquals(0L, h.state.durationMs)
        assertEquals(TrackStage.DEPLOY, h.state.stage)
        assertEquals(AudioStage.Empty, h.stage)
    }

    @Test
    fun `play with loaded duration starts playing`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        assertTrue(h.state.playing)
        assertEquals(AudioStage.Ready, h.stage)
    }

    @Test
    fun `pause stops playback`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        h.dispatch(AudioEvent.Pause)
        assertFalse(h.state.playing)
        assertEquals(AudioMark.PAUSED, h.lastMark)
    }

    @Test
    fun `set stage resets progress and keeps playing`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        h.dispatch(AudioEvent.Progress(400L))
        h.dispatch(AudioEvent.SetStage(TrackStage.BATTLE))
        assertEquals(0L, h.state.progressMs)
        assertTrue(h.state.playing)
        assertEquals(TrackStage.BATTLE, h.state.stage)
    }

    @Test
    fun `seek clamps above duration and counts clamped`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Seek(1200L))
        assertEquals(1000L, h.state.progressMs)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(AudioMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `seek clamps negative to zero`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Seek(-50L))
        assertEquals(0L, h.state.progressMs)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `duck true sets flag and keeps playing`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        h.dispatch(AudioEvent.Duck(on = true))
        assertTrue(h.state.ducked)
        assertTrue(h.state.playing)
        assertEquals(AudioMark.DUCKED, h.lastMark)
    }

    @Test
    fun `duck false clears flag`() {
        val h = host()
        h.dispatch(AudioEvent.Duck(on = true))
        h.dispatch(AudioEvent.Duck(on = false))
        assertFalse(h.state.ducked)
    }

    @Test
    fun `progress beyond duration pauses and counts finished`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        h.dispatch(AudioEvent.Seek(800L))
        h.setDuration(500L)
        assertFalse(h.state.playing)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(AudioMark.FINISHED, h.lastMark)
    }

    @Test
    fun `play without duration counts finished and stays paused`() {
        val h = host()
        h.dispatch(AudioEvent.Play)
        assertFalse(h.state.playing)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(AudioMark.FINISHED, h.lastMark)
    }

    @Test
    fun `negative seek never yields negative progress`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Seek(-999L))
        assertTrue(h.state.progressMs >= 0L)
        assertEquals(0L, h.state.progressMs)
    }

    @Test
    fun `illegal stage name falls back deploy and counts invalid`() {
        val h = host()
        h.setStageName("NINTH")
        assertEquals(TrackStage.DEPLOY, h.state.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(AudioMark.INVALID, h.lastMark)
    }

    @Test
    fun `valid stage name switches stage`() {
        val h = host()
        h.setStageName("FINALE")
        assertEquals(TrackStage.FINALE, h.state.stage)
        assertEquals(0L, h.state.progressMs)
    }

    @Test
    fun `set duration loads track and leaves ready`() {
        val h = host()
        h.setDuration(1000L)
        assertEquals(1000L, h.state.durationMs)
        assertEquals(AudioStage.Ready, h.stage)
    }

    @Test
    fun `clamped progress settles degraded`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Seek(2000L))
        assertEquals(AudioStage.Degraded, h.stage)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        h.setDuration(1000L)
        h.dispatch(AudioEvent.Play)
        h.dispatch(AudioEvent.Duck(on = true))
        h.dispatch(AudioEvent.Reset)
        assertFalse(h.state.playing)
        assertEquals(0L, h.state.progressMs)
        assertEquals(0L, h.state.durationMs)
        assertFalse(h.state.ducked)
        assertEquals(AudioStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.setDuration(1000L)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }
}
