package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pagetheme.ThemeMark
import io.legado.app.ui.config.readercore.bridge.PageThemeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 页面主题桥：空态 / 主题与令牌镜像 / 上一主题记录。 */
class PageThemeBridgeTest {

    @Test
    fun `empty snapshot starts unconfigured`() {
        val bridge = PageThemeBridge()
        assertFalse(bridge.state().configured)
        assertEquals("", bridge.state().kind)
    }

    @Test
    fun `switch mirrors tokens and transition ms`() {
        val bridge = PageThemeBridge()
        val state = bridge.switch(kind = "night", transitionMs = 300, nowMs = 1_000L)
        assertEquals("night", state.kind)
        assertEquals(300, state.transitionMs)
        assertEquals("theme.bg.night", state.backgroundToken)
    }

    @Test
    fun `second switch records previous kind`() {
        val bridge = PageThemeBridge()
        bridge.switch(kind = "night", transitionMs = 300, nowMs = 1_000L)
        val state = bridge.switch(kind = "eyecare", transitionMs = 200, nowMs = 2_000L)
        assertEquals("eyecare", state.kind)
        assertEquals("night", state.fromKind)
        assertEquals(ThemeMark.PLAIN, bridge.lastMark())
    }
}
