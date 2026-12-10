package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingtheme.ThemeKind
import io.legado.app.core.host.readingtheme.ThemeMark
import io.legado.app.core.host.readingtheme.ThemeStage
import io.legado.app.ui.config.readercore.bridge.ReadingThemeBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/** 阅读主题桥：空态 / 种类与自动夜间镜像 / 负光感落 Failed。 */
class ReadingThemeBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = ReadingThemeBridge()
        assertEquals(ThemeStage.Empty, bridge.stage())
        assertEquals(ThemeMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `setKind and autoNight echo state`() {
        val bridge = ReadingThemeBridge()
        bridge.setKind(ThemeKind.DAY)
        val state = bridge.autoNight(on = true)
        assertEquals(ThemeKind.DAY, state.kind)
        assertEquals(true, state.autoNight)
    }

    @Test
    fun `negative lux lands failed`() {
        val bridge = ReadingThemeBridge()
        bridge.autoNight(on = true)
        bridge.lightLevel(lux = -1)
        assertEquals(ThemeStage.Failed, bridge.stage())
        assertEquals(ThemeMark.INVALID, bridge.lastMark())
    }
}
