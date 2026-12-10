package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pagethumb.ThumbMark
import io.legado.app.core.host.pagethumb.ThumbRole
import io.legado.app.ui.config.readercore.bridge.PageThumbBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/** 页缩略图桥：空态 / 总页当前页与标记镜像 / 越界钳制。 */
class PageThumbBridgeTest {

    @Test
    fun `empty snapshot has no total and first page`() {
        val bridge = PageThumbBridge()
        val state = bridge.state()
        assertEquals(0, state.total)
        assertEquals(1, state.current)
        assertEquals(0, state.marks.size)
    }

    @Test
    fun `set total move and data ready mirror marks`() {
        val bridge = PageThumbBridge()
        bridge.setTotal(20)
        bridge.dataReady(listOf(ThumbMark(3, "annot"), ThumbMark(8, "note")))
        val state = bridge.moveTo(5)
        assertEquals(20, state.total)
        assertEquals(5, state.current)
        assertEquals(2, state.marks.size)
    }

    @Test
    fun `move below one clamps to first page`() {
        val bridge = PageThumbBridge()
        bridge.setTotal(20)
        bridge.moveTo(-3)
        assertEquals(1, bridge.state().current)
        assertEquals(ThumbRole.CLAMPED, bridge.lastMark())
    }
}
