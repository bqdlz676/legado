package io.legado.app.core.host.thumbgap

import io.legado.app.core.host.thumbgap.GapEvent
import io.legado.app.core.host.thumbgap.GapMark
import io.legado.app.core.host.thumbgap.GapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 行程留白与页码映射纯 JVM 单测：有效行程、千分比、落点页号逐条断言具体值。
 */
class ThumbgapHostTest {

    private fun host() = ThumbgapHost()

    private fun configure(h: ThumbgapHost) {
        h.dispatch(GapEvent.Configure(
            trackLength = 1000,
            leftPad = 50,
            rightPad = 50,
            thumbWidth = 100,
            totalPages = 10,
        ))
    }

    @Test
    fun `initial state empty with zero travel`() {
        val h = host()
        assertEquals(0, h.frame.effectiveTravel)
        assertFalse(h.frame.configured)
        assertEquals(GapStage.Empty, h.stage)
    }

    @Test
    fun `valid configure leaves eight hundred travel`() {
        val h = host()
        configure(h)
        assertEquals(800, h.frame.effectiveTravel)
        assertEquals(GapStage.Ready, h.stage)
    }

    @Test
    fun `map first page maps to zero permille`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Map(page = 1, nowMs = 0L))
        assertEquals(0, h.frame.permille)
        assertEquals(1, h.frame.mappedPage)
        assertEquals(GapMark.EDGE, h.lastMark)
    }

    @Test
    fun `map last page maps to full permille`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Map(page = 10, nowMs = 0L))
        assertEquals(1000, h.frame.permille)
        assertEquals(10, h.frame.mappedPage)
    }

    @Test
    fun `map middle page maps to four forty four permille`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Map(page = 5, nowMs = 0L))
        assertEquals(444, h.frame.permille)
        assertEquals(5, h.frame.mappedPage)
    }

    @Test
    fun `map page below one clamps and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Map(page = -2, nowMs = 0L))
        assertEquals(1, h.frame.mappedPage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(GapStage.Degraded, h.stage)
    }

    @Test
    fun `map page above total clamps to last`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Map(page = 33, nowMs = 0L))
        assertEquals(10, h.frame.mappedPage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `land at start resolves to first page`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Land(pointerX = 100, nowMs = 0L))
        assertEquals(0, h.frame.permille)
        assertEquals(1, h.frame.landingPage)
    }

    @Test
    fun `land at end resolves to last page`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Land(pointerX = 900, nowMs = 0L))
        assertEquals(1000, h.frame.permille)
        assertEquals(10, h.frame.landingPage)
    }

    @Test
    fun `land middle resolves to fifth page at five hundred permille`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Land(pointerX = 500, nowMs = 0L))
        assertEquals(500, h.frame.permille)
        assertEquals(5, h.frame.landingPage)
    }

    @Test
    fun `land before start clamps to first page`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Land(pointerX = 50, nowMs = 0L))
        assertEquals(0, h.frame.permille)
        assertEquals(1, h.frame.landingPage)
        assertEquals(GapMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `land after end clamps to last page`() {
        val h = host()
        configure(h)
        h.dispatch(GapEvent.Land(pointerX = 950, nowMs = 0L))
        assertEquals(1000, h.frame.permille)
        assertEquals(10, h.frame.landingPage)
    }

    @Test
    fun `negative left pad fails configure`() {
        val h = host()
        h.dispatch(GapEvent.Configure(1000, -1, 50, 100, 10))
        assertEquals(GapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GapMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero thumb width fails configure`() {
        val h = host()
        h.dispatch(GapEvent.Configure(1000, 50, 50, 0, 10))
        assertEquals(GapStage.Failed, h.stage)
    }

    @Test
    fun `single page book maps zero permille`() {
        val h = host()
        h.dispatch(GapEvent.Configure(1000, 50, 50, 100, 1))
        h.dispatch(GapEvent.Map(page = 1, nowMs = 0L))
        assertEquals(0, h.frame.permille)
        assertEquals(1, h.frame.mappedPage)
    }

    @Test
    fun `zero travel still lands on first page`() {
        val h = host()
        h.dispatch(GapEvent.Configure(trackLength = 1000, leftPad = 0, rightPad = 0, thumbWidth = 1000, totalPages = 10))
        h.dispatch(GapEvent.Land(pointerX = 500, nowMs = 0L))
        assertEquals(0, h.frame.effectiveTravel)
        assertEquals(1, h.frame.landingPage)
    }

    @Test
    fun `snapshot exposes six stable keys`() {
        val h = host()
        configure(h)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["mapCount"])
        assertEquals(0, snap["landCount"])
        assertEquals(0, snap["edgeCount"])
    }
}
