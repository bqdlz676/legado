package io.legado.app.ui.config.readaloud

import io.legado.app.core.host.audiobar.AudioMark
import io.legado.app.core.host.audiobar.AudioStage
import io.legado.app.core.host.audiobar.TrackStage
import io.legado.app.ui.config.readaloud.bridge.AudioBarBridge
import io.legado.app.ui.config.readaloud.bridge.barProgressText
import io.legado.app.ui.config.readaloud.bridge.barStageLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读浮条桥单测：经 [AudioBarBridge] 对 core `audiobar` Host 做断言，
 * 覆盖初始空态 / 起播 / 无时长终态 / 越界钳制降级 / 闪避保持播放态 / 非法段落名回落 / 复位。
 * 断言对象为 core 播放条快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class AudioBarBridgeTest {

    private fun bridge() = AudioBarBridge()

    @Test
    fun `initial snapshot empty and not loaded`() {
        val view = bridge().snapshot()
        assertEquals(TrackStage.DEPLOY, view.stage)
        assertFalse(view.playing)
        assertEquals(0L, view.progressMs)
        assertEquals(0L, view.durationMs)
        assertFalse(view.ducked)
        assertEquals(AudioStage.Empty, view.hostStage)
        assertEquals(AudioMark.PLAIN, view.lastMark)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `play with duration sets playing plain`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.play()
        val view = bridge.snapshot()
        assertTrue(view.playing)
        assertEquals(AudioMark.PLAIN, view.lastMark)
        assertEquals(AudioStage.Ready, view.hostStage)
        assertEquals(1, view.stats.eventTotal)
    }

    @Test
    fun `play without duration finishes and stays paused`() {
        val bridge = bridge()
        bridge.play()
        val view = bridge.snapshot()
        assertFalse(view.playing)
        assertEquals(AudioMark.FINISHED, view.lastMark)
        assertEquals("no-duration", view.lastHint)
        assertEquals(1, view.stats.finishedCount)
    }

    @Test
    fun `seek out of bounds clamps and degrades stage`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.seek(15_000L)
        val view = bridge.snapshot()
        assertEquals(10_000L, view.progressMs)
        assertEquals(AudioMark.CLAMPED, view.lastMark)
        assertEquals("seek-clamped", view.lastHint)
        assertEquals(AudioStage.Degraded, view.hostStage)
        assertEquals(1, view.stats.clampedCount)
    }

    @Test
    fun `duck preserves playing state`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.play()
        bridge.duck(on = true)
        val view = bridge.snapshot()
        assertTrue(view.playing)
        assertTrue(view.ducked)
        assertEquals(AudioMark.DUCKED, view.lastMark)
    }

    @Test
    fun `invalid stage name falls back to deploy`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.setStageName("not-a-stage")
        val view = bridge.snapshot()
        assertEquals(TrackStage.DEPLOY, view.stage)
        assertEquals(AudioMark.INVALID, view.lastMark)
        assertEquals("invalid-stage-name", view.lastHint)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `reset returns to initial snapshot`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.play()
        bridge.duck(on = true)
        bridge.reset()
        val view = bridge.snapshot()
        assertFalse(view.playing)
        assertFalse(view.ducked)
        assertEquals(0L, view.durationMs)
        assertEquals(AudioStage.Empty, view.hostStage)
        assertEquals(AudioMark.PLAIN, view.lastMark)
    }

    @Test
    fun `progress text and stage label pure functions map state`() {
        val bridge = bridge()
        bridge.loadDuration(10_000L)
        bridge.seek(3_000L)
        val view = bridge.snapshot()
        val text = barProgressText(
            io.legado.app.core.host.audiobar.AudioState(
                stage = view.stage,
                playing = view.playing,
                progressMs = view.progressMs,
                durationMs = view.durationMs,
                ducked = view.ducked,
            ),
        )
        assertEquals("3000 / 10000 ms", text)
        assertEquals("部署", barStageLabel(TrackStage.DEPLOY))
    }
}
