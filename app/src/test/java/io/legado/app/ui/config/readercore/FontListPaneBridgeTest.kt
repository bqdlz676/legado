package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontlistpane.FontItem
import io.legado.app.core.host.fontlistpane.FontListPaneMark
import io.legado.app.ui.config.readercore.bridge.FontListPaneBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 字体列表桥：空态 / 清单与单选镜像 / 未知家族判拒。 */
class FontListPaneBridgeTest {

    private val sample = listOf(
        FontItem("宋体", "/system/fonts/Song.ttf", 120_000L, false),
        FontItem("黑体", "/system/fonts/Hei.ttf", 98_000L, true),
        FontItem("楷体", "/system/fonts/Kai.ttf", 110_000L, false),
    )

    @Test
    fun `empty snapshot starts plain`() {
        val bridge = FontListPaneBridge()
        assertTrue(bridge.state().items.isEmpty())
        assertEquals("", bridge.state().filter)
        assertEquals(FontListPaneMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `data ready and select mirrors visible items`() {
        val bridge = FontListPaneBridge()
        bridge.dataReady(sample)
        bridge.select("宋体")
        val state = bridge.state()
        assertEquals(3, state.items.size)
        assertEquals(3, bridge.visibleItems().size)
        assertEquals("宋体", state.items.first { it.selected }.family)
    }

    @Test
    fun `select unknown family is rejected`() {
        val bridge = FontListPaneBridge()
        bridge.dataReady(sample)
        bridge.select("不存在字体")
        assertEquals(FontListPaneMark.REJECTED, bridge.lastMark())
    }
}
