package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingsprint.ReadingSprintMark
import io.legado.app.core.host.readingsprint.ReadingSprintStage
import io.legado.app.core.host.readingsprint.SprintGoal
import io.legado.app.ui.config.readercore.bridge.ReadingSprintBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 阅读冲刺计时桥：空态 / 开始镜像 / 非正增量被拒。 */
class ReadingSprintBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = ReadingSprintBridge()
        assertEquals(ReadingSprintStage.Empty, bridge.stage())
        assertNull(bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["events"])
    }

    @Test
    fun `start echoes goal and marks ok`() {
        val bridge = ReadingSprintBridge()
        bridge.start(SprintGoal(rounds = 3, minutesPerRound = 25, breakMinutes = 5))
        assertEquals(3, bridge.state().goal?.rounds)
        assertEquals(ReadingSprintMark.OK, bridge.lastMark())
    }

    @Test
    fun `non-positive tick rejected`() {
        val bridge = ReadingSprintBridge()
        bridge.start(SprintGoal(rounds = 3, minutesPerRound = 25, breakMinutes = 5))
        bridge.tick(0L)
        assertEquals(ReadingSprintMark.REJECTED, bridge.lastMark())
        assertEquals(1, bridge.stats().snapshot()["rejected"])
    }
}
