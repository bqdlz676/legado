package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胜利进度投影单测（纯 JVM）。
 *
 * 把守：进度随事实推进单调不降低；终局档位 / 胜者只透传快照；空表缺字段回落 0 不崩；
 * 同输入复算确定相等；投影不修改输入军队与据点表。裁决口径仍以 [VictoryCheckerTest] 为准。
 */
class VictoryProgressTest {

    private val point = Geo(lat = 28.35, lng = 105.85)
    private val pointKey = "${"%.4f".format(point.lng)},${"%.4f".format(point.lat)}"

    private fun corps(
        id: String,
        side: String,
        strength: Double = 5.0,
        morale: Morale = Morale.STEADY,
        alive: Boolean = true,
        surrendered: Boolean = false,
        role: FactionRole = FactionRole.OWN,
        latLng: Geo? = null,
        losses: Double = 0.0,
    ) = Corps(
        id = id,
        name = id,
        sideId = side,
        role = role,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = morale,
        intent = Intent.HOLD,
        position = Cell(16, 16),
        latLng = latLng ?: point,
        target = null,
        supply = 5,
        supplyCutTurns = 0,
        alive = alive,
        surrendered = surrendered,
        exposed = false,
        highGround = false,
        route = emptyList(),
        lastKnown = emptyMap(),
        visionRadiusCells = 4,
        losses = losses,
    )

    private fun view(side: String) = CorpsView(
        id = "v",
        name = "v",
        sideId = side,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 5.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        lat = point.lat,
        lng = point.lng,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = emptyList(),
    )

