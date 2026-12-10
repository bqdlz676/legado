package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageshow.ShowMark
import io.legado.app.core.host.pageshow.ShowMode
import io.legado.app.core.host.pageshow.ShowStage
import io.legado.app.ui.config.readercore.bridge.PageShowBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 显示元素显隐桥：空态 / 模式解析镜像 / 失败落 Failed。 */
class PageShowBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = PageShowBridge()
        assertEquals(ShowStage.Empty, bridge.stage())
        assertEquals(ShowMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `resolve mirrors mode and entries`() {
        val bridge = PageShowBridge()
        val state = bridge.resolve(ShowMode.NORMAL, nowMs = 1_000L)
        assertTrue(state.resolved)
        assertEquals("NORMAL", state.mode)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `fail lands failed`() {
        val bridge = PageShowBridge()
        bridge.fail("解析失败")
        assertEquals(ShowStage.Failed, bridge.stage())
        assertEquals(ShowMark.FAILED, bridge.lastMark())
    }
}
