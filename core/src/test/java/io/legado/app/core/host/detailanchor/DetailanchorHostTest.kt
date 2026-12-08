package io.legado.app.core.host.detailanchor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锚点定位单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DetailanchorHostTest {

    @Test
    fun `fresh host is empty with negative one index and zero position`() {
        val h = DetailanchorHost()
        assertEquals(DetailanchorStage.Empty, h.stage)
        assertEquals(-1, h.state.chapterIndex)
        assertEquals(0, h.state.position)
        assertEquals(0, h.state.chapterCount)
    }

    @Test
    fun `registering chapters becomes ready with full count`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(5))
        assertEquals(DetailanchorStage.Ready, h.stage)
        assertEquals(5, h.state.chapterCount)
    }

    @Test
    fun `locate first chapter maps to zero position`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(5))
        h.dispatch(DetailanchorEvent.Locate(1))
        assertEquals(0, h.state.chapterIndex)
        assertEquals(0, h.state.position)
    }

    @Test
    fun `locate last chapter maps to thousand position`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(5))
        h.dispatch(DetailanchorEvent.Locate(5))
        assertEquals(4, h.state.chapterIndex)
        assertEquals(1000, h.state.position)
    }

    @Test
    fun `locate middle chapter maps to five hundred`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(5))
        h.dispatch(DetailanchorEvent.Locate(3))
        assertEquals(2, h.state.chapterIndex)
        assertEquals(500, h.state.position)
    }

    @Test
    fun `single chapter locate stays at zero position`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(1))
        h.dispatch(DetailanchorEvent.Locate(1))
        assertEquals(0, h.state.chapterIndex)
        assertEquals(0, h.state.position)
    }

    @Test
    fun `chapter number above count clamps to last and degrades`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(4))
        h.dispatch(DetailanchorEvent.Locate(9))
        assertEquals(3, h.state.chapterIndex)
        assertEquals(1000, h.state.position)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DetailanchorMark.CLAMPED, h.lastMark)
        assertEquals(DetailanchorStage.Degraded, h.stage)
    }

    @Test
    fun `chapter number below one is rejected without state change`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(4))
        h.dispatch(DetailanchorEvent.Locate(0))
        h.dispatch(DetailanchorEvent.Locate(-2))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(DetailanchorMark.REJECTED, h.lastMark)
        assertEquals(-1, h.state.chapterIndex)
    }

    @Test
    fun `locate before chapters registered is rejected`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.Locate(3))
        assertEquals(DetailanchorMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.locatedCount)
    }

    @Test
    fun `registering zero chapters returns empty stage`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(4))
        h.dispatch(DetailanchorEvent.SetChapters(0))
        assertEquals(DetailanchorStage.Empty, h.stage)
        assertEquals(-1, h.state.chapterIndex)
        assertEquals(0, h.state.position)
    }

    @Test
    fun `reset clears chapters and location`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(6))
        h.dispatch(DetailanchorEvent.Locate(4))
        h.dispatch(DetailanchorEvent.Reset)
        assertEquals(DetailanchorStage.Empty, h.stage)
        assertEquals(0, h.state.chapterCount)
        assertEquals(-1, h.state.chapterIndex)
    }

    @Test
    fun `position stays within zero to thousand across locates`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(10))
        for (no in intArrayOf(1, 2, 5, 8, 10)) {
            h.dispatch(DetailanchorEvent.Locate(no))
            assertTrue(h.state.position in 0..1000)
        }
    }

    @Test
    fun `negative chapter count is rejected`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(-3))
        assertEquals(DetailanchorMark.REJECTED, h.lastMark)
        assertEquals(DetailanchorStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(4))
        h.dispatch(DetailanchorEvent.Locate(2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["locatedCount"])
        val emptySnap = DetailanchorStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `章节号与成功计数快照`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(4))
        h.dispatch(DetailanchorEvent.Locate(2))
        assertEquals(2, h.state.chapterNo)
        assertEquals(333, h.state.position)
        assertEquals(2, h.stats.successCount)
        assertEquals(1, h.stats.locatedCount)
    }

    @Test
    fun `负章节登记计入拒入`() {
        val h = DetailanchorHost()
        h.dispatch(DetailanchorEvent.SetChapters(-3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }
}
