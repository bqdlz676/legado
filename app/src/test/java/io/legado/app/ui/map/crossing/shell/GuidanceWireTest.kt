package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.GuidanceStep
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P3-16 引导壳层纯函数单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守：活跃步骤文案非空且互不相同、终态不出提示；确认按钮仅观察步挂；跳过入口随未走完步骤挂；
 * 观测信号装配在快照缺失时安全回落，快照与 intentSet 如实透传。状态转移口径不在本层覆盖。
 */
class GuidanceWireTest {

    private fun snap(turn: Int = 1) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = BattleStatus.ONGOING,
        winnerSide = null,
        corps = emptyList(),
        events = emptyList(),
    )

    @Test
    fun `五个活跃步骤文案非空且互不相同，终态不出提示`() {
        val activeSteps = GuidanceStep.entries.filter { it != GuidanceStep.DONE }

        activeSteps.forEach { step ->
            assertTrue("${step.name} 提示文案非空", GuidanceWire.promptFor(step).isNotBlank())
        }
        assertEquals(activeSteps.size, activeSteps.map { GuidanceWire.promptFor(it) }.distinct().size)
        assertTrue(GuidanceWire.promptFor(GuidanceStep.DONE).isEmpty())
    }

    @Test
    fun `确认按钮仅观察步显示，其余步骤不给确认入口`() {
        assertTrue(GuidanceWire.showConfirm(GuidanceStep.OBSERVE_CONTACT))
        GuidanceStep.entries.filter { it != GuidanceStep.OBSERVE_CONTACT }.forEach { step ->
            assertFalse("${step.name} 不挂确认按钮", GuidanceWire.showConfirm(step))
        }
    }

    @Test
    fun `未走完步骤挂跳过入口，终态不挂`() {
        GuidanceStep.entries.filter { it != GuidanceStep.DONE }.forEach { step ->
            assertTrue("${step.name} 挂跳过入口", GuidanceWire.showDismiss(step))
        }
        assertFalse(GuidanceWire.showDismiss(GuidanceStep.DONE))
    }

    @Test
    fun `快照缺失时观测装配安全回落为空快照`() {
        val observation = GuidanceWire.observation(snapshot = null, intentSet = false)

        assertNull(observation.snapshot)
        assertFalse(observation.intentSet)
    }

    @Test
    fun `观测装配如实透传快照与意图已定标记`() {
        val snapshot = snap(turn = 3)

        val observation = GuidanceWire.observation(snapshot, intentSet = true)

        assertEquals(snapshot, observation.snapshot)
        assertTrue(observation.intentSet)
    }

    @Test
    fun `步骤与文案一一对应不串步`() {
        assertEquals("点选一名部队，开始部署", GuidanceWire.promptFor(GuidanceStep.SELECT_PIECE))
        assertEquals("为所选部队设定行动意图", GuidanceWire.promptFor(GuidanceStep.ISSUE_ORDER))
        assertEquals("推进一回合，看战局变化", GuidanceWire.promptFor(GuidanceStep.ADVANCE_ROUND))
        assertEquals("观察接战或情报雾，确认后点已观察", GuidanceWire.promptFor(GuidanceStep.OBSERVE_CONTACT))
        assertEquals("点开一名部队的详情卡查看", GuidanceWire.promptFor(GuidanceStep.OPEN_DETAIL_CARD))
    }
}
