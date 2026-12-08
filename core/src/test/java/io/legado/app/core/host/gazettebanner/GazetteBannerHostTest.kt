package io.legado.app.core.host.gazettebanner

import io.legado.app.core.host.gazettebanner.GazetteBannerEvent
import io.legado.app.core.host.gazettebanner.GazetteBannerHost
import io.legado.app.core.host.gazettebanner.GazetteBannerMark
import io.legado.app.core.host.gazettebanner.GazetteBannerStage
import io.legado.app.core.host.gazettebanner.GazetteBannerStats
import io.legado.app.core.host.gazettebanner.GazetteIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 邸报横标状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GazetteBannerHostTest {

    private fun hostWithIssue(number: Int = 1, seal: String = "墨印", headline: String = "江州邸报"): GazetteBannerHost {
        val h = GazetteBannerHost()
        h.dispatch(GazetteBannerEvent.Load(GazetteIssue(number = number, seal = seal, headline = headline)))
        return h
    }

    @Test
    fun `fresh host starts empty with zero offset`() {
        val h = GazetteBannerHost()
        assertEquals(GazetteBannerStage.Empty, h.stage)
        assertNull(h.state.issue)
        assertEquals(0f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `clean load lands ready`() {
        val h = hostWithIssue()
        assertEquals(GazetteBannerStage.Ready, h.stage)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(0, h.stats.truncatedCount)
        assertEquals(0, h.stats.filledCount)
    }

    @Test
    fun `number below one falls back to one and counts invalid`() {
        val h = hostWithIssue(number = 0)
        assertEquals(1, h.state.issue!!.number)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GazetteBannerMark.INVALID, h.lastMark)
    }

    @Test
    fun `headline over twenty eight chars is truncated with ellipsis`() {
        val longHeadline = "山".repeat(30)
        val h = hostWithIssue(headline = longHeadline)
        val headline = h.state.issue!!.headline
        assertEquals(29, headline.length)
        assertEquals("山".repeat(28) + "…", headline)
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(GazetteBannerMark.TRUNCATED, h.lastMark)
    }

    @Test
    fun `blank seal falls back to fallback seal and counts filled`() {
        val h = hostWithIssue(seal = "   ")
        assertEquals("未钤", h.state.issue!!.seal)
        assertEquals(1, h.stats.filledCount)
        assertEquals(GazetteBannerMark.FILLED, h.lastMark)
    }

    @Test
    fun `advance marquee with null issue is noop`() {
        val h = GazetteBannerHost()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.2f))
        assertEquals(1, h.stats.noopCount)
        assertEquals(GazetteBannerMark.NOOP, h.lastMark)
        assertEquals(0f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `nan delta is rejected`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(Float.NaN))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GazetteBannerMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `infinite delta is rejected`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(Float.POSITIVE_INFINITY))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GazetteBannerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `advance marquee moves offset forward`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.2f))
        assertEquals(0.2f, h.state.marqueeOffset, 1e-4f)
        assertEquals(GazetteBannerMark.PLAIN, h.lastMark)
    }

    @Test
    fun `offset wraps within zero one on overshoot`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.9f))
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.3f))
        assertEquals(0.2f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `negative delta wraps backward`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(-0.3f))
        assertEquals(0.7f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWithIssue()
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.4f))
        h.dispatch(GazetteBannerEvent.Reset)
        assertEquals(GazetteBannerStage.Empty, h.stage)
        assertNull(h.state.issue)
        assertEquals(0f, h.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `invalid truncated or filled load lands degraded`() {
        val h = hostWithIssue(number = -2, seal = "", headline = "水".repeat(35))
        assertEquals(GazetteBannerStage.Degraded, h.stage)
    }

    @Test
    fun `second load overwrites previous issue`() {
        val h = hostWithIssue(number = 1, seal = "旧印", headline = "旧闻")
        h.dispatch(GazetteBannerEvent.Load(GazetteIssue(number = 2, seal = "新印", headline = "新闻")))
        assertEquals(2, h.state.issue!!.number)
        assertEquals("新印", h.state.issue!!.seal)
        assertEquals("新闻", h.state.issue!!.headline)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithIssue(number = 0, seal = "", headline = "雨".repeat(31))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["truncatedCount"])
        assertEquals(1, snap["filledCount"])
        val emptySnap = GazetteBannerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `标题恰二十八字不截断偏移满一回绕到零`() {
        val boundary = hostWithIssue(headline = "山".repeat(28))
        assertEquals(28, boundary.state.issue!!.headline.length)
        assertEquals(0, boundary.stats.truncatedCount)

        val wrap = hostWithIssue()
        wrap.dispatch(GazetteBannerEvent.AdvanceMarquee(1.0f))
        assertEquals(0f, wrap.state.marqueeOffset, 1e-4f)
    }

    @Test
    fun `综合批次合法非法兜底拒收空转计数回查`() {
        val h = GazetteBannerHost()
        h.dispatch(GazetteBannerEvent.Load(GazetteIssue(1, "墨印", "江州邸报")))
        h.dispatch(GazetteBannerEvent.Load(GazetteIssue(0, "墨印", "短闻")))
        h.dispatch(GazetteBannerEvent.Load(GazetteIssue(2, "", "短闻")))
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(Float.NaN))
        h.dispatch(GazetteBannerEvent.Reset)
        h.dispatch(GazetteBannerEvent.AdvanceMarquee(0.2f))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(3, s.successCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.filledCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.noopCount)
        assertEquals(0, s.truncatedCount)
        assertEquals(GazetteBannerStage.Empty, h.stage)
    }
}
