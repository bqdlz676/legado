package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readinggoal.ReadingGoalMark
import io.legado.app.core.host.readinggoal.ReadingGoalStage
import io.legado.app.ui.config.readercore.bridge.ReadingGoalBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读目标桥接缝单测：经 [ReadingGoalBridge] 对 core 目标状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：累计分钟达当日目标置 achieved；
 *  - 空态：未设定目标时累加分钟被驳回，落 Empty；
 *  - 非法输入：负分钟数按非法处理，不进快照并落 Degraded。
 */
class ReadingGoalBridgeTest {

    @Test
    fun `add minutes reaching daily target marks achieved`() {
        val bridge = ReadingGoalBridge()
        bridge.setTarget(minutesPerDay = 30, booksPerMonth = 2)
        bridge.addMinutes(30)
        assertTrue(bridge.state().achieved)
        assertEquals(30, bridge.state().todayMinutes)
        assertEquals(ReadingGoalStage.Ready, bridge.stage())
    }

    @Test
    fun `add minutes before target is rejected and stays empty`() {
        val bridge = ReadingGoalBridge()
        bridge.addMinutes(10)
        assertEquals(ReadingGoalStage.Empty, bridge.stage())
        assertEquals(ReadingGoalMark.REJECTED, bridge.lastMark())
        assertFalse(bridge.state().achieved)
    }

    @Test
    fun `negative minutes are invalid and degrade stage`() {
        val bridge = ReadingGoalBridge()
        bridge.setTarget(minutesPerDay = 30, booksPerMonth = 2)
        bridge.addMinutes(-5)
        assertEquals(ReadingGoalMark.INVALID, bridge.lastMark())
        assertEquals(0, bridge.state().todayMinutes)
        assertEquals(ReadingGoalStage.Degraded, bridge.stage())
    }
}
