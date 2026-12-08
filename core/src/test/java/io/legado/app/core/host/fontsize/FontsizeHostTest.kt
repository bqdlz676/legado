package io.legado.app.core.host.fontsize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号档位状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontsizeHostTest {

    private fun host() = FontsizeHost()

    @Test
    fun `initial state is empty at default ladder third index`() {
        val h = host()
        assertEquals(FontsizeStage.Empty, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertEquals(0, h.state.screenWidthPx)
        assertEquals(0, h.state.charsPerLine)
        assertEquals(3, h.state.ladderIndex)
    }

    @Test
    fun `valid size and width become ready with sixty chars per line`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.SetSize(200))
        assertEquals(FontsizeStage.Ready, h.stage)
        assertEquals(200, h.state.sizeX10)
        assertEquals(4, h.state.ladderIndex)
        assertEquals(54, h.state.charsPerLine)
    }

    @Test
    fun `size above max clamps to max and counts clamped`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.SetSize(400))
        assertEquals(320, h.state.sizeX10)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FontsizeStage.Degraded, h.stage)
        assertEquals(FontsizeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `size below min clamps to min`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.SetSize(40))
        assertEquals(100, h.state.sizeX10)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FontsizeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `negative size lands failed`() {
        val h = host()
        h.dispatch(FontsizeEvent.SetSize(-1))
        assertEquals(FontsizeStage.Failed, h.stage)
        assertEquals("size negative", h.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `narrow width degrades and falls back to default size`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(200))
        assertEquals(FontsizeStage.Degraded, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(FontsizeMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `zero width rejects and lands empty`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(0))
        assertEquals(FontsizeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FontsizeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative width lands failed`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(-32))
        assertEquals(FontsizeStage.Failed, h.stage)
        assertEquals("width negative", h.reason)
    }

    @Test
    fun `step up then step down moves along ladder`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.StepUp)
        assertEquals(200, h.state.sizeX10)
        assertEquals(1, h.stats.stepUpCount)
        h.dispatch(FontsizeEvent.StepDown)
        assertEquals(180, h.state.sizeX10)
        assertEquals(1, h.stats.stepDownCount)
    }

    @Test
    fun `step up at max clamps and counts clamped`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.SetSize(320))
        h.dispatch(FontsizeEvent.StepUp)
        assertEquals(320, h.state.sizeX10)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FontsizeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `chars per line truncates integer division`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1000))
        h.dispatch(FontsizeEvent.SetSize(180))
        assertEquals(55, h.state.charsPerLine)
    }

    @Test
    fun `large font leaving fewer than ten chars per line falls back to default`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(240))
        h.dispatch(FontsizeEvent.SetSize(280))
        assertEquals(180, h.state.sizeX10)
        assertTrue(h.stats.fallbackCount >= 1)
        assertEquals(FontsizeStage.Degraded, h.stage)
    }

    @Test
    fun `reset restores empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.StepUp)
        h.dispatch(FontsizeEvent.Reset)
        assertEquals(FontsizeStage.Empty, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertNull(h.lastHint)
        assertTrue(h.stats.eventTotal >= 3)
    }

    @Test
    fun `屏宽字号边界含等号合法外侧过窄`() {
        val minWidth = host()
        minWidth.dispatch(FontsizeEvent.Resize(240))
        assertEquals(FontsizeStage.Ready, minWidth.stage)
        val belowWidth = host()
        belowWidth.dispatch(FontsizeEvent.Resize(239))
        assertEquals(FontsizeStage.Degraded, belowWidth.stage)

        val minSize = host()
        minSize.dispatch(FontsizeEvent.Resize(1080))
        minSize.dispatch(FontsizeEvent.SetSize(100))
        assertEquals(100, minSize.state.sizeX10)
        val maxSize = host()
        maxSize.dispatch(FontsizeEvent.Resize(1080))
        maxSize.dispatch(FontsizeEvent.SetSize(320))
        assertEquals(320, maxSize.state.sizeX10)
    }

    @Test
    fun `综合批次步进过窄拒收计数复位保留统计`() {
        val h = host()
        h.dispatch(FontsizeEvent.Resize(1080))
        h.dispatch(FontsizeEvent.SetSize(200))
        h.dispatch(FontsizeEvent.StepUp)
        h.dispatch(FontsizeEvent.StepDown)
        h.dispatch(FontsizeEvent.Resize(200))
        h.dispatch(FontsizeEvent.Resize(0))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.stepUpCount)
        assertEquals(1, s.stepDownCount)
        assertEquals(1, s.narrowCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.fallbackCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(0, s.clampedCount)

        h.dispatch(FontsizeEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(FontsizeStage.Empty, h.stage)
    }
}
