package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readseal.ReadsealMark
import io.legado.app.core.host.readseal.ReadsealStage
import io.legado.app.ui.config.readercore.bridge.ReadSealBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 读印位桥接缝单测：经 [ReadSealBridge] 对 core 印位状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：每 3 章一枚印，印位枚数按章数收口；
 *  - 空态：章数 ≤0 不落印，落 Empty 并拒入；
 *  - 非法输入：印距越界由 core 钳到 [4, 24]，记 CLAMPED。
 */
class ReadSealBridgeTest {

    @Test
    fun `data ready places one dot per three chapters`() {
        val bridge = ReadSealBridge()
        bridge.dataReady(chapters = 12, annotatedCount = 0)
        assertEquals(ReadsealStage.Ready, bridge.stage())
        assertEquals(4, bridge.state().dots.size)
        assertEquals(ReadsealMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `non positive chapter count is rejected and stays empty`() {
        val bridge = ReadSealBridge()
        bridge.dataReady(chapters = 0, annotatedCount = 0)
        assertEquals(ReadsealStage.Empty, bridge.stage())
        assertEquals(ReadsealMark.REJECTED, bridge.lastMark())
        assertEquals(0, bridge.state().dots.size)
    }

    @Test
    fun `out of range gap is clamped by core`() {
        val bridge = ReadSealBridge()
        bridge.dataReady(chapters = 6, annotatedCount = 0)
        bridge.setGap(100f)
        assertEquals(24f, bridge.state().sealGap, 0.001f)
        assertEquals(ReadsealMark.CLAMPED, bridge.lastMark())
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
    }
}
