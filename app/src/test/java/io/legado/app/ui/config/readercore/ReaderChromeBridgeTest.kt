package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readerchrome.ChromeMark
import io.legado.app.core.host.readerchrome.ChromeStage
import io.legado.app.ui.config.readercore.bridge.ReaderChromeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 顶底栏显隐桥接缝单测：经 [ReaderChromeBridge] 对 core 栏位状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：切换同时翻转顶底栏显隐；
 *  - 压制态：压制期 Show 被拒收，状态不变；
 *  - 非法输入：非法排期时刻进 Failed，记 INVALID。
 */
class ReaderChromeBridgeTest {

    @Test
    fun `toggle hides both bars`() {
        val bridge = ReaderChromeBridge()
        bridge.toggle()
        assertFalse(bridge.state().topVisible)
        assertFalse(bridge.state().bottomVisible)
        assertEquals(ChromeMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `suppressed show is rejected and keeps state`() {
        val bridge = ReaderChromeBridge()
        bridge.suppress(on = true)
        bridge.show()
        assertEquals(ChromeMark.SUPPRESSED, bridge.lastMark())
        assertEquals(true, bridge.state().topVisible)
        assertEquals(true, bridge.state().bottomVisible)
    }

    @Test
    fun `invalid schedule moment lands failed`() {
        val bridge = ReaderChromeBridge()
        bridge.scheduleHide(atMs = -1L, delayMs = 1_000L)
        assertEquals(ChromeStage.Failed, bridge.stage())
        assertEquals(ChromeMark.INVALID, bridge.lastMark())
        assertEquals("invalid-schedule", bridge.lastHint())
    }
}
