package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingsession.SessionMark
import io.legado.app.core.host.readingsession.SessionStage
import io.legado.app.ui.config.readercore.bridge.ReadingSessionBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 阅读会话桥接缝单测：经 [ReadingSessionBridge] 对 core 会话记账状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：开口会话内翻页计数累加；
 *  - 空态：未开口翻页被拒，落 Empty；
 *  - 暂停 / 恢复：恢复后退出暂停态，会话不丢。
 */
class ReadingSessionBridgeTest {

    @Test
    fun `begin then turn page counts the page`() {
        val bridge = ReadingSessionBridge()
        bridge.begin(bookId = "book-a", atMs = 0L)
        bridge.turnPage()
        assertEquals(SessionStage.Ready, bridge.stage())
        assertEquals(1, bridge.state().pagesTurned)
        assertFalse(bridge.state().paused)
    }

    @Test
    fun `turn page before begin is rejected`() {
        val bridge = ReadingSessionBridge()
        bridge.turnPage()
        assertEquals(SessionStage.Empty, bridge.stage())
        assertEquals(SessionMark.REJECTED, bridge.lastMark())
        assertEquals(0, bridge.state().pagesTurned)
    }

    @Test
    fun `pause then resume leaves session active`() {
        val bridge = ReadingSessionBridge()
        bridge.begin(bookId = "book-a", atMs = 0L)
        bridge.pause(atMs = 10_000L)
        assertEquals(true, bridge.state().paused)
        bridge.resume(atMs = 12_000L)
        assertFalse(bridge.state().paused)
        assertEquals(10_000L, bridge.state().activeMs)
    }
}
