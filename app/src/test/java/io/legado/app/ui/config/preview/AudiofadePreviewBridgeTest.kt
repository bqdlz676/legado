package io.legado.app.ui.config.preview

import io.legado.app.core.host.audiofade.FadeMark
import io.legado.app.core.host.audiofade.FadeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡入淡出包络桥单测：经 [AudiofadePreviewBridge] 对 core `audiofade` Host 做断言，
 * 覆盖初始空态 / 保持段取样 / 越界夹紧 / 非法包络 / 未定义包络取样 / 复位。
 * 增益数值按 core 包络口径手算得出；改坏行为即变红，不做子串放宽。
 */
class AudiofadePreviewBridgeTest {

    private fun bridge() = AudiofadePreviewBridge()

    private fun defineSample(bridge: AudiofadePreviewBridge) {
        val env = AudiofadePreviewBridge.SampleEnvelope
        bridge.define(env.fadeInStartMs, env.fadeInEndMs, env.fadeOutStartMs, env.fadeOutEndMs)
    }

    @Test
    fun `initial snapshot has no envelope and zero gain`() {
        val view = bridge().snapshot()
        assertNull(view.envelope)
        assertEquals(0, view.gain)
        assertFalse(view.configured)
        assertTrue(view.samples.isEmpty())
        assertEquals(FadeStage.Empty, view.stage)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `probe hold segment keeps full gain`() {
        val bridge = bridge()
        defineSample(bridge)
        bridge.probe(nowMs = 1_500L)
        val view = bridge.snapshot()
        assertEquals(1_000, view.gain)
        assertEquals(FadeMark.HOLD, view.lastMark)
        assertEquals(FadeStage.Ready, view.stage)
        assertEquals(1, view.stats.holdCount)
        assertEquals(1, view.samples.size)
    }

    @Test
    fun `probe mid fade in yields half gain`() {
        val bridge = bridge()
        defineSample(bridge)
        bridge.probe(nowMs = 500L)
        val view = bridge.snapshot()
        assertEquals(500, view.gain)
        assertEquals(FadeMark.RAMP, view.lastMark)
        assertEquals(1, view.stats.rampCount)
    }

    @Test
    fun `probe out of envelope clamps to zero and degrades stage`() {
        val bridge = bridge()
        defineSample(bridge)
        bridge.probe(nowMs = 3_100L)
        val view = bridge.snapshot()
        assertEquals(0, view.gain)
        assertEquals(FadeMark.CLAMPED, view.lastMark)
        assertEquals(FadeStage.Degraded, view.stage)
        assertEquals(1, view.stats.clampedCount)
    }

    @Test
    fun `invalid envelope order fails with reason and counts invalid`() {
        val bridge = bridge()
        bridge.define(
            fadeInStartMs = 800L,
            fadeInEndMs = 100L,
            fadeOutStartMs = 2_000L,
            fadeOutEndMs = 3_000L,
        )
        val view = bridge.snapshot()
        assertEquals(FadeStage.Failed, view.stage)
        assertEquals(FadeMark.INVALID, view.lastMark)
        assertTrue(view.reason?.isNotBlank() == true)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `probe before envelope defined stays off with hint`() {
        val bridge = bridge()
        bridge.probe(nowMs = 100L)
        val view = bridge.snapshot()
        assertEquals(0, view.gain)
        assertEquals(FadeMark.OFF, view.lastMark)
        assertEquals("no-envelope", view.lastHint)
    }

    @Test
    fun `reset clears envelope probe log and returns empty`() {
        val bridge = bridge()
        defineSample(bridge)
        bridge.probe(nowMs = 1_500L)
        bridge.reset()
        val view = bridge.snapshot()
        assertNull(view.envelope)
        assertTrue(view.samples.isEmpty())
        assertEquals(FadeStage.Empty, view.stage)
        assertEquals(0, view.gain)
    }
}
