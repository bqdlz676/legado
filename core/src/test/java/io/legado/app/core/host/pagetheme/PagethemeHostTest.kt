package io.legado.app.core.host.pagetheme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 主题三态状态机单测：断言均为具体值——改坏行为即变红。 */
class PagethemeHostTest {

    private fun host() = PagethemeHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(ThemeStage.Empty, h.stage)
        assertEquals("", h.state.kind)
    }

    @Test
    fun `paper theme resolves three token keys`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("paper", -1, 1000L))
        assertEquals("paper", h.state.kind)
        assertEquals("theme.bg.paper", h.state.backgroundToken)
        assertEquals("theme.text.paper", h.state.textToken)
        assertEquals("theme.accent.gold", h.state.accentToken)
    }

    @Test
    fun `night theme resolves three token keys`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("night", -1, 1000L))
        assertEquals("night", h.state.kind)
        assertEquals("theme.bg.night", h.state.backgroundToken)
        assertEquals("theme.text.night", h.state.textToken)
        assertEquals("theme.accent.moon", h.state.accentToken)
    }

    @Test
    fun `eyecare theme resolves three token keys`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("eyecare", -1, 1000L))
        assertEquals("eyecare", h.state.kind)
        assertEquals("theme.bg.eyecare", h.state.backgroundToken)
        assertEquals("theme.text.eyecare", h.state.textToken)
        assertEquals("theme.accent.jade", h.state.accentToken)
    }

    @Test
    fun `paper default transition is 320 millis`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("paper", -1, 1000L))
        assertEquals(320, h.state.transitionMs)
    }

    @Test
    fun `night default transition is 360 millis`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("night", -1, 1000L))
        assertEquals(360, h.state.transitionMs)
    }

    @Test
    fun `eyecare default transition is 260 millis`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("eyecare", -1, 1000L))
        assertEquals(260, h.state.transitionMs)
    }

    @Test
    fun `chinese alias maps to paper row`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("纸", -1, 1000L))
        assertEquals("paper", h.state.kind)
        assertEquals("theme.accent.gold", h.state.accentToken)
    }

    @Test
    fun `unknown theme rejects as invalid`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("sepia", -1, 1000L))
        assertEquals(ThemeStage.Failed, h.stage)
        assertEquals(ThemeMark.INVALID, h.lastMark)
    }

    @Test
    fun `in range override transition is kept`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("paper", 200, 1000L))
        assertEquals(200, h.state.transitionMs)
        assertEquals(ThemeStage.Ready, h.stage)
    }

    @Test
    fun `override below minimum clamps to 80 and degrades`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("night", 12, 1000L))
        assertEquals(80, h.state.transitionMs)
        assertEquals(ThemeStage.Degraded, h.stage)
    }

    @Test
    fun `override above maximum clamps to 800 and degrades`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("eyecare", 9999, 1000L))
        assertEquals(800, h.state.transitionMs)
        assertEquals(ThemeStage.Degraded, h.stage)
    }

    @Test
    fun `from kind records previous theme`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("night", -1, 1000L))
        h.dispatch(ThemeEvent.Switch("paper", -1, 1000L))
        assertEquals("night", h.state.fromKind)
        assertEquals("paper", h.state.kind)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("night", -1, 1000L))
        h.dispatch(ThemeEvent.Reset)
        assertEquals(ThemeStage.Empty, h.stage)
        assertEquals("", h.state.kind)
    }

    @Test
    fun `snapshot keeps latest transition and switched count`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("paper", 200, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["switchedCount"])
        assertEquals(200, snap["transitionSnap"])
    }

    @Test
    fun `ready clears hint and reason`() {
        val h = host()
        h.dispatch(ThemeEvent.Switch("paper", -1, 1000L))
        assertEquals(ThemeMark.PLAIN, h.lastMark)
        assertEquals("", h.lastHint)
        assertEquals("", h.reason)
    }

    @Test
    fun `fail reset clear hint and unknown reason`() {
        val failed = host()
        failed.dispatch(ThemeEvent.Fail("theme-crash"))
        assertEquals(ThemeMark.FAILED, failed.lastMark)
        assertEquals("theme-failed", failed.lastHint)

        failed.dispatch(ThemeEvent.Reset)
        assertEquals(ThemeMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)

        val unknown = host()
        unknown.dispatch(ThemeEvent.Switch("sepia", -1, 1000L))
        assertEquals("theme-kind-unknown", unknown.reason)
        assertEquals(1, unknown.stats.rejectedCount)
    }
}