    private fun snapshot(status: BattleStatus, winner: String?, turn: Int) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winner,
        corps = listOf(view("a")),
        events = emptyList(),
    )

    @Test
    fun `① 事实推进时进度单调不降低（占点 / 防守回合 / 敌军溃散）`() {
        // CAPTURE：0 回合 → 已守 2 回合 → 守满 3 回合，占点进度只升不降。
        val captureDef = VictoryDef(VictoryType.CAPTURE, null, "a", point, 3, "AND", emptyList())
        val captureEarly = project(captureDef, emptyList(), turn = 2, captureHold = emptyMap())
        val captureMid = project(captureDef, emptyList(), turn = 2, captureHold = mapOf(pointKey to 2))
        val captureDone = project(captureDef, emptyList(), turn = 2, captureHold = mapOf(pointKey to 3))
        assertTrue(captureMid.conditions[0].percent >= captureEarly.conditions[0].percent)
        assertTrue(captureDone.conditions[0].percent >= captureMid.conditions[0].percent)
        assertEquals(100, captureDone.conditions[0].percent)
        assertTrue(captureDone.conditions[0].met)

        // DEFEND：回合从 5 推到 20，防守进度按已撑回合占比只升不降。
        val defendDef = VictoryDef(VictoryType.DEFEND, null, "a", point, 3, "AND", emptyList())
        val defenders = listOf(corps("a1", "a", strength = 8.0))
        val defendEarly = project(defendDef, defenders, turn = 5, holders = mapOf(pointKey to "a"))
        val defendLate = project(defendDef, defenders, turn = 20, holders = mapOf(pointKey to "a"))
        assertTrue(defendLate.conditions[0].percent >= defendEarly.conditions[0].percent)

        // ROUT：敌军从高昂到全溃，溃散占比只升不降。
        val routDef = VictoryDef(VictoryType.ROUT, null, "a", null, 3, "AND", emptyList())
        val routEarly = project(routDef, listOf(corps("b1", "b", morale = Morale.HIGH)), turn = 5)
        val routLate = project(routDef, listOf(corps("b1", "b", morale = Morale.BROKEN)), turn = 5)
        assertTrue(routLate.conditions[0].percent >= routEarly.conditions[0].percent)
        assertTrue(routLate.conditions[0].met)
    }

    @Test
    fun `② 已达成胜利时对应条件达标，终局档位与胜者和快照一致`() {
        val def = VictoryDef(VictoryType.ANNIHILATE, "b1", "a", null, 3, "AND", emptyList())
        val army = listOf(corps("b1", "b", alive = false, strength = 0.0))
        val snap = snapshot(BattleStatus.VICTORY, winner = "a", turn = 5)
        val p = project(def, army, turn = 5, snapshot = snap)

        assertTrue(p.conditions[0].met)
        assertEquals(100, p.conditions[0].percent)
        assertEquals(BattleStatus.VICTORY, p.status)
        assertEquals("a", p.winnerSide)
        assertTrue(p.finished)
    }

    @Test
    fun `③ 空表 / 缺字段输入不崩，进度回落 0 且不臆造胜者`() {
        val routDef = VictoryDef(VictoryType.ROUT, null, "a", null, 3, "AND", emptyList())
        val p = project(routDef, emptyList(), turn = 5, snapshot = null)

        assertFalse(p.conditions[0].met)
        assertEquals(0, p.conditions[0].percent)
        assertEquals(BattleStatus.ONGOING, p.status)
        assertEquals(null, p.winnerSide)
        assertTrue(p.overallPercent in 0..100)

        // REACH_POINT：己方无军、据点表缺记录，距离梯度回落 0，不抛。
        val reachDef = VictoryDef(VictoryType.REACH_POINT, null, "a", point, 3, "AND", emptyList())
        val reachP = project(reachDef, emptyList(), turn = 5, snapshot = null)
        assertEquals(0, reachP.conditions[0].percent)
        assertFalse(reachP.conditions[0].met)
    }

    @Test
    fun `④ 同一输入复算结果确定相等`() {
        val def = VictoryDef(VictoryType.CAPTURE, null, "a", point, 3, "AND", emptyList())
        val once = project(def, emptyList(), turn = 4, captureHold = mapOf(pointKey to 1))
        val twice = project(def, emptyList(), turn = 4, captureHold = mapOf(pointKey to 1))
        assertEquals(once, twice)
    }

    @Test
    fun `⑤ 投影不修改输入军队、据点表与盟友集合（不可变回查）`() {
        val def = VictoryDef(VictoryType.DEFEND, null, "a", point, 3, "AND", emptyList())
        val army = mutableListOf(corps("a1", "a", strength = 8.0, morale = Morale.STEADY))
        val holders = mutableMapOf(pointKey to "a")
        val allies = mutableSetOf<String>()

        val beforeStrength = army[0].strength
        val beforeMorale = army[0].morale
        val beforeAlive = army[0].alive
        val beforeHolderSize = holders.size
        val beforeAllySize = allies.size

        project(def, army, turn = 10, holders = holders, allies = allies)

        assertEquals(beforeStrength, army[0].strength, 0.0)
        assertEquals(beforeMorale, army[0].morale)
        assertEquals(beforeAlive, army[0].alive)
        assertEquals(beforeHolderSize, holders.size)
        assertEquals(beforeAllySize, allies.size)
        assertEquals("a", holders[pointKey])
    }

    @Test
    fun `附：COMPOUND AND 取子条件最小进度，OR 取最大进度`() {
        val subRout = VictoryDef(VictoryType.ROUT, null, "a", null, 3, "AND", emptyList())
        val subReach = VictoryDef(VictoryType.REACH_POINT, null, "a", point, 3, "AND", emptyList())
        // 敌军全溃（ROUT 100），但己方无人到点（REACH 0）。
        val army = listOf(
            corps("b1", "b", morale = Morale.BROKEN),
            corps("a1", "a", latLng = Geo(point.lat + 0.5, point.lng)),
        )
        val andDef = VictoryDef(VictoryType.COMPOUND, null, "a", null, 3, "AND", listOf(subRout, subReach))
        val andP = project(andDef, army, turn = 5)
        assertFalse(andP.conditions[0].met)
        assertEquals(0, andP.overallPercent)

        val orDef = VictoryDef(VictoryType.COMPOUND, null, "a", null, 3, "OR", listOf(subRout, subReach))
        val orP = project(orDef, army, turn = 5)
        assertTrue(orP.conditions[0].met)
        assertEquals(100, orP.overallPercent)
    }

    /** 测试侧投影入口：收拢默认空表 / 空盟友，字段与 [VictoryProgress.project] 对齐。 */
    private fun project(
        def: VictoryDef,
        army: List<Corps>,
        turn: Int,
        duration: Int = 30,
        captureHold: Map<String, Int> = emptyMap(),
        holders: Map<String, String> = emptyMap(),
        allies: Set<String> = emptySet(),
        snapshot: TurnSnapshot? = null,
    ) = VictoryProgress.project(
        def = def,
        corps = army,
        turn = turn,
        duration = duration,
        captureHoldTurns = captureHold,
        pointHolders = holders,
        alliedSideIds = allies,
        snapshot = snapshot,
    )
}
