package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-31 接线验收：CampaignController 遭遇战调用点已切到 CombatResolver 五参重载，
 * 守方地形由格面读数传入。本测试把守接线口径——
 *
 * 1. 平原地形下五参与既有四参逐值等价（旧行为不被接线改动破坏）；
 * 2. 地形 / 士气 / 断粮三类矩阵系数进入裁决后，损耗数值随矩阵方向变化；
 * 3. resolver 是纯计算：结算前后双方 Corps 状态字段不得被改写，状态扣减由控制器 applyLoss 执行。
 *
 * 口径：纯 JVM 穷举，无时钟无随机；既有伏击 ×2.0、高地 ×1.5、损耗率 0.4 不被新表覆盖。
 * 本环境禁本地编译，测试能否跑绿以 push 后云端 CI 为准。
 */
class CombatMatrixWireTest {

    private fun corps(
        id: String,
        type: ArmyType = ArmyType.REGULAR,
        strength: Double = 10.0,
        morale: Morale = Morale.STEADY,
        supply: Int = 5,
        supplyCutTurns: Int = 0,
    ) = Corps(
        id = id,
        name = id,
        sideId = "a",
        role = FactionRole.OWN,
        type = type,
        strength = strength,
        fatigue = 0.0,
        morale = morale,
        intent = Intent.HOLD,
        position = Cell(16, 16),
        latLng = Geo(0.0, 0.0),
        target = null,
        supply = supply,
        supplyCutTurns = supplyCutTurns,
        alive = true,
        surrendered = false,
        exposed = false,
        highGround = false,
        route = emptyList(),
        lastKnown = emptyMap(),
        visionRadiusCells = 4,
    )

    // ① 平原五参与四参旧行为逐值等价：接线只补地形位，中性地形下不得改既有裁决结果。
    @Test
    fun `接线-01 平原五参与四参旧行为逐值等价`() {
        val attacker = corps("a", ArmyType.REGULAR, strength = 10.0)
        val defender = corps("d", ArmyType.REGULAR, strength = 10.0)

        val legacy = CombatResolver.resolve(attacker, defender, false, false)
        val wired = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.PLAIN)

        assertEquals("攻方损耗应与四参旧口径一致", legacy.attackerLoss, wired.attackerLoss, 1e-9)
        assertEquals("守方损耗应与四参旧口径一致", legacy.defenderLoss, wired.defenderLoss, 1e-9)
        assertEquals("胜负判定应一致", legacy.attackerWon, wired.attackerWon)
        assertEquals("后撤判定应一致", legacy.defenderRetreated, wired.defenderRetreated)
    }

    // ② 地形矩阵：山地据守抬高守方效率，守方损耗更小、攻方损耗更大（与 MatrixTest 山地条同方向）。
    @Test
    fun `接线-02 山地守方损耗小于平原守方`() {
        val attacker = corps("a", strength = 10.0)
        val plain = corps("d", strength = 10.0)
        val mountain = corps("d", strength = 10.0)

        val plainOut = CombatResolver.resolve(attacker, plain, false, false, TerrainKind.PLAIN)
        val mtOut = CombatResolver.resolve(attacker, mountain, false, false, TerrainKind.MOUNTAIN)

        assertTrue("山地守方损耗应小于平原守方", mtOut.defenderLoss < plainOut.defenderLoss)
        assertTrue("山地对局攻方损耗应大于平原对局", mtOut.attackerLoss > plainOut.attackerLoss)
    }

    // ③ 士气矩阵：BROKEN 守方组织度崩塌，承受更大损耗；STEADY 为中性基准。
    @Test
    fun `接线-03 BROKEN 守方损耗大于 STEADY 守方`() {
        val attacker = corps("a", strength = 10.0)
        val steady = corps("d", strength = 10.0, morale = Morale.STEADY)
        val broken = corps("d", strength = 10.0, morale = Morale.BROKEN)

        val outSteady = CombatResolver.resolve(attacker, steady, false, false, TerrainKind.PLAIN)
        val outBroken = CombatResolver.resolve(attacker, broken, false, false, TerrainKind.PLAIN)

        assertTrue("BROKEN 守方损耗应大于 STEADY 守方", outBroken.defenderLoss > outSteady.defenderLoss)
    }

    // ④ 断粮矩阵：断粮超阈攻方效率折减，自身承担更多损耗；足粮攻方为中性基准。
    @Test
    fun `接线-04 断粮超阈攻方损耗大于足粮攻方`() {
        val defender = corps("d", strength = 10.0)
        val fed = corps("a", strength = 10.0, supply = 5, supplyCutTurns = 0)
        val starved = corps("a", strength = 10.0, supply = 0, supplyCutTurns = MoraleSystem.SUPPLY_CUT_TURNS + 1)

        val fedOut = CombatResolver.resolve(fed, defender, false, false, TerrainKind.PLAIN)
        val starvedOut = CombatResolver.resolve(starved, defender, false, false, TerrainKind.PLAIN)

        assertTrue("断粮超阈攻方损耗应大于足粮攻方", starvedOut.attackerLoss > fedOut.attackerLoss)
    }

    // ⑤ 纯函数不改输入：结算前后双方兵力 / 士气 / 补给 / 高地 / 暴露 / 存活字段逐字段不变。
    @Test
    fun `接线-05 结算不改双方输入状态`() {
        val attacker = corps("a", ArmyType.REGULAR, strength = 10.0, morale = Morale.WAVERING)
        val defender = corps("d", ArmyType.MILITIA, strength = 10.0, supply = 0, supplyCutTurns = 3)

        data class Snapshot(
            val strength: Double, val morale: Morale, val supply: Int,
            val supplyCutTurns: Int, val highGround: Boolean, val exposed: Boolean,
            val alive: Boolean, val surrendered: Boolean,
        )
        fun Corps.snapshot() = Snapshot(strength, morale, supply, supplyCutTurns, highGround, exposed, alive, surrendered)

        val beforeA = attacker.snapshot()
        val beforeD = defender.snapshot()

        CombatResolver.resolve(attacker, defender, ambushed = true, highGroundDef = true, TerrainKind.HILL)

        assertEquals("攻方状态不得被 resolver 改写", beforeA, attacker.snapshot())
        assertEquals("守方状态不得被 resolver 改写", beforeD, defender.snapshot())
    }
}
