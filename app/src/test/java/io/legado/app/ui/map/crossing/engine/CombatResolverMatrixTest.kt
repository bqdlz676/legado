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
 * GOTY M5 交战修正矩阵验收：兵种相克 / 临战士气 / 断粮惩罚 / 地形据守四类表驱动修正。
 *
 * 口径：纯 JVM 穷举，无时钟无随机；既有伏击 ×2.0、高地 ×1.5、损耗率 0.4 不被新表覆盖。
 * 本环境禁本地编译，测试能否跑绿以 push 后云端 CI 为准。
 */
class CombatResolverMatrixTest {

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

    // ① 骑兵对民兵效率系数高于对精锐（M5 验收①）。
    @Test
    fun `矩阵-01 骑兵冲民兵系数高于冲精锐`() {
        assertTrue(
            CombatResolver.typeFactor(ArmyType.CAVALRY, ArmyType.MILITIA) >
                CombatResolver.typeFactor(ArmyType.CAVALRY, ArmyType.ELITE),
        )
    }

    // ② 士气 BROKEN 守方承受更大损耗（M5 验收②）。
    @Test
    fun `矩阵-02 BROKEN 守方损耗大于 STEADY 守方`() {
        val attacker = corps("a", ArmyType.REGULAR, strength = 10.0)
        val steady = corps("d", ArmyType.REGULAR, strength = 10.0, morale = Morale.STEADY)
        val broken = corps("d", ArmyType.REGULAR, strength = 10.0, morale = Morale.BROKEN)

        val outSteady = CombatResolver.resolve(attacker, steady, false, false)
        val outBroken = CombatResolver.resolve(attacker, broken, false, false)

        assertTrue("BROKEN 守方损耗应更大", outBroken.defenderLoss > outSteady.defenderLoss)
    }

    // ③ 断粮军队进攻折减（M5 验收③）。
    @Test
    fun `矩阵-03 断粮攻方效率折减`() {
        val fed = corps("a", supply = 5, supplyCutTurns = 0)
        val starved = corps("a", supply = 0, supplyCutTurns = MoraleSystem.SUPPLY_CUT_TURNS + 1)
        // 断粮未超阈不折减，口径与 MoraleSystem 疲劳加速阈值一致。
        val freshCut = corps("a", supply = 0, supplyCutTurns = MoraleSystem.SUPPLY_CUT_TURNS)

        assertTrue("断粮超阈攻方效率应折减", CombatResolver.supplyCutFactor(starved) < 1.0)
        assertEquals("补给充足不折减", 1.0, CombatResolver.supplyCutFactor(fed), 1e-9)
        assertEquals("断粮未超阈不折减", 1.0, CombatResolver.supplyCutFactor(freshCut), 1e-9)
    }

    // ④ 高地据守沿用既有 ×1.5，不被新表覆盖（M5 验收④）。
    @Test
    fun `矩阵-04 高地守方沿用 1·5 倍率`() {
        val attacker = corps("a", strength = 10.0)
        val defender = corps("d", strength = 10.0)

        val out = CombatResolver.resolve(attacker, defender, false, highGroundDef = true)

        // 手算：effA=10²=100，effD=10²×1.5=150，pool=(10+10)×0.5×0.4=4.0；
        // attackerLoss=4×150/250=2.4，defenderLoss=4×100/250=1.6（与基线 07 同口径）。
        assertEquals(4.0 * 150.0 / 250.0, out.attackerLoss, 1e-9)
        assertEquals(4.0 * 100.0 / 250.0, out.defenderLoss, 1e-9)
        assertTrue(out.highGroundDef)
    }

    // ⑤ 系数组合穷举：双方兵力 ≥0、损耗不超过当前兵力（M5 验收⑤，沿用 applyLoss 守恒口径）。
    @Test
    fun `矩阵-05 全组合损耗钳制不越界`() {
        ArmyType.entries.forEach { at ->
            ArmyType.entries.forEach { dt ->
                Morale.entries.forEach { am ->
                    Morale.entries.forEach { dm ->
                        val attacker = corps("a", at, 10.0, am, supply = 0, supplyCutTurns = 4)
                        val defender = corps("d", dt, 10.0, dm)
                        val out = CombatResolver.resolve(
                            attacker, defender, ambushed = true, highGroundDef = true,
                        )
                        assertTrue("攻方损耗越界 $at/$am", out.attackerLoss in 0.0..10.0)
                        assertTrue("守方损耗越界 $dt/$dm", out.defenderLoss in 0.0..10.0)
                    }
                }
            }
        }
    }

    // ⑥ 空 / 零兵力对局不除零（M5 验收⑥）。
    @Test
    fun `矩阵-06 零兵力对局不除零`() {
        val zeroA = corps("a", strength = 0.0)
        val zeroD = corps("d", strength = 0.0)
        val bothZero = CombatResolver.resolve(zeroA, zeroD, false, false)
        assertTrue("双方零兵力损耗应非负", bothZero.attackerLoss >= 0.0)
        assertTrue("双方零兵力损耗应非负", bothZero.defenderLoss >= 0.0)
        assertTrue("双方零兵力损耗钳到 0", bothZero.attackerLoss <= 0.0)
        assertTrue("双方零兵力损耗钳到 0", bothZero.defenderLoss <= 0.0)

        val oneZero = CombatResolver.resolve(zeroA, corps("d", strength = 8.0), false, false)
        assertTrue("单方零兵力损耗应非负", oneZero.attackerLoss >= 0.0)
        assertTrue("守方损耗不超过当前兵力", oneZero.defenderLoss in 0.0..8.0)
    }

    // ⑦ 山地据守：守方效率抬高，攻方承担更多损耗（地形表接入验证，M5 地形类别条）。
    @Test
    fun `矩阵-07 山地守方效率高于平地`() {
        val attacker = corps("a", strength = 10.0)
        val plain = corps("d", strength = 10.0)
        val mountain = corps("d", strength = 10.0)

        val plainOut = CombatResolver.resolve(attacker, plain, false, false, TerrainKind.PLAIN)
        val mtOut = CombatResolver.resolve(attacker, mountain, false, false, TerrainKind.MOUNTAIN)

        assertTrue("山地守方损耗应更小", mtOut.defenderLoss < plainOut.defenderLoss)
        assertTrue("山地攻方损耗应更大", mtOut.attackerLoss > plainOut.attackerLoss)
    }
}
