package io.legado.app.ui.config.readaloud

import io.legado.app.core.host.ttsseek.SeekRange
import io.legado.app.core.host.ttsseek.TtsseekStage
import io.legado.app.ui.config.readaloud.bridge.TtsseekBridge
import io.legado.app.ui.config.readaloud.bridge.seekRangeText
import io.legado.app.ui.config.readaloud.bridge.seekTargetLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读定位桥单测：经 [TtsseekBridge] 对 core `ttsseek` Host 做断言，
 * 覆盖初始空态 / 区间命中 / 越界回退降级 / 非法区间失败 / 未载上下文占位 / 复位。
 * 断言对象为 core 定位快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class TtsseekBridgeTest {

    private fun bridge() = TtsseekBridge()

    private val sampleRanges = listOf(
        SeekRange(paraIndex = 0, sentenceIndex = 0, start = 0, end = 80),
        SeekRange(paraIndex = 0, sentenceIndex = 1, start = 80, end = 160),
        SeekRange(paraIndex = 1, sentenceIndex = 0, start = 160, end = 240),
    )

    @Test
    fun `initial snapshot empty with zero stats`() {
        val view = bridge().snapshot()
        assertTrue(view.ranges.isEmpty())
        assertFalse(view.loaded)
        assertEquals(TtsseekStage.Empty, view.stage)
        assertTrue(view.target.paraIndex < 0)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `load ranges and seek hits target`() {
        val bridge = bridge()
        bridge.loadRanges(sampleRanges)
        bridge.seek(offset = 120, nowMs = 0L)
        val view = bridge.snapshot()
        assertEquals(3, view.ranges.size)
        assertEquals(0, view.target.paraIndex)
        assertEquals(1, view.target.sentenceIndex)
        assertEquals(120, view.target.landedOffset)
        assertFalse(view.target.fallback)
        assertEquals(TtsseekStage.Ready, view.stage)
        assertEquals(1, view.stats.finishedCount)
        assertEquals(3, view.stats.rangeCount)
    }

    @Test
    fun `offset beyond end falls back to last range`() {
        val bridge = bridge()
        bridge.loadRanges(sampleRanges)
        bridge.seek(offset = 300, nowMs = 0L)
        val view = bridge.snapshot()
        assertTrue(view.target.fallback)
        assertEquals(240, view.target.landedOffset)
        assertEquals(TtsseekStage.Degraded, view.stage)
        assertEquals(1, view.stats.fallbackCount)
    }

    @Test
    fun `invalid range fails with reason`() {
        val bridge = bridge()
        bridge.loadRanges(listOf(SeekRange(paraIndex = 0, sentenceIndex = 0, start = 100, end = 80)))
        val view = bridge.snapshot()
        assertEquals(TtsseekStage.Failed, view.stage)
        assertTrue(view.reason.isNotBlank())
        assertEquals("invalid-range", view.lastHint)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `seek before ranges loaded stays placeholder`() {
        val bridge = bridge()
        bridge.seek(offset = 10, nowMs = 0L)
        val view = bridge.snapshot()
        assertFalse(view.loaded)
        assertEquals("no-context", view.lastHint)
        assertEquals(1, view.stats.placeholderCount)
    }

    @Test
    fun `reset clears ranges and target`() {
        val bridge = bridge()
        bridge.loadRanges(sampleRanges)
        bridge.seek(offset = 120, nowMs = 0L)
        bridge.reset()
        val view = bridge.snapshot()
        assertTrue(view.ranges.isEmpty())
        assertFalse(view.loaded)
        assertEquals(TtsseekStage.Empty, view.stage)
        assertTrue(view.target.paraIndex < 0)
    }

    @Test
    fun `target and range text pure functions map state`() {
        val bridge = bridge()
        bridge.loadRanges(sampleRanges)
        bridge.seek(offset = 120, nowMs = 0L)
        val view = bridge.snapshot()
        assertEquals("段 0 · 句 1 · 偏移 120", seekTargetLabel(view.target))
        assertEquals("段 0 · 句 0：0–80", seekRangeText(view.ranges.first()))
    }
}
