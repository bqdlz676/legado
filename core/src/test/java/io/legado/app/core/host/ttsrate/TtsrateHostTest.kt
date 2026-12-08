package io.legado.app.core.host.ttsrate

import io.legado.app.core.host.ttsrate.RateEvent
import io.legado.app.core.host.ttsrate.RateMark
import io.legado.app.core.host.ttsrate.RateStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语速换算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsrateHostTest {

    private fun host() = TtsrateHost()

    private fun loadDefault(h: TtsrateHost) {
        h.dispatch(RateEvent.LoadContext(0, 100, 0.5, 3.0))
    }

    @Test
    fun `initial stage empty with zero rate`() {
        val h = host()
        assertEquals(0.0, h.state.rate, 0.0)
        assertFalse(h.state.loaded)
        assertEquals(RateStage.Empty, h.stage)
    }

    @Test
    fun `load default context lands ready`() {
        val h = host()
        loadDefault(h)
        assertTrue(h.state.loaded)
        assertEquals(RateStage.Ready, h.stage)
    }

    @Test
    fun `dial zero maps to lower rate bound half`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(0, 4000L))
        assertEquals(0.5, h.state.rate, 0.0)
        assertEquals(0, h.state.dial)
        assertFalse(h.state.clamped)
        assertEquals(RateMark.PLAIN, h.lastMark)
    }

    @Test
    fun `dial one hundred maps to upper rate bound three`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(100, 4001L))
        assertEquals(3.0, h.state.rate, 0.0)
        assertFalse(h.state.clamped)
        assertEquals(RateMark.PLAIN, h.lastMark)
    }

    @Test
    fun `middle dial rounds to one decimal`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(50, 4002L))
        assertEquals(1.8, h.state.rate, 0.0)
    }

    @Test
    fun `dial below lower bound clamps low to half`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(-10, 4003L))
        assertEquals(0.5, h.state.rate, 0.0)
        assertEquals(0, h.state.dial)
        assertTrue(h.state.clamped)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RateMark.CLAMPED_LOW, h.lastMark)
        assertEquals(RateStage.Degraded, h.stage)
    }

    @Test
    fun `dial above upper bound clamps high to three`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(120, 4004L))
        assertEquals(3.0, h.state.rate, 0.0)
        assertEquals(100, h.state.dial)
        assertTrue(h.state.clamped)
        assertEquals(RateMark.CLAMPED_HIGH, h.lastMark)
    }

    @Test
    fun `convert before context loaded stays empty`() {
        val h = host()
        h.dispatch(RateEvent.Convert(50, 4005L))
        assertEquals(RateMark.EMPTY, h.lastMark)
        assertEquals(RateStage.Empty, h.stage)
    }

    @Test
    fun `equal dial bounds fails and counts invalid`() {
        val h = host()
        h.dispatch(RateEvent.LoadContext(50, 50, 0.5, 3.0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RateMark.INVALID, h.lastMark)
        assertEquals(RateStage.Failed, h.stage)
    }

    @Test
    fun `inverted rate bounds fails and counts invalid`() {
        val h = host()
        h.dispatch(RateEvent.LoadContext(0, 100, 3.0, 0.5))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("dial and rate bounds must be ordered low to high", h.reason)
        assertEquals(RateStage.Failed, h.stage)
    }

    @Test
    fun `infinite rate bounds fails and counts invalid`() {
        val h = host()
        h.dispatch(RateEvent.LoadContext(0, 100, Double.POSITIVE_INFINITY, 3.0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RateMark.INVALID, h.lastMark)
        assertEquals(RateStage.Failed, h.stage)

        val h2 = host()
        h2.dispatch(RateEvent.LoadContext(0, 100, 0.5, Double.NEGATIVE_INFINITY))
        assertEquals(1, h2.stats.invalidCount)
        assertEquals(RateMark.INVALID, h2.lastMark)
        assertEquals(RateStage.Failed, h2.stage)
    }

    @Test
    fun `finished count increments on each convert`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(10, 4006L))
        h.dispatch(RateEvent.Convert(90, 4007L))
        assertEquals(2, h.stats.finishedCount)
    }

    @Test
    fun `custom context maps midpoint linearly`() {
        val h = host()
        h.dispatch(RateEvent.LoadContext(0, 200, 1.0, 2.0))
        h.dispatch(RateEvent.Convert(100, 4008L))
        assertEquals(1.5, h.state.rate, 0.0)
        assertEquals(RateMark.PLAIN, h.lastMark)
    }

    @Test
    fun `reset clears loaded flag and rate`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(60, 4009L))
        h.dispatch(RateEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0.0, h.state.rate, 0.0)
        assertEquals(RateStage.Empty, h.stage)
    }

    // 主路径：事件时刻 0L 等号为非负下限，合法落账，快照时刻落零。
    @Test
    fun `zero event ms accepted lower bound`() {
        val h = host()
        loadDefault(h)
        h.dispatch(RateEvent.Convert(50, 0L))
        assertEquals(0L, h.state.lastEventMs)
    }

    // 边界：自定义上下文档位恰为上限 200 等号，不触发夹紧，落最高倍率。
    @Test
    fun `custom upper dial equal bound plain`() {
        val h = host()
        h.dispatch(RateEvent.LoadContext(0, 200, 1.0, 2.0))
        h.dispatch(RateEvent.Convert(200, 4010L))
        assertEquals(2.0, h.state.rate, 0.0)
        assertFalse(h.state.clamped)
        assertEquals(RateMark.PLAIN, h.lastMark)
    }
}
