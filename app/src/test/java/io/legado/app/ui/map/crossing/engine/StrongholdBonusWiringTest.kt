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
 * P3-17 据点增益链路接线验收：守方据点防御系数叠入 [CombatResolver] 遭遇战损耗链，
 * 据点疲劳缓解量并入 [MoraleSystem] 疲劳推进。纯 JVM 穷举，无时钟无随机。
 *
 * 口径对齐：
 * - 防御系数 / 缓解量由 [StrongholdBonus.evaluate] 裁决（32 已落地，本单只消费）；
 * - 既有倍率伏击 ×2.0、高地 ×1.5、地形据守表不被覆盖、不被削弱，据点系数只在其上叠乘；
 * - 兵力守恒：系数只改效率占比，损耗仍由 resolver 钳在 0..当前兵力，不直接改 strength。
 *
 * 手算基线（双方常规 / 稳态 / 补给足 / 平地 / 兵力 10）：
 * effA=10²=100，effD=10²=100，pool=(10+10)×0.5×0.4=4.0，各损 2.0。
 * 本环境禁本地编译，测试能否跑绿以 push 后云端 CI 为准。
 */
class StrongholdBonusWiringTest {

    private fun corps(
        id: String,
        sideId: String = "a",
        strength: Double = 10.0,
        morale: Morale = Morale.STEADY,
        supply: Int = 5,
        supplyCutTurns: Int = 0,
        fatigue: Double = 0.0,
    ) = Corps(
        id = id,
        name = id,
        sideId = sideId,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = fatigue,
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

    // ① 合格据守守方防御系数叠入 effD：守方损耗变小、攻方损耗变大，手算复算叠乘结果。
    @Test
    fun `据点-01 合格据守系数叠入守方效率链`() {
        val attacker = corps("a")
        val defender = corps("d", sideId = "b")

        val plain = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.PLAIN)
        val held = CombatResolver.resolve(
            attacker, defender, false, false, TerrainKind.PLAIN,
            CombatResolver.HIGH_GROUND_MULTIPLIER,
        )

        // 手算：据点 ×1.5 → effD=150，effSum=250；attackerLoss=4×150/250=2.4，defenderLoss=4×100/250=1.6。
        assertEquals(4.0 * 150.0 / 250.0, held.attackerLoss, 1e-9)
        assertEquals(4.0 * 100.0 / 250.0, held.defenderLoss, 1e-9)
        assertTrue("据点据守守方损耗应更小", held.defenderLoss < plain.defenderLoss)
        assertTrue("据点据守攻方损耗应更大", held.attackerLoss > plain.attackerLoss)
    }

