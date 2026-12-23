package io.legado.app.core.host.volumetristate

import io.legado.app.core.host.volumetristate.VolumeEvent
import io.legado.app.core.host.volumetristate.VolumeMark
import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.core.host.volumetristate.VolumeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 喇叭三态状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏行为即变红。
 */
class VolumeTriStateHostTest {

    private fun host() = VolumeTriStateHost()

    @Test
    fun `default mode full with bgm below sfx`() {
        val h = host()
        assertEquals(VolumeMode.FULL, h.state.mode)
        assertEquals(VolumeTriStateHost.BGM_FULL, h.state.bgmGain, 1e-6f)
        assertEquals(VolumeTriStateHost.SFX_FULL, h.state.sfxGain, 1e-6f)
        assertFalse(h.state.userMusicActive)
    }

    @Test
    fun `toggle cycles full sfx muted full clockwise`() {
        val h = host()
        h.dispatch(VolumeEvent.Toggle)
        assertEquals(VolumeMode.SFX_ONLY, h.state.mode)
        h.dispatch(VolumeEvent.Toggle)
        assertEquals(VolumeMode.MUTED, h.state.mode)
        h.dispatch(VolumeEvent.Toggle)
        assertEquals(VolumeMode.FULL, h.state.mode)
    }

    @Test
    fun `sfx only mutes bgm keeps sfx`() {
        val h = host()
        h.dispatch(VolumeEvent.SetMode(VolumeMode.SFX_ONLY))
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        assertEquals(VolumeTriStateHost.SFX_FULL, h.state.sfxGain, 1e-6f)
    }

    @Test
    fun `muted silences both gains`() {
        val h = host()
        h.dispatch(VolumeEvent.SetMode(VolumeMode.MUTED))
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        assertEquals(0f, h.state.sfxGain, 1e-6f)
    }

    @Test
    fun `invariant bgm never exceeds sfx across modes`() {
        val h = host()
        listOf(VolumeMode.FULL, VolumeMode.SFX_ONLY, VolumeMode.MUTED).forEach { mode ->
            h.dispatch(VolumeEvent.SetMode(mode))
            assertTrue(h.state.bgmGain <= h.state.sfxGain)
            assertTrue(h.state.bgmGain in 0f..1f)
            assertTrue(h.state.sfxGain in 0f..1f)
        }
    }

    @Test
    fun `user music active zeros bgm and returning to full does not lift it`() {
        val h = host()
        h.dispatch(VolumeEvent.UserMusic(true))
        assertEquals(true, h.state.userMusicActive)
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        h.dispatch(VolumeEvent.SetMode(VolumeMode.SFX_ONLY))
        h.dispatch(VolumeEvent.SetMode(VolumeMode.FULL))
        // 专测：切回 FULL 不得把 bgmGain 抬回；用户音乐在响这一事实也不改写。
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        assertEquals(true, h.state.userMusicActive)
    }

    @Test
    fun `suppress bgm zeros it and restore recovers in full without user music`() {
        val h = host()
        h.dispatch(VolumeEvent.SuppressBgm(1000L))
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        assertEquals(VolumeMark.SUPPRESSED, h.lastMark)
        h.dispatch(VolumeEvent.Restore)
        assertEquals(VolumeTriStateHost.BGM_FULL, h.state.bgmGain, 1e-6f)
        assertEquals(VolumeMark.RESTORED, h.lastMark)
    }

    @Test
    fun `restore does not recover bgm while muted or user music active`() {
        val muted = host()
        muted.dispatch(VolumeEvent.SetMode(VolumeMode.MUTED))
        muted.dispatch(VolumeEvent.SuppressBgm(1000L))
        muted.dispatch(VolumeEvent.Restore)
        assertEquals(0f, muted.state.bgmGain, 1e-6f)

        val music = host()
        music.dispatch(VolumeEvent.UserMusic(true))
        music.dispatch(VolumeEvent.SuppressBgm(1000L))
        music.dispatch(VolumeEvent.Restore)
        assertEquals(0f, music.state.bgmGain, 1e-6f)
    }

    @Test
    fun `persist round trip restores equal state`() {
        val h = host()
        h.dispatch(VolumeEvent.SetMode(VolumeMode.SFX_ONLY))
        h.dispatch(VolumeEvent.UserMusic(true))
        val map = h.toPersist()
        val restored = host().fromPersist(map)
        assertEquals(h.state.mode, restored.mode)
        assertEquals(h.state.bgmGain, restored.bgmGain, 1e-6f)
        assertEquals(h.state.sfxGain, restored.sfxGain, 1e-6f)
        assertEquals(h.state.userMusicActive, restored.userMusicActive)
    }

    @Test
    fun `from persist illegal mode falls back fallback without throwing`() {
        val h = host()
        val map = mapOf("mode" to "LOUD", "bgmGain" to "0.6", "sfxGain" to "1.0", "userMusicActive" to "false")
        val restored = h.fromPersist(map, VolumeMode.SFX_ONLY)
        assertEquals(VolumeMode.SFX_ONLY, restored.mode)
        assertEquals(VolumeMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `from persist missing keys falls back and settles degraded`() {
        val h = host()
        val restored = h.fromPersist(emptyMap())
        assertEquals(VolumeMode.FULL, restored.mode)
        assertEquals(VolumeStage.Degraded, h.stage)
        assertEquals(VolumeMark.INVALID, h.lastMark)
    }

    @Test
    fun `from persist contradictory gains settles failed`() {
        val h = host()
        val map = mapOf("mode" to "FULL", "bgmGain" to "0.9", "sfxGain" to "0.1", "userMusicActive" to "false")
        h.fromPersist(map)
        assertEquals(VolumeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `user music false restores bgm in full`() {
        val h = host()
        h.dispatch(VolumeEvent.UserMusic(true))
        assertEquals(0f, h.state.bgmGain, 1e-6f)
        h.dispatch(VolumeEvent.UserMusic(false))
        assertEquals(VolumeTriStateHost.BGM_FULL, h.state.bgmGain, 1e-6f)
    }
}
