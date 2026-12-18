package io.legado.app.ui.map.crossing.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-32 接线单测：CampaignController 据点跟踪层接 [StrongholdBonus]。
 *
 * 把守口径（对应规格 M9 验收①–⑤在控制器侧的投影部分）：
 * 1. 未达阈值：首回合据守不触发增益，防御系数回落 1.0、疲劳缓解 0.0，据点两表不被改写；
 * 2. 达阈后：连续据守回合数进缓存，归属 / 计数与活表一致，重复投影结果确定不变；
 * 3. 关隘点位达阈取值口径：防御系数取既有高地倍率 [CombatResolver.HIGH_GROUND_MULTIPLIER]，
 *    疲劳缓解取既有断粮追加 [MoraleSystem.SUPPLY_CUT_FATIGUE_ADD]，不另立数值。
 *
 * 边界说明（部分接通，见交付报告缺口）：
 * - 基线 crossing 胜利点无关隘 / 要塞类型字段，控制器按地形关隘格 [TerrainMap.chokeCells]
 *   置位；本夹具为平地合成场，点位不落 choke 格，缓存按野地回落。关隘分类下的达阈裁决
 *   分支由 [StrongholdBonusTest] ① 把守；本类第 3 例固定关隘分类，只校验达阈后取值口径。
 * - 交战损耗仍走 CombatResolver 既有链路、疲劳推进仍走 MoraleSystem；本单未把系数 / 缓解量
 *   注入这两条入口（文件域不在本单），缓存仅落可用状态。
 */
class StrongholdWireTest {

    /** 据点用例：a1 驻胜利点驻守，b1 远在半径外；首回合即由 a 占据据点。 */
    private val fixtureJson: String = """
{
  "id": "goty32-hold",
  "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
  "duration": 10,
  "victory": { "type": "capture", "side": "a", "point": [0.01, 0.01], "holdTurns": 3 },
  "armies": [
    { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.01, 0.01],
      "strength": 8, "type": "regular", "morale": "steady", "intent": "hold" },
    { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.30, 0.30],
      "strength": 8, "type": "regular", "morale": "steady", "intent": "hold" }
  ]
}
"""

    @Test
    fun `首回合据守未达阈值：增益回落基线 不改据点表与兵力`() {
        val controller = CampaignController.load(fixtureJson, null)
        controller.step()
        val branch = controller.saveBranch()

        val bonus = controller.strongholdBonusFor("a")
        assertNotNull("据点应有占据方裁决条目", bonus)
        assertFalse("首回合未达据守阈值，增益不得生效", bonus.qualified)
        assertEquals("未达阈值防御系数回落 1.0", 1.0, bonus.defenseCoefficient, 1e-9)
        assertEquals("未达阈值疲劳缓解回落 0.0", 0.0, bonus.fatigueRelief, 1e-9)

        // 归属 / 计数与活表一致：投影不改写两张据点表。
        assertEquals(1, branch.captureHold.size)
        assertEquals(1, branch.captureHold.values.firstOrNull())
        assertEquals("a", branch.pointHolders.values.firstOrNull())
        // 兵力守恒：跟踪层不增减 strength，双方总兵力仍为初始 16。
        assertEquals(16.0, branch.corps.sumOf { it.strength }, 1e-9)
    }

    @Test
    fun `连续据守达阈：回合数进缓存 重复投影确定不变`() {
        val controller = CampaignController.load(fixtureJson, null)
        controller.step()
        controller.step()
        val branch = controller.saveBranch()

        val bonus = controller.strongholdBonusFor("a")
        assertNotNull("据点应有占据方裁决条目", bonus)
        assertEquals("连续据守两回合应进缓存", 2, bonus.holdRounds)
        assertEquals(2, branch.captureHold.values.firstOrNull())
        assertEquals("a", branch.pointHolders.values.firstOrNull())

        // 纯投影：再次存档复算，归属 / 计数与缓存裁决不随次序漂移。
        val again = controller.saveBranch()
        assertEquals(branch.captureHold, again.captureHold)
        assertEquals(branch.pointHolders, again.pointHolders)
        val replay = controller.strongholdBonusFor("a")
        assertEquals(bonus, replay)
    }

    @Test
    fun `关隘点位达阈：系数取高地口径 缓解取断粮口径`() {
        val controller = CampaignController.load(fixtureJson, null)
        controller.step()
        controller.step()
        val branch = controller.saveBranch()

        // 按控制器同口径从活表投影事实；固定关隘分类（isStronghold = true），
        // 校验达阈后取值与既有高地 / 断粮口径对齐，不另立倍率表。
        val facts = branch.pointHolders.map { (key, holder) ->
            StrongholdBonus.StrongholdFact(
                pointKey = key,
                holderSideId = holder,
                holdRounds = branch.captureHold[key] ?: 0,
                isStronghold = true,
            )
        }
        val bonus = StrongholdBonus.evaluate(facts, "a")

        assertTrue("关隘点位据守达阈应裁决合格", bonus.qualified)
        assertEquals("防御系数沿用高地倍率", CombatResolver.HIGH_GROUND_MULTIPLIER, bonus.defenseCoefficient, 1e-9)
        assertEquals("疲劳缓解取断粮追加口径", MoraleSystem.SUPPLY_CUT_FATIGUE_ADD, bonus.fatigueRelief, 1e-9)
        assertEquals(2, bonus.holdRounds)
    }
}