    // ② 未达阈值：裁决回落系数 1.0，resolver 数值与无据点基线逐值一致。
    @Test
    fun `据点-02 未达阈值回落一不叠层`() {
        val facts = listOf(
            StrongholdBonus.StrongholdFact("p1", "b", holdRounds = 1, isStronghold = true),
        )
        val bonus = StrongholdBonus.evaluate(facts, "b")
        assertEquals(1.0, bonus.defenseCoefficient, 1e-9)
        assertEquals(0.0, bonus.fatigueRelief, 1e-9)

        val attacker = corps("a")
        val defender = corps("d", sideId = "b")
        val out = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.PLAIN, bonus.defenseCoefficient)
        assertEquals(2.0, out.attackerLoss, 1e-9)
        assertEquals(2.0, out.defenderLoss, 1e-9)
    }

    // ③ 野地 / 非关隘：裁决回落 1.0 / 0.0，分类闸门在事实层收口。
    @Test
    fun `据点-03 野地非关隘回落基线`() {
        val facts = listOf(
            StrongholdBonus.StrongholdFact("p1", "b", holdRounds = 5, isStronghold = false),
        )
        val bonus = StrongholdBonus.evaluate(facts, "b")
        assertEquals("野地系数回落 1.0", 1.0, bonus.defenseCoefficient, 1e-9)
        assertEquals("野地缓解回落 0.0", 0.0, bonus.fatigueRelief, 1e-9)
    }

    // ④ 叠乘后损耗钳制不超当前兵力、不出负损耗：弱兵 × 满系数穷举。
    @Test
    fun `据点-04 损耗钳制不越兵力不为负`() {
        listOf(1.0, 3.0, 6.0, 10.0).forEach { hp ->
            listOf(1.0, CombatResolver.HIGH_GROUND_MULTIPLIER).forEach { coeff ->
                val attacker = corps("a", strength = hp)
                val defender = corps("d", sideId = "b", strength = hp)
                val out = CombatResolver.resolve(attacker, defender, false, false, TerrainKind.PLAIN, coeff)
                assertTrue("攻方损耗越界 $hp/$coeff", out.attackerLoss in 0.0..hp)
                assertTrue("守方损耗越界 $hp/$coeff", out.defenderLoss in 0.0..hp)
            }
        }
    }

    // ⑤ 攻方效率链不被守方据点系数串档：伏击 ×2.0 仍独立叠在攻方，手算复算双方占比。
    @Test
    fun `据点-05 攻方伏击倍率不受守方系数串档`() {
        val attacker = corps("a")
        val defender = corps("d", sideId = "b")

        // 伏击 ×2.0 + 据点 ×1.5：effA=100×2=200，effD=100×1.5=150，effSum=350。
        val out = CombatResolver.resolve(
            attacker, defender, ambushed = true, highGroundDef = false,
            TerrainKind.PLAIN, CombatResolver.HIGH_GROUND_MULTIPLIER,
        )
        assertEquals(4.0 * 150.0 / 350.0, out.attackerLoss, 1e-9)
        assertEquals(4.0 * 200.0 / 350.0, out.defenderLoss, 1e-9)
        assertTrue(out.ambushed)
    }

    // ⑥ 高地与据点同时成立：叠乘而非互斥，effD=100×1.5×1.5=225，守方损耗再降。
    @Test
    fun `据点-06 高地与据点叠乘不互斥`() {
        val attacker = corps("a")
        val defender = corps("d", sideId = "b")

        val highOnly = CombatResolver.resolve(attacker, defender, false, highGroundDef = true, TerrainKind.PLAIN)
        val stacked = CombatResolver.resolve(
            attacker, defender, false, highGroundDef = true, TerrainKind.PLAIN,
            CombatResolver.HIGH_GROUND_MULTIPLIER,
        )

        // 手算：叠乘 effD=225，effSum=325；attackerLoss=4×225/325，defenderLoss=4×100/325。
        assertEquals(4.0 * 225.0 / 325.0, stacked.attackerLoss, 1e-9)
        assertEquals(4.0 * 100.0 / 325.0, stacked.defenderLoss, 1e-9)
        assertTrue("高地据点叠乘守方损耗应小于单高地", stacked.defenderLoss < highOnly.defenderLoss)
    }

    // ⑦ 多据点据守取回合最长者：同方两处据点，裁决取 holdRounds 最大的一处。
    @Test
    fun `据点-07 多据点取据守回合最长者`() {
        val facts = listOf(
            StrongholdBonus.StrongholdFact("p1", "b", holdRounds = 1, isStronghold = true),
            StrongholdBonus.StrongholdFact("p2", "b", holdRounds = 3, isStronghold = true),
        )
        val bonus = StrongholdBonus.evaluate(facts, "b")
        assertEquals(3, bonus.holdRounds)
        assertTrue(bonus.qualified)
        assertEquals(CombatResolver.HIGH_GROUND_MULTIPLIER, bonus.defenseCoefficient, 1e-9)
    }

    // ⑧ 合格缓解量取断粮追加档位；缓解钳在 0.0..FATIGUE_MAX，不出负疲劳。
    @Test
    fun `据点-08 缓解量取断粮档位并钳上限`() {
        val held = corps("d", sideId = "b", fatigue = 1.0)
        val relief = MoraleSystem.SUPPLY_CUT_FATIGUE_ADD
        MoraleSystem.advance(held, marchCells = 0, dailyMaxCells = 4, fatigueRelief = relief)
        assertEquals("缓解 0.5 从存量疲劳扣减", 0.5, held.fatigue, 1e-9)

        // 越界缓解入参：钳到 FATIGUE_MAX 再扣，疲劳不得压成负值。
        val oversized = 999.0
        val strained = corps("d", sideId = "b", fatigue = 4.0)
        MoraleSystem.advance(strained, marchCells = 0, dailyMaxCells = 4, fatigueRelief = oversized)
        assertTrue("缓解后疲劳不得为负", strained.fatigue >= 0.0)
        assertTrue("疲劳上限仍锁 FATIGUE_MAX", strained.fatigue <= MoraleSystem.FATIGUE_MAX)
    }

    // ⑨ 无据守缓解 0.0：疲劳推进与既有基线公式逐值一致。
    @Test
    fun `据点-09 无据守缓解为零基线不变`() {
        val marched = corps("d", sideId = "b")
        MoraleSystem.advance(marched, marchCells = 2, dailyMaxCells = 4, fatigueRelief = 0.0)
        assertEquals("行军半程疲劳加 0.5", 0.5, marched.fatigue, 1e-9)
    }

    // ⑩ 断粮加速与据点缓解同通道合并：等额 0.5 档位互相抵消（经验档位，重标定与测试同改）。
    @Test
    fun `据点-10 断粮惩罚与缓解同通道抵消`() {
        val starved = corps("d", sideId = "b", supply = 0, supplyCutTurns = 4, fatigue = 1.0)
        MoraleSystem.advance(
            starved, marchCells = 0, dailyMaxCells = 4,
            fatigueRelief = MoraleSystem.SUPPLY_CUT_FATIGUE_ADD,
        )
        // gross=断粮追加 0.5，缓解 0.5，净增 0.0；存量疲劳 1.0 不变。
        assertEquals(1.0, starved.fatigue, 1e-9)
    }

    // ⑪ 守方未知 / 无事实：裁决回落无增益，系数 1.0、缓解 0.0。
    @Test
    fun `据点-11 守方未知与空表回落无增益`() {
        val unknown = StrongholdBonus.evaluate(emptyList(), null)
        assertEquals(1.0, unknown.defenseCoefficient, 1e-9)
        assertEquals(0.0, unknown.fatigueRelief, 1e-9)

        val empty = StrongholdBonus.evaluate(emptyList(), "b")
        assertEquals(1.0, empty.defenseCoefficient, 1e-9)
        assertEquals(0.0, empty.fatigueRelief, 1e-9)
    }
}
