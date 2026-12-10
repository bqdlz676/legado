package io.legado.app.core.host.thumbslide

import io.legado.app.core.host.thumbslide.SlideThumbEvent
import io.legado.app.core.host.thumbslide.SlideThumbMark
import io.legado.app.core.host.thumbslide.SlideThumbStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度条滑块位置纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏几何即变红。
 */
class ThumbslideHostTest {

    private fun host() = ThumbslideHost()

    private fun configure(h: ThumbslideHost, totalPages: Int = 10, trackLength: Int = 1000) {
        h.dispatch(SlideThumbEvent.Configure(totalPages = totalPages, trackLength = trackLength))
    }

    @Test
    fun `initial state empty with zero frame`() {
        val h = host()
        assertEquals(0, h.frame.centerX)
        assertEquals(0, h.frame.thumbWidth)
        assertFalse(h.frame.configured)
        assertEquals(SlideThumbStage.Empty, h.stage)
    }

    @Test
    fun `valid configure lands ready on first page`() {
        val h = host()
        configure(h)
        assertTrue(h.frame.configured)
        assertEquals(1, h.frame.page)
        assertEquals(0, h.frame.progress)
        assertEquals(SlideThumbStage.Ready, h.stage)
    }

    @Test
    fun `first page pastes left edge only`() {
        val h = host()
        configure(h)
        assertTrue(h.frame.pasteLeft)
        assertFalse(h.frame.pasteRight)
        assertEquals(SlideThumbMark.EDGE, h.lastMark)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `middle page centers at four forty nine with hundred width`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 5, nowMs = 0L))
        assertEquals(100, h.frame.thumbWidth)
        assertEquals(449, h.frame.centerX)
        assertFalse(h.frame.pasteLeft)
        assertFalse(h.frame.pasteRight)
    }

    @Test
    fun `last page pastes right edge`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 10, nowMs = 0L))
        assertEquals(1000, h.frame.progress)
        assertEquals(950, h.frame.centerX)
        assertTrue(h.frame.pasteRight)
        // Configure 落地首页已计一次 edge，Probe 末页压线再计一次，共 2。
        assertEquals(2, h.stats.edgeCount)
    }

    @Test
    fun `page below one clamps and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = -3, nowMs = 0L))
        assertEquals(1, h.frame.page)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlideThumbMark.CLAMPED, h.lastMark)
        assertEquals(SlideThumbStage.Degraded, h.stage)
    }

    @Test
    fun `page above total clamps to last page`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 42, nowMs = 0L))
        assertEquals(10, h.frame.page)
        assertEquals(1000, h.frame.progress)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `last page boundary does not clamp`() {
        // 手算：totalPages=10，page=10 不满足 `>total`，走 PLAIN 分支；
        // 仅 progress=1000 压线由 EDGE 覆盖标记，clampedCount 不增，状态仍 Ready。
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 10, nowMs = 0L))
        assertEquals(10, h.frame.page)
        assertEquals(1000, h.frame.progress)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(SlideThumbStage.Ready, h.stage)
    }

    // 手算：配置判定式 `totalPages <= 0 || trackLength <= 0`（Host:48），正整数下沿 1/1 不命中；
    // 单页单轨合法落 Ready，不进 Failed。
    @Test
    fun `配置正整数下沿一页一轨合法`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Configure(totalPages = 1, trackLength = 1))
        assertEquals(SlideThumbStage.Ready, h.stage)
        // 依同件多数用例口径：Configure 落地首页 progress=0 压线，按 EDGE 覆盖标记（first page pastes left edge / snapshot edgeCount=1 同向）。
        assertEquals(SlideThumbMark.EDGE, h.lastMark)
    }

    // 手算：页号夹紧判定 `page < 1`（Host:81），等于 1 不命中；
    // 首页不夹紧，clampedCount 不增，仅 progress=0 压线由 EDGE 覆盖标记。
    @Test
    fun `首页页号一不夹紧`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 1, nowMs = 0L))
        assertEquals(1, h.frame.page)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `thumb share exactly at minimum keeps twenty four`() {
        // 手算：track=240、pages=10，份额 240/10=24，恰等于 MIN_THUMB 下限；
        // coerceIn(24, 240) 等值不抬高也不压低，宽度保持 24。
        val h = host()
        configure(h, totalPages = 10, trackLength = 240)
        assertEquals(24, h.frame.thumbWidth)
    }

    @Test
    fun `zero total pages fails configure`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Configure(totalPages = 0, trackLength = 1000))
        assertEquals(SlideThumbStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SlideThumbMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero track length fails configure`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Configure(totalPages = 10, trackLength = 0))
        assertEquals(SlideThumbStage.Failed, h.stage)
        assertEquals("totalPages and trackLength must be positive", h.reason)
    }

    @Test
    fun `probe before configure stays off`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Probe(page = 3, nowMs = 0L))
        assertEquals(SlideThumbMark.OFF, h.lastMark)
        assertFalse(h.frame.configured)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Reset)
        assertEquals(SlideThumbStage.Empty, h.stage)
        assertFalse(h.frame.configured)
        assertEquals(0, h.frame.centerX)
    }

    @Test
    fun `event total accumulates every dispatch`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 2, nowMs = 0L))
        h.dispatch(SlideThumbEvent.Probe(page = 3, nowMs = 0L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.probeCount)
    }

    @Test
    fun `dense book clamps thumb width to minimum twenty four`() {
        val h = host()
        configure(h, totalPages = 100, trackLength = 1000)
        assertEquals(24, h.frame.thumbWidth)
    }

    @Test
    fun `single page book spans whole track and pastes both sides`() {
        val h = host()
        configure(h, totalPages = 1, trackLength = 300)
        assertEquals(300, h.frame.thumbWidth)
        assertEquals(150, h.frame.centerX)
        assertTrue(h.frame.pasteLeft)
        assertTrue(h.frame.pasteRight)
    }

    @Test
    fun `sixth page maps to five fifty five permille`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 6, nowMs = 0L))
        assertEquals(555, h.frame.progress)
        assertEquals(549, h.frame.centerX)
    }

    @Test
    fun `snapshot exposes five stable keys`() {
        val h = host()
        configure(h)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["probeCount"])
        assertEquals(1, snap["edgeCount"])
    }
}
