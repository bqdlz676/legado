package io.legado.app.core.host.pageshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 显示总开关矩阵单测：断言均为具体值——改坏行为即变红。 */
class PageshowHostTest {

    private fun host() = PageshowHost()

    private fun entry(h: PageshowHost, element: ShowElement): ShowEntry =
        h.state.entries.first { it.element == element }

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(ShowStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `normal mode shows every element`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        assertEquals(ShowStage.Ready, h.stage)
        assertTrue(h.state.entries.all { it.visible })
        assertEquals(4, h.state.entries.size)
    }

    @Test
    fun `immersive mode hides header footer toolbar but keeps chapter`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.IMMERSIVE, 1000L))
        assertFalse(entry(h, ShowElement.HEADER).visible)
        assertFalse(entry(h, ShowElement.FOOTER).visible)
        assertTrue(entry(h, ShowElement.CHAPTER).visible)
        assertFalse(entry(h, ShowElement.TOOLBAR).visible)
    }

    @Test
    fun `fullscreen mode hides every element`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.FULLSCREEN, 1000L))
        assertTrue(h.state.entries.all { !it.visible })
    }

    @Test
    fun `toggle header off marks override and degrades`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        h.dispatch(ShowEvent.Toggle(ShowElement.HEADER, false, 1000L))
        val entry = entry(h, ShowElement.HEADER)
        assertFalse(entry.visible)
        assertTrue(entry.overridden)
        assertEquals(ShowStage.Degraded, h.stage)
        assertEquals(ShowMark.OVERRIDDEN, h.lastMark)
    }

    @Test
    fun `toggle back to baseline removes override`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        h.dispatch(ShowEvent.Toggle(ShowElement.HEADER, false, 1000L))
        h.dispatch(ShowEvent.Toggle(ShowElement.HEADER, true, 1000L))
        val entry = entry(h, ShowElement.HEADER)
        assertTrue(entry.visible)
        assertFalse(entry.overridden)
        assertEquals(ShowStage.Ready, h.stage)
    }

    @Test
    fun `override persists across mode switch`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        h.dispatch(ShowEvent.Toggle(ShowElement.HEADER, false, 1000L))
        h.dispatch(ShowEvent.Resolve(ShowMode.IMMERSIVE, 1000L))
        assertFalse(entry(h, ShowElement.HEADER).visible)
        assertTrue(entry(h, ShowElement.CHAPTER).visible)
    }

    @Test
    fun `reset clears overrides and returns empty`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        h.dispatch(ShowEvent.Toggle(ShowElement.HEADER, false, 1000L))
        h.dispatch(ShowEvent.Reset)
        assertEquals(ShowStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(ShowEvent.Fail("show-crash"))
        assertEquals(ShowStage.Failed, h.stage)
        assertEquals("show-crash", h.reason)
    }

    @Test
    fun `stats snapshot keeps resolved and hidden counts`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.IMMERSIVE, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["resolvedCount"])
        assertEquals(3, snap["hiddenCount"])
        assertEquals(0, snap["overriddenCount"])
    }

    @Test
    fun `immersive footer stays hidden`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.IMMERSIVE, 1000L))
        assertFalse(entry(h, ShowElement.FOOTER).visible)
    }

    @Test
    fun `fullscreen chapter stays hidden`() {
        val h = host()
        h.dispatch(ShowEvent.Resolve(ShowMode.FULLSCREEN, 1000L))
        assertFalse(entry(h, ShowElement.CHAPTER).visible)
    }

    @Test
    fun `toggle before any resolve lands empty`() {
        val h = host()
        h.dispatch(ShowEvent.Toggle(ShowElement.TOOLBAR, false, 1000L))
        assertEquals(ShowStage.Empty, h.stage)
        assertFalse(h.state.resolved)
    }

    @Test
    fun `toggle without baseline marks empty hint`() {
        val h = host()
        h.dispatch(ShowEvent.Toggle(ShowElement.TOOLBAR, false, 1000L))
        assertEquals(ShowMark.EMPTY, h.lastMark)
        assertEquals("show-no-baseline", h.lastHint)
        assertEquals(1, h.stats.toggledCount)
    }

    @Test
    fun `fail reset clear hint and ready reason`() {
        val failed = host()
        failed.dispatch(ShowEvent.Fail("show-crash"))
        assertEquals(ShowMark.FAILED, failed.lastMark)
        assertEquals("show-failed", failed.lastHint)

        failed.dispatch(ShowEvent.Reset)
        assertEquals(ShowMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)

        val ready = host()
        ready.dispatch(ShowEvent.Resolve(ShowMode.NORMAL, 1000L))
        assertEquals(ShowMark.PLAIN, ready.lastMark)
        assertEquals("", ready.lastHint)
        assertEquals("", ready.reason)
    }
}
