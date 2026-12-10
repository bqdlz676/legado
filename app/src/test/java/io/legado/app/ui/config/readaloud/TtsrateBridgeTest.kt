package io.legado.app.ui.config.readaloud

import io.legado.app.core.host.ttsrate.RateMark
import io.legado.app.core.host.ttsrate.RateStage
import io.legado.app.ui.config.readaloud.bridge.TtsrateBridge
import io.legado.app.ui.config.readaloud.bridge.dialLabel
import io.legado.app.ui.config.readaloud.bridge.rateDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语速档位桥单测：经 [TtsrateBridge] 对 core `ttsrate` Host 做断言，
 * 覆盖初始空态 / 档位倍率映射 / 越界夹紧降级 / 非法上下文失败 / 未载上下文占位 / 复位。
 * 断言对象为 core 换算快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class TtsrateBridgeTest {

    private fun bridge() = TtsrateBridge()

    @Test
    fun `initial snapshot empty and unloaded`() {
        val view = bridge().snapshot()
        assertFalse(view.loaded)
        assertEquals(0.0, view.rate, 0.0)
        assertEquals(0, view.dial)
        assertFalse(view.clamped)
        assertEquals(RateStage.Empty, view.stage)
        assertEquals(RateMark.EMPTY, view.lastMark)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `convert after load context maps dial to rate`() {
        val bridge = bridge()
        bridge.loadContext(minDial = 0, maxDial = 100, minRate = 0.5, maxRate = 3.0)
        bridge.convert(dial = 50, nowMs = 0L)
        val view = bridge.snapshot()
        assertTrue(view.loaded)
        assertEquals(50, view.dial)
        assertEquals(1.8, view.rate, 0.0001)
        assertFalse(view.clamped)
        assertEquals(RateMark.PLAIN, view.lastMark)
        assertEquals(RateStage.Ready, view.stage)
        assertEquals(1, view.stats.finishedCount)
    }

    @Test
    fun `dial below bound clamps low and degrades stage`() {
        val bridge = bridge()
        bridge.loadContext(minDial = 0, maxDial = 100, minRate = 0.5, maxRate = 3.0)
        bridge.convert(dial = -10, nowMs = 0L)
        val view = bridge.snapshot()
        assertEquals(0, view.dial)
        assertTrue(view.clamped)
        assertEquals(RateMark.CLAMPED_LOW, view.lastMark)
        assertEquals("dial-clamped", view.lastHint)
        assertEquals(RateStage.Degraded, view.stage)
        assertEquals(1, view.stats.clampedCount)
    }

    @Test
    fun `invalid context bounds fail with reason`() {
        val bridge = bridge()
        bridge.loadContext(minDial = 100, maxDial = 0, minRate = 0.5, maxRate = 3.0)
        val view = bridge.snapshot()
        assertEquals(RateStage.Failed, view.stage)
        assertTrue(!view.reason.isNullOrBlank())
        assertEquals(RateMark.INVALID, view.lastMark)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `convert before context loaded stays empty with hint`() {
        val bridge = bridge()
        bridge.convert(dial = 50, nowMs = 0L)
        val view = bridge.snapshot()
        assertFalse(view.loaded)
        assertEquals(RateMark.EMPTY, view.lastMark)
        assertEquals("no-context", view.lastHint)
    }

    @Test
    fun `reset clears loaded state and rate`() {
        val bridge = bridge()
        bridge.loadContext(minDial = 0, maxDial = 100, minRate = 0.5, maxRate = 3.0)
        bridge.convert(dial = 50, nowMs = 0L)
        bridge.reset()
        val view = bridge.snapshot()
        assertFalse(view.loaded)
        assertEquals(0.0, view.rate, 0.0)
        assertEquals(RateStage.Empty, view.stage)
        assertEquals(RateMark.EMPTY, view.lastMark)
    }

    @Test
    fun `rate and dial label pure functions map state`() {
        assertEquals("1.8×", rateDisplay(1.8))
        assertEquals("", rateDisplay(0.0))
        val bridge = bridge()
        bridge.loadContext(minDial = 0, maxDial = 100, minRate = 0.5, maxRate = 3.0)
        bridge.convert(dial = 50, nowMs = 0L)
        val view = bridge.snapshot()
        val label = dialLabel(
            io.legado.app.core.host.ttsrate.RateState(
                rate = view.rate,
                dial = view.dial,
                clamped = view.clamped,
                loaded = view.loaded,
                lastEventMs = view.lastEventMs,
            ),
        )
        assertEquals("档位 50", label)
    }
}
