package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainKind
import io.legado.app.ui.map.crossing.terrain.HeightRaster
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

    // ⑥ 控制器级接线验收：经 CampaignController.step() 真实遭遇路径，守方格面地形进入裁决。
    // 直调 resolver 只能证明五参重载可用；本例把两军摆进控制器棋盘，由 resolveEncounters 经
    // 地图读数 map.kindAt 取守方当前格面类别传入。调用点若退回四参（格面地形被丢），两组场景
    // 将得到同一组平原数值，控制器级「丘陵守方损耗 < 平原守方损耗」断言即不成立。
    // 口径说明：控制器一回合内双方可能互相接战一次，守方败退还会移位；攻方累计损耗被二次接战 /
    // 败退路径搅混，故控制器层只把守方损耗方向锁死，攻方方向在 resolver 直调层复核。
    @Test
    fun `接线-06 控制器遭遇路径：守方格面丘陵地形进入裁决`() {
        val plain = driveControllerEncounter(PLAIN_PIXEL)
        val hill = driveControllerEncounter(HILL_PIXEL)

        // 遭遇确实发生：双方累计损耗均大于零，避免空白 / 未接战把方向断言放空。
        assertTrue("平原对局双方本回合接战", plain.first.losses > 0.0 && plain.second.losses > 0.0)
        assertTrue("丘陵对局双方本回合接战", hill.first.losses > 0.0 && hill.second.losses > 0.0)

        // 控制器级方向：丘陵据守抬高守方效率，守方累计损耗小于平原对局守方。
        assertTrue("丘陵守方累计损耗应小于平原守方", hill.second.losses < plain.second.losses)

        // resolver 方向复核：同态势五参下丘陵守方损耗更小、攻方损耗更大，与控制器观测方向一致。
        val attacker = corps("a", strength = 10.0)
        val defender = corps("d", strength = 10.0)
        val plainOut = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.PLAIN)
        val hillOut = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.HILL)
        assertTrue("resolver 丘陵守方损耗应小于平原守方", hillOut.defenderLoss < plainOut.defenderLoss)
        assertTrue("resolver 丘陵攻方损耗应大于平原攻方", hillOut.attackerLoss > plainOut.attackerLoss)

        // 四参回退反证：四参按 PLAIN 中性处理；丘陵五参与四参守 / 攻损耗数值不等。
        // 退回四参后控制器读不到格面地形，地形项被整条丢掉。
        val legacy = CombatResolver.resolve(attacker, defender, false, false)
        assertTrue("五参丘陵守方损耗应与四参平原不同", hillOut.defenderLoss != legacy.defenderLoss)
        assertTrue("五参丘陵攻方损耗应与四参平原不同", hillOut.attackerLoss != legacy.attackerLoss)
    }

    /**
     * 装载两军相邻接敌的控制器，推进一回合后返回（攻方 a1，守方 c1）。
     * 守方落点格（17,16）的高程像素由 [defenderPixel] 控制；其余格面取中性平原像素。
     */
    private fun driveControllerEncounter(defenderPixel: Int): Pair<Corps, Corps> {
        val data = IntArray(GRID * GRID) { PLAIN_PIXEL }
        data[DEFENDER_ROW * GRID + DEFENDER_COL] = defenderPixel
        val raster = HeightRaster.create(GRID, GRID, data, degradedHint = false)
        val controller = CampaignController.load(ENCOUNTER_JSON, raster, "a")
        controller.step()
        val attacker = controller.corps.first { it.id == "a1" }
        val defender = controller.corps.first { it.id == "c1" }
        return attacker to defender
    }

    private companion object {
        const val GRID = 32
        const val DEFENDER_ROW = 17
        const val DEFENDER_COL = 16

        // 像素 5 → 约 137m（PLAIN）；像素 15 → 约 411m（HILL）。阈值取 TerrainKind.fromMeters 口径。
        const val PLAIN_PIXEL = 5
        const val HILL_PIXEL = 15

        const val ENCOUNTER_JSON: String = """
{
  "id": "goty43-ctrl-matrix",
  "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
  "duration": 10,
  "victory": { "type": "annihilate", "target": "c1", "side": "a" },
  "sides": [ { "id": "a" }, { "id": "c" } ],
  "armies": [
    { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.0, 0.0],
      "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" },
    { "id": "c1", "name": "丙", "side": "c", "initialPos": [0.0, -0.030],
      "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" }
  ]
}
"""
    }
}
