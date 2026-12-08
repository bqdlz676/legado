package io.legado.app.core.host.embosschar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压凸字排版状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbosscharHostTest {

    private fun host() = EmbosscharHost()

    @Test
    fun `initial state is empty with initial copy key`() {
        val h = host()
        assertEquals(EmbosscharStage.Empty, h.stage)
        assertEquals(CharReason.INITIAL, h.state.reason)
        assertEquals(CharSpec.KEY_INITIAL, h.state.copyKey)
        assertEquals(0, h.state.totalWidthPx)
        assertFalse(h.state.needWrap)
    }

    @Test
    fun `short title fits and becomes ready with computed gap and width`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, 1080, 1000L))
        assertEquals(EmbosscharStage.Ready, h.stage)
        assertEquals(CharReason.READY, h.state.reason)
        assertEquals(4, h.state.letterGapPx)
        assertEquals(80, h.state.totalWidthPx)
        assertFalse(h.state.needWrap)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `long title exceeds measure width and needs wrap`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(60, 24, 1080, 1000L))
        assertEquals(EmbosscharStage.Degraded, h.stage)
        assertEquals(CharReason.NEED_WRAP, h.state.reason)
        assertEquals(1676, h.state.totalWidthPx)
        assertTrue(h.state.needWrap)
        assertEquals(1, h.stats.wrapCount)
    }

    @Test
    fun `size above max is size out and falls back to default`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 80, 1080, 1000L))
        assertEquals(EmbosscharStage.Degraded, h.stage)
        assertEquals(CharReason.SIZE_OUT, h.state.reason)
        assertEquals(CharSpec.KEY_SIZE_OUT, h.state.copyKey)
        assertEquals(24, h.state.sizePx)
        assertEquals(1, h.stats.sizeOORCount)
        assertTrue(h.stats.fallbackCount >= 1)
    }

    @Test
    fun `size below min is size out`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 8, 1080, 1000L))
        assertEquals(CharReason.SIZE_OUT, h.state.reason)
        assertEquals(24, h.state.sizePx)
        assertEquals(1, h.stats.sizeOORCount)
    }

    @Test
    fun `zero character count is empty text`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(0, 24, 1080, 1000L))
        assertEquals(EmbosscharStage.Empty, h.stage)
        assertEquals(CharReason.EMPTY_TEXT, h.state.reason)
        assertEquals(CharSpec.KEY_EMPTY_TEXT, h.state.copyKey)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative character count fails and is rejected`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(-1, 24, 1080, 1000L))
        assertEquals(EmbosscharStage.Failed, h.stage)
        assertEquals(CharReason.INVALID, h.state.reason)
        assertEquals(CharSpec.KEY_INVALID, h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative size fails and is rejected`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, -5, 1080, 1000L))
        assertEquals(EmbosscharStage.Failed, h.stage)
        assertEquals(CharReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative measure width fails and is rejected`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, -1, 1000L))
        assertEquals(EmbosscharStage.Failed, h.stage)
        assertEquals(CharReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `measure width below minimum is width narrow`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, 100, 1000L))
        assertEquals(EmbosscharStage.Degraded, h.stage)
        assertEquals(CharReason.WIDTH_NARROW, h.state.reason)
        assertEquals(CharSpec.KEY_WIDTH_NARROW, h.state.copyKey)
        assertEquals(1, h.stats.narrowCount)
    }

    @Test
    fun `boundary minimum size is valid ready`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 12, 1080, 1000L))
        assertEquals(EmbosscharStage.Ready, h.stage)
        assertEquals(CharReason.READY, h.state.reason)
    }

    @Test
    fun `boundary maximum size is valid ready`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 72, 1080, 1000L))
        assertEquals(EmbosscharStage.Ready, h.stage)
        assertEquals(CharReason.READY, h.state.reason)
    }

    @Test
    fun `single character width equals its size with no gap contribution`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(1, 24, 1080, 1000L))
        assertEquals(24, h.state.totalWidthPx)
        assertEquals(4, h.state.letterGapPx)
        assertFalse(h.state.needWrap)
    }

    @Test
    fun `now ms from event is echoed back into snapshot`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(4, 24, 1080, 777666555L))
        assertEquals(777666555L, h.state.nowMs)
    }

    @Test
    fun `reset restores empty initial state but keeps stats`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(60, 24, 1080, 1000L))
        h.dispatch(CharEvent.Reset)
        assertEquals(EmbosscharStage.Empty, h.stage)
        assertEquals(CharReason.INITIAL, h.state.reason)
        assertTrue(h.stats.eventTotal >= 2)
        assertTrue(h.stats.wrapCount >= 1)
    }

    @Test
    fun `second ready evaluation increments ready count again`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, 1080, 1000L))
        h.dispatch(CharEvent.Evaluate(3, 30, 1080, 1001L))
        assertEquals(2, h.stats.readyCount)
        assertEquals(EmbosscharStage.Ready, h.stage)
    }

    @Test
    fun `width equal to measure does not wrap`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, 80, 1000L))
        assertFalse(h.state.needWrap)
        // 版心 80 < MIN_MEASURE_W_PX=120，先触窄版心守卫落 Degraded/WIDTH_NARROW（EmbosscharHost:101,138-151）；等宽本身不换行（needWrap 仍 false）
        assertEquals(EmbosscharStage.Degraded, h.stage)
        assertEquals(CharReason.WIDTH_NARROW, h.state.reason)
    }

    @Test
    fun `size out still computes fallback width against measure`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(60, 90, 1080, 1000L))
        assertEquals(24, h.state.sizePx)
        assertEquals(1676, h.state.totalWidthPx)
        assertTrue(h.state.needWrap)
    }

    // 对账 · 复位只清排版面孔，事件总数与换行计数保留具体值。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(60, 24, 1080, 1000L))
        h.dispatch(CharEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.wrapCount)
    }

    // 对账 · 版心过窄计入窄版心数与兜底数。
    @Test
    fun `narrow measure counts narrow and fallback`() {
        val h = host()
        h.dispatch(CharEvent.Evaluate(3, 24, 100, 1000L))
        assertEquals(1, h.stats.narrowCount)
        assertEquals(1, h.stats.fallbackCount)
    }
}
