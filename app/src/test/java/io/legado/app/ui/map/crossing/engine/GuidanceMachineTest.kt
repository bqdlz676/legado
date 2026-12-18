package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M8 新手引导状态机纯函数单测（纯 JVM）。
 * 把守：正常流程顺序推进至终态、乱序 / 重复 / 无关信号幂等不崩、跳过永久不提示且可复位、
 * 同输入复算确定相等、观察步缺事实不被陈旧信号带跳。
 */
class GuidanceMachineTest {

    private fun snapshot(
        events: List<EventEntry> = emptyList(),
        corps: List<CorpsView> = emptyList(),
    ) = TurnSnapshot(
        turn = 0,
        elapsedDays = 0,
        status = BattleStatus.ONGOING,
        winnerSide = null,
        corps = corps,
        events = events,
    )

    private fun view(observed: Boolean = true, exposed: Boolean = false) = CorpsView(
        id = "corps-1",
        name = "corps-1",
        sideId = "A",
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 5.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = Intent.HOLD,
        lat = 28.35,
        lng = 105.85,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = emptyList(),
        observed = observed,
        exposed = exposed,
    )

    @Test
    fun `正常流程按步骤顺序推进直至完成，完成后不再给提示`() {
        var machine = GuidanceMachine()
        assertTrue("起步停在第一步", machine.step == GuidanceStep.SELECT_PIECE)
        assertTrue(machine.showPrompt)

        machine = machine.advance(GuidanceEvent.PIECE_SELECTED)
        assertEquals(GuidanceStep.ISSUE_ORDER, machine.step)

        machine = machine.advance(GuidanceEvent.ORDER_ISSUED)
        assertEquals(GuidanceStep.ADVANCE_ROUND, machine.step)

        machine = machine.advance(GuidanceEvent.ROUND_ADVANCED)
        assertEquals(GuidanceStep.OBSERVE_CONTACT, machine.step)

        val contactObs = GuidanceObservation(
            snapshot = snapshot(events = listOf(EventEntry(EventAttribution.FRIENDLY, "遭遇敌军"))),
        )
        machine = machine.advance(GuidanceEvent.CONTACT_OBSERVED, contactObs)
        assertEquals(GuidanceStep.OPEN_DETAIL_CARD, machine.step)

        machine = machine.advance(GuidanceEvent.DETAIL_CARD_OPENED)
        assertEquals(GuidanceStep.DONE, machine.step)
        assertTrue(machine.done)
        assertFalse(machine.showPrompt)

        // 完成后再发任意信号：终态不动，提示不再出现
        val afterDone = machine.advance(GuidanceEvent.PIECE_SELECTED)
        assertEquals(GuidanceStep.DONE, afterDone.step)
        assertFalse(afterDone.showPrompt)
    }

    @Test
    fun `乱序重复无关信号不推进不崩，幂等`() {
        var machine = GuidanceMachine()

        // 乱序：下令 / 推进 / 开详情卡在选子步之前到达，全部停在原步
        machine = machine.advance(GuidanceEvent.ORDER_ISSUED)
        assertEquals(GuidanceStep.SELECT_PIECE, machine.step)
        machine = machine.advance(GuidanceEvent.ROUND_ADVANCED)
        assertEquals(GuidanceStep.SELECT_PIECE, machine.step)
        machine = machine.advance(GuidanceEvent.DETAIL_CARD_OPENED)
        assertEquals(GuidanceStep.SELECT_PIECE, machine.step)
        machine = machine.advance(GuidanceEvent.CONTACT_OBSERVED)
        assertEquals(GuidanceStep.SELECT_PIECE, machine.step)

        // 重复选子：第二次到达下一步，不重复推进
        machine = machine.advance(GuidanceEvent.PIECE_SELECTED)
        assertEquals(GuidanceStep.ISSUE_ORDER, machine.step)
        machine = machine.advance(GuidanceEvent.PIECE_SELECTED)
        assertEquals(GuidanceStep.ISSUE_ORDER, machine.step)

        // 无关事件（观察信号）停在下令步
        machine = machine.advance(GuidanceEvent.CONTACT_OBSERVED)
        assertEquals(GuidanceStep.ISSUE_ORDER, machine.step)
    }

    @Test
    fun `跳过之后任何信号都不再提示，重置后从头开始`() {
        var machine = GuidanceMachine().advance(GuidanceEvent.DISMISS)
        assertTrue(machine.skipped)
        assertTrue(machine.done)
        assertFalse(machine.showPrompt)

        // 跳过后再走完整事件序列：终态与跳过标记都不变，提示不再出现
        machine = machine
            .advance(GuidanceEvent.PIECE_SELECTED)
            .advance(GuidanceEvent.ORDER_ISSUED)
            .advance(GuidanceEvent.ROUND_ADVANCED)
            .advance(GuidanceEvent.DETAIL_CARD_OPENED)
        assertTrue(machine.skipped)
        assertFalse(machine.showPrompt)
        assertEquals(GuidanceStep.DONE, machine.step)

        // 新开局复位：回到第一步，跳过标记清除
        machine = machine.reset()
        assertEquals(GuidanceStep.SELECT_PIECE, machine.step)
        assertFalse(machine.skipped)
        assertFalse(machine.done)
        assertTrue(machine.showPrompt)
    }

    @Test
    fun `同输入复算确定相等`() {
        val first = GuidanceMachine()
            .advance(GuidanceEvent.PIECE_SELECTED)
            .advance(GuidanceEvent.ORDER_ISSUED)
            .advance(GuidanceEvent.ROUND_ADVANCED)

        val replay = GuidanceMachine()
            .advance(GuidanceEvent.PIECE_SELECTED)
            .advance(GuidanceEvent.ORDER_ISSUED)
            .advance(GuidanceEvent.ROUND_ADVANCED)

        assertEquals(first, replay)
        assertEquals(first.step, replay.step)
        assertEquals(first.done, replay.done)
        assertEquals(first.skipped, replay.skipped)
    }

    @Test
    fun `观察步缺真实事实时陈旧观察信号不完成`() {
        var machine = GuidanceMachine()
            .advance(GuidanceEvent.PIECE_SELECTED)
            .advance(GuidanceEvent.ORDER_ISSUED)
            .advance(GuidanceEvent.ROUND_ADVANCED)
        assertEquals(GuidanceStep.OBSERVE_CONTACT, machine.step)

        // 快照为空：无事件、无暴露、无情报雾，观察信号陈旧 → 停留观察步
        machine = machine.advance(GuidanceEvent.CONTACT_OBSERVED, GuidanceObservation(snapshot = snapshot()))
        assertEquals(GuidanceStep.OBSERVE_CONTACT, machine.step)

        // 存在未观测军队（情报雾）→ 观察步可完成
        val fogObs = GuidanceObservation(snapshot = snapshot(corps = listOf(view(observed = false))))
        machine = machine.advance(GuidanceEvent.CONTACT_OBSERVED, fogObs)
        assertEquals(GuidanceStep.OPEN_DETAIL_CARD, machine.step)
    }
}
