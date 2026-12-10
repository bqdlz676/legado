package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingspeed.ReadingSpeedMark
import io.legado.app.core.host.readingspeed.ReadingSpeedStage
import io.legado.app.ui.config.readercore.bridge.ReadingSpeedBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读速度桥接缝单测：经 [ReadingSpeedBridge] 对 core 滑窗速率状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：窗口内样本折算 CPM，速率可观测；
 *  - 空态：零字数样本丢弃，无样本落 Empty；
 *  - 非法输入：时间回退样本被拒，不进样本序列。
 */
class ReadingSpeedBridgeTest {

    @Test
    fun `samples within window compute positive cpm`() {
        val bridge = ReadingSpeedBridge()
        bridge.sample(atMs = 0L, chars = 100)
        bridge.sample(atMs = 10_000L, chars = 120)
        assertEquals(ReadingSpeedStage.Ready, bridge.stage())
        assertEquals(2, bridge.state().samples.size)
        assertTrue(bridge.state().lastCpm > 0)
    }

    @Test
    fun `zero char sample is dropped and stays empty`() {
        val bridge = ReadingSpeedBridge()
        bridge.sample(atMs = 0L, chars = 0)
        assertEquals(ReadingSpeedStage.Empty, bridge.stage())
        assertEquals(ReadingSpeedMark.DROPPED, bridge.lastMark())
        assertEquals(0, bridge.state().samples.size)
    }

    @Test
    fun `regressed timestamp sample is rejected`() {
        val bridge = ReadingSpeedBridge()
        bridge.sample(atMs = 1_000L, chars = 100)
        bridge.sample(atMs = 500L, chars = 100)
        assertEquals(ReadingSpeedMark.REJECTED, bridge.lastMark())
        assertEquals(1, bridge.state().samples.size)
    }
}
