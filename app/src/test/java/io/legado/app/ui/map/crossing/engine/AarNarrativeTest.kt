package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AAR 复盘叙述纯函数单测（纯 JVM）。
 * 把守：确定性逐字复现、刻度与夹具数值一致、空链 / 缺胜负不崩、
 * 未观测敌军不进叙述、入参快照不被改写、文案不含金句说教词。
 *
 * 类型锚点：叙述成品为 AarNarrative.AarNarrativeText（旧名 AarReport 因与 GOTY-05
 * AarScorer.kt 顶层同名类型冲突而更名），下方夹具变量显式标注该类型。
 */
class AarNarrativeTest {

    private fun view(
        id: String,
        name: String,
        sideId: String,
        strength: Double,
        role: FactionRole,
        observed: Boolean = true,
        alive: Boolean = true,
        surrendered: Boolean = false,
    ) = CorpsView(
        id = id,
        name = name,
        sideId = sideId,
        role = role,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = if (observed) Intent.HOLD else null,
        lat = 28.35,
        lng = 105.85,
        targetLat = if (observed) 28.35 else null,
        targetLng = if (observed) 105.85 else null,
        alive = alive,
        surrendered = surrendered,
        route = emptyList(),
        observed = observed,
        reportLat = if (observed) 28.35 else null,
        reportLng = if (observed) 105.85 else null,
    )

    private fun own(id: String, name: String, strength: Double) =
        view(id, name, "red", strength, FactionRole.OWN)

    private fun enemy(id: String, name: String, strength: Double) =
        view(id, name, "white", strength, FactionRole.ENEMY)

    private fun snap(
        turn: Int,
        corps: List<CorpsView>,
        status: BattleStatus = BattleStatus.ONGOING,
        winnerSide: String? = null,
    ) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = corps,
        events = emptyList(),
    )

    private fun twoTurnChain(): List<TurnSnapshot> = listOf(
        snap(1, listOf(own("r1", "红一军团", 10.0), enemy("w1", "黔军", 8.0))),
        snap(2, listOf(own("r1", "红一军团", 7.0), enemy("w1", "黔军", 6.0))),
    )

    @Test
    fun `同输入两次输出逐字相等`() {
        val snapshots = twoTurnChain()
        val first: AarNarrative.AarNarrativeText = AarNarrative.narrate(snapshots, "red")
        val second: AarNarrative.AarNarrativeText = AarNarrative.narrate(snapshots, "red")
        assertEquals(first.lines, second.lines)
        assertEquals(first, second)
    }

    @Test
    fun `正常快照含关键刻度且与夹具数值一致`() {
        val report: AarNarrative.AarNarrativeText = AarNarrative.narrate(twoTurnChain(), "red")
        assertEquals(2, report.turnCount)
        assertEquals(10, report.ownOpeningStrength)
        assertEquals(7, report.ownClosingStrength)
        assertTrue("开局行应带己方开局兵力 10", report.lines.any { it.contains("己方兵力 10") })
        assertTrue("开局行应带可观测敌军兵力 8", report.lines.any { it.contains("可观测敌军 8") })
        assertTrue("收束行应带己方余兵 7", report.lines.any { it.contains("余兵 7") })
        assertTrue("应标出最大折损回合", report.heaviestLossTurn != null)
    }

    @Test
    fun `空链与缺胜负字段不崩，返回兜底或克制文案`() {
        val empty: AarNarrative.AarNarrativeText = AarNarrative.narrate(emptyList(), "red")
        assertTrue("空链应回空或一句兜底", empty.lines.isEmpty() || empty.lines.size == 1)
        assertEquals(0, empty.turnCount)

        val noWinner: AarNarrative.AarNarrativeText = AarNarrative.narrate(
            listOf(snap(1, listOf(own("r1", "红一军团", 10.0)), winnerSide = null)),
            "red",
        )
        assertTrue(noWinner.lines.isNotEmpty())
        assertTrue(noWinner.lines.any { it.contains("未分胜负") })
    }

    @Test
    fun `未观测敌军不进叙述，其掩码兵力与军名不得出现`() {
        val hidden = view(
            id = "w9",
            name = "隐匿纵队",
            sideId = "white",
            strength = 999.0,
            role = FactionRole.ENEMY,
            observed = false,
        )
        val snapshots = listOf(
            snap(1, listOf(own("r1", "红一军团", 10.0), hidden)),
            snap(2, listOf(own("r1", "红一军团", 10.0), hidden)),
        )
        val report: AarNarrative.AarNarrativeText = AarNarrative.narrate(snapshots, "red")
        val joined = report.lines.joinToString(" ")
        assertFalse("未观测敌军军名不得出现在叙述中", joined.contains("隐匿纵队"))
        assertFalse("未观测敌军掩码兵力 999 不得出现在叙述中", joined.contains("999"))
        assertEquals(null, report.firstContactTurn)
    }

    @Test
    fun `不修改输入快照`() {
        val snapshots = twoTurnChain()
        val before = snapshots.map { snapshot ->
            snapshot.turn to snapshot.corps.map { it.id to it.strength }
        }
        AarNarrative.narrate(snapshots, "red")
        val after = snapshots.map { snapshot ->
            snapshot.turn to snapshot.corps.map { it.id to it.strength }
        }
        assertEquals(before, after)
    }

    @Test
    fun `文案不含励志金句与说教词`() {
        val banned = listOf("必胜", "命运", "奇迹", "加油", "必将", "宿命", "天意")
        val report: AarNarrative.AarNarrativeText = AarNarrative.narrate(twoTurnChain(), "red")
        report.lines.forEach { line ->
            banned.forEach { word ->
                assertFalse("禁用词「$word」出现在：$line", line.contains(word))
            }
        }
    }
}
