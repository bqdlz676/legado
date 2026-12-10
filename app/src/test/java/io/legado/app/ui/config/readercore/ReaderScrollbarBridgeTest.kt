package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readerscrollbar.ScrollbarMark
import io.legado.app.core.host.readerscrollbar.ScrollbarStage
import io.legado.app.ui.config.readercore.bridge.ReaderScrollbarBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读滚动条桥接缝单测：经 [ReaderScrollbarBridge] 对 core 滚动条状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：高内容滑块可见，进度从 0 起算；
 *  - 空态 / 短内容：内容不高于视口滑块隐藏，偏移恒 0；
 *  - 非法输入：越界偏移由 core 钳到可滚范围，记 CLAMPED。
 */
class ReaderScrollbarBridgeTest {

    @Test
    fun `tall content shows visible thumb at zero progress`() {
        val bridge = ReaderScrollbarBridge()
        bridge.measure(content = 1000, viewport = 400)
        assertEquals(ScrollbarStage.Ready, bridge.stage())
        assertTrue(bridge.state().thumbVisible)
        assertEquals(0, bridge.state().offset)
        assertEquals(0.0, bridge.progress(), 0.0001)
    }

    @Test
    fun `short content hides thumb and keeps offset zero`() {
        val bridge = ReaderScrollbarBridge()
        bridge.measure(content = 300, viewport = 400)
        assertFalse(bridge.state().thumbVisible)
        assertEquals(0, bridge.state().offset)
        assertEquals(ScrollbarMark.HIDDEN, bridge.lastMark())
    }

    @Test
    fun `out of range offset is clamped to scroll span`() {
        val bridge = ReaderScrollbarBridge()
        bridge.measure(content = 1000, viewport = 400)
        bridge.scroll(5_000)
        assertEquals(600, bridge.state().offset)
        assertEquals(ScrollbarMark.CLAMPED, bridge.lastMark())
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
    }
}
