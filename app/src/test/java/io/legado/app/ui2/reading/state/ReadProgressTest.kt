package io.legado.app.ui2.reading.state

import io.legado.app.core.host.readprogress.ProgressMark
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.VolumePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 在读进度桥接行为单测：经 [ReadProgressBridge] / [ReadProgress] 门面对 core 进度状态机
 * 做断言。浮点断言一律带容差 [ReadProgressHost.EPSILON]，不用 == 比 Float；数值按 core
 * 实现真实输出手算得出，改坏行为即变红，不做子串放宽。
 */
class ReadProgressTest {

    private val eps = ReadProgressHost.EPSILON

    @Test
    fun `fresh bridge starts empty`() {
        val bridge = ReadProgressBridge()
        assertEquals(ProgressStage.Empty, bridge.stage())
        assertEquals(0f, bridge.snapshot().percent, eps)
        assertEquals(0, bridge.snapshot().remainingPages)
        assertTrue(bridge.snapshot().perVolume.isEmpty())
    }

    @Test
    fun `plan and update reports weighted percent and remaining`() {
        val bridge = ReadProgress.plan(listOf(VolumePlan(2, 10)))
        bridge.update(0, 5)
        val state = bridge.snapshot()

        assertEquals(0.25f, state.percent, eps)
        assertEquals(15, state.remainingPages)
        assertEquals(ProgressStage.Ready, bridge.stage())
    }

    @Test
    fun `zero total pages yields zero percent not nan and empty`() {
        val bridge = ReadProgress.plan(listOf(VolumePlan(2, 0)))
        bridge.update(0, 0)
        val state = bridge.snapshot()

        assertFalse(state.percent.isNaN())
        assertEquals(0f, state.percent, eps)
        assertEquals(0, state.remainingPages)
        assertEquals(ProgressStage.Empty, bridge.stage())
    }

    @Test
    fun `remaining never negative clamps to zero`() {
        val bridge = ReadProgress.plan(listOf(VolumePlan(1, 10)))
        bridge.update(0, 9)
        assertEquals(1, bridge.snapshot().remainingPages)

        bridge.update(0, 99)
        assertEquals(1, bridge.snapshot().remainingPages)
        assertTrue(bridge.snapshot().remainingPages >= 0)
        assertEquals(0.9f, bridge.snapshot().percent, eps)
    }

    @Test
    fun `missing volume kept as minus one slot and counted`() {
        val bridge = ReadProgress.plan(listOf(VolumePlan(2, 10), VolumePlan(2, 0)))
        bridge.update(0, 0)
        val state = bridge.snapshot()

        assertEquals(2, state.perVolume.size)
        assertEquals(ReadProgressHost.MISSING_SLOT, state.perVolume[1], eps)
        assertEquals(1, bridge.stats().missingVolumeCount)
        assertEquals(ProgressStage.Degraded, bridge.stage())
    }

    @Test
    fun `chapter beyond total clamps to last chapter`() {
        val bridge = ReadProgress.plan(listOf(VolumePlan(2, 10)))
        bridge.update(99, 0)

        assertEquals(ProgressMark.CLAMPED, bridge.lastMark())
        assertEquals(1, bridge.stats().clampedCount)
        assertEquals(0.5f, bridge.snapshot().percent, eps)
        assertEquals(10, bridge.snapshot().remainingPages)
    }

    @Test
    fun `update without plan rejected invalid`() {
        val bridge = ReadProgressBridge()
        bridge.update(0, 0)

        assertEquals(ProgressMark.INVALID, bridge.lastMark())
        assertEquals(1, bridge.stats().invalidCount)
        assertEquals(ProgressStage.Empty, bridge.stage())
    }

    @Test
    fun `two volumes report share before and after current`() {
        val bridge = ReadProgress.plan(
            listOf(VolumePlan(2, 10), VolumePlan(3, 20)),
        )
        bridge.update(1, 5)
        val state = bridge.snapshot()

        assertEquals(1f, state.perVolume[0], eps)
        assertEquals(0f, state.perVolume[1], eps)
        assertEquals(0.1875f, state.percent, eps)
    }
}
