package io.legado.app.core.host.fontpreview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预览行装配状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontpreviewHostTest {

    private fun host() = FontpreviewHost()

    private fun sample(n: Int): String = "山".repeat(n)

    @Test
    fun `initial state is empty with zero layout`() {
        val h = host()
        assertEquals(FontpreviewStage.Empty, h.stage)
        assertEquals(0, h.state.charsPerLine)
        assertEquals(0, h.state.linesPerPage)
        assertEquals(0, h.state.capacityChars)
        assertEquals("", h.state.previewText)
    }

    @Test
    fun `valid assemble fits one hundred chars without truncation`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, sample(100)))
        assertEquals(FontpreviewStage.Ready, h.stage)
        assertEquals(60, h.state.charsPerLine)
        assertEquals(40, h.state.linesPerPage)
        assertEquals(2400, h.state.capacityChars)
        assertEquals(100, h.state.cutIndex)
        assertEquals(100, h.state.previewText.length)
        assertEquals(1, h.stats.assembleCount)
    }

    @Test
    fun `tight layout truncates three hundred chars to one hundred eight`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(280, 220, 360, 600, sample(300)))
        assertEquals(12, h.state.charsPerLine)
        assertEquals(9, h.state.linesPerPage)
        assertEquals(108, h.state.capacityChars)
        assertEquals(108, h.state.cutIndex)
        assertEquals(108, h.state.previewText.length)
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(FontpreviewMark.TRUNCATED, h.lastMark)
    }

    @Test
    fun `empty text counts separately and keeps zero cut`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, ""))
        assertEquals(1, h.stats.emptyTextCount)
        assertEquals(0, h.state.cutIndex)
        assertEquals("", h.state.previewText)
        assertEquals(FontpreviewMark.EMPTY_TEXT, h.lastMark)
    }

    @Test
    fun `zero page dimension rejects and lands empty`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 0, 1200, sample(20)))
        assertEquals(FontpreviewStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FontpreviewMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative width lands failed`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, -10, 1200, sample(20)))
        assertEquals(FontpreviewStage.Failed, h.stage)
        assertEquals("negative layout value", h.reason)
    }

    @Test
    fun `size out of range degrades and falls back to default`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(400, 170, 1080, 1200, sample(50)))
        assertEquals(FontpreviewStage.Degraded, h.stage)
        assertEquals(180, h.state.sizeX10)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `ratio out of range degrades and falls back to default`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 300, 1080, 1200, sample(50)))
        assertEquals(FontpreviewStage.Degraded, h.stage)
        assertEquals(170, h.state.ratioX100)
        assertTrue(h.stats.fallbackCount >= 1)
    }

    @Test
    fun `cut index never exceeds text length`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, sample(50)))
        assertEquals(50, h.state.cutIndex)
        assertEquals(50, h.state.previewText.length)
    }

    @Test
    fun `lines per page floors integer division`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 61, sample(10)))
        assertEquals(2, h.state.linesPerPage)
    }

    @Test
    fun `chars per line floors integer division`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1000, 1200, sample(10)))
        assertEquals(55, h.state.charsPerLine)
    }

    @Test
    fun `reset restores empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, sample(30)))
        h.dispatch(FontpreviewEvent.Reset)
        assertEquals(FontpreviewStage.Empty, h.stage)
        assertEquals(0, h.state.capacityChars)
        assertTrue(h.stats.eventTotal >= 2)
    }

    @Test
    fun `边界含等号合法下界越界回落默认`() {
        val low = host()
        low.dispatch(FontpreviewEvent.Assemble(100, 100, 1080, 1200, sample(10)))
        assertEquals(FontpreviewStage.Ready, low.stage)
        assertEquals(100, low.state.sizeX10)
        assertEquals(100, low.state.ratioX100)

        val high = host()
        high.dispatch(FontpreviewEvent.Assemble(320, 240, 1080, 1200, sample(10)))
        assertEquals(FontpreviewStage.Ready, high.stage)
        assertEquals(320, high.state.sizeX10)
        assertEquals(240, high.state.ratioX100)

        val below = host()
        below.dispatch(FontpreviewEvent.Assemble(99, 99, 1080, 1200, sample(10)))
        assertEquals(FontpreviewStage.Degraded, below.stage)
        assertEquals(180, below.state.sizeX10)
        assertEquals(170, below.state.ratioX100)
    }

    @Test
    fun `综合批次装配空文本拒收降级计数回查`() {
        val h = host()
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, sample(100)))
        h.dispatch(FontpreviewEvent.Assemble(400, 170, 1080, 1200, sample(50)))
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, 1200, ""))
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 0, 1200, sample(20)))
        h.dispatch(FontpreviewEvent.Assemble(180, 170, 1080, -1, sample(20)))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        // 走到装配即计 assembleCount（Host.kt:127）：正常/越界兜底/空文本各 1 → 3
        assertEquals(3, s.assembleCount)
        assertEquals(1, s.emptyTextCount)
        assertEquals(2, s.rejectedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.fallbackCount)
        assertEquals(0, s.truncatedCount)
        assertEquals(FontpreviewStage.Failed, h.stage)
    }
}
