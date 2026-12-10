package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pagestack.PagestackMark
import io.legado.app.core.host.pagestack.PagestackStage
import io.legado.app.core.host.pagestack.StackPage
import io.legado.app.ui.config.readercore.bridge.PageStackBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页堆桥：空态 / 栈内页镜像 / 空栈弹出被拒。 */
class PageStackBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = PageStackBridge()
        assertEquals(PagestackStage.Empty, bridge.stage())
        assertEquals(PagestackMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `dataReady and push mirror stack`() {
        val bridge = PageStackBridge()
        bridge.dataReady(listOf(StackPage(0, "卷一"), StackPage(1, "卷二")))
        val state = bridge.push("卷三")
        assertEquals(3, state.pages.size)
        assertEquals(3, state.depth)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 2)
    }

    @Test
    fun `pop on empty stack rejected`() {
        val bridge = PageStackBridge()
        bridge.pop()
        assertEquals(PagestackMark.REJECTED, bridge.lastMark())
        assertTrue((bridge.stats().snapshot()["rejectedCount"] ?: 0) >= 1)
    }
}
