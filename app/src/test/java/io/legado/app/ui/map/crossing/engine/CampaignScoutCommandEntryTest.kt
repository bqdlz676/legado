package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P2-11 子单 C：侦察命令控制器入口单测（纯 JVM，不依赖 Android runtime）。
 *
 * 入口只做只读裁决：视野半径 / 代价 / 探测闸门全部委托 [ScoutIntel]，控制器不另造表；
 * 不推进回合、不改意图、不回写疲劳与暴露。验收锚点对照任务卡 11 子单 C 五条：
 * 1. 侦察意图视野外扩、非侦察回落基础半径；
 * 2. 强度越界钳 1..3；
 * 3. 结果疲劳钳到 FATIGUE_MAX；
 * 4. 探测半径内 Detected、半径外 NotDetected；
 * 5. 陈旧半径复用 fuzzyRadiusCells 口径。
 *
 * 纯函数层细粒度断言另见 [ScoutIntelTest]；本文件把守控制器入口的装配 / 查表 / 委托链路。
 */
class CampaignScoutCommandEntryTest {

    @Test
    fun `侦察意图视野外扩 非侦察回落基础半径`() {
        val controller = CampaignController.load(SCOUT_JSON, null)
        val scout = controller.corps.first { it.id == "a1" }

        // RAPID / FLANK 同为命令层映射落点：常规基础视野 4，×1.5 外扩为 6。
        scout.intent = Intent.RAPID
        assertEquals(6, requireNotNull(controller.scoutVisionRadiusCellsFor("a1")))
        scout.intent = Intent.FLANK
        assertEquals(6, requireNotNull(controller.scoutVisionRadiusCellsFor("a1")))

        // 非侦察意图回落兵种基础视野 4。
        scout.intent = Intent.HOLD
        assertEquals(4, requireNotNull(controller.scoutVisionRadiusCellsFor("a1")))
    }

    @Test
    fun `探测半径内 Detected 半径外 NotDetected 不带坐标`() {
        val controller = CampaignController.load(SCOUT_JSON, null)
        val scout = controller.corps.first { it.id == "a1" }
        val near = controller.corps.first { it.id == "b1" }
        val far = controller.corps.first { it.id == "b2" }
        scout.intent = Intent.RAPID
        scout.position = Cell(0, 0)
        near.position = Cell(3, 0)
        far.position = Cell(8, 0)

        val hit = controller.probeEnemy("a1", "b1")
        assertTrue("三格内应被探测", hit is ScoutIntel.ScoutContact.Detected)
        assertEquals(3.0, (hit as ScoutIntel.ScoutContact.Detected).distanceCells, 1e-9)

        val miss = controller.probeEnemy("a1", "b2")
        assertTrue("八格外超出侦察视野，不得透视", miss is ScoutIntel.ScoutContact.NotDetected)
        assertFalse("未探测不得带出敌军格位", miss is ScoutIntel.ScoutContact.Detected)
    }

    @Test
    fun `侦察强度越界钳 1 到 3 暴露标记恒真`() {
        val controller = CampaignController.load(SCOUT_JSON, null)

        val mild = requireNotNull(controller.scoutCostFor("a1", 0))
        assertEquals("非法强度 0 落最低档", 0.5, mild.fatigueAdded, 1e-9)
        val heavy = requireNotNull(controller.scoutCostFor("a1", 9))
        assertEquals("非法强度 9 落最高档", 1.5, heavy.fatigueAdded, 1e-9)
        assertTrue("主动侦察应暴露阵位", mild.exposed && heavy.exposed)
    }

    @Test
    fun `侦察结果疲劳钳到 FATIGUE_MAX 入口不回写状态`() {
        val controller = CampaignController.load(SCOUT_JSON, null)
        val scout = controller.corps.first { it.id == "a1" }
        scout.fatigue = 4.9
        val fatigueBefore = scout.fatigue
        val exposedBefore = scout.exposed

        val cost = requireNotNull(controller.scoutCostFor("a1", 3))
        assertEquals("高疲劳加高强度结果疲劳钳到上限", MoraleSystem.FATIGUE_MAX, cost.resultingFatigue, 1e-9)

        // 只读入口：疲劳与暴露姿态不得被回写，状态变更属后续接线单。
        assertEquals("疲劳不得被入口回写", fatigueBefore, scout.fatigue, 1e-9)
        assertEquals("暴露姿态不得被入口回写", exposedBefore, scout.exposed)
    }

    @Test
    fun `军册缺失入口返回 null 不抛`() {
        val controller = CampaignController.load(SCOUT_JSON, null)
        assertNull("缺失侦察军视野半径为 null", controller.scoutVisionRadiusCellsFor("ghost"))
        assertNull("缺失侦察军探测为 null", controller.probeEnemy("ghost", "b1"))
        assertNull("缺失侦察军代价为 null", controller.scoutCostFor("ghost", 2))
        assertNull("缺失敌军探测为 null", controller.probeEnemy("a1", "ghost"))
    }

    @Test
    fun `陈旧半径复用 fuzzyRadiusCells 口径`() {
        val type = ArmyType.REGULAR
        assertEquals(
            CampaignController.fuzzyRadiusCells(type, 1),
            ScoutIntel.staleReportRadiusCells(type, 1),
        )
        assertEquals(
            CampaignController.fuzzyRadiusCells(type, 100),
            ScoutIntel.staleReportRadiusCells(type, 100),
        )
    }

    private companion object {

        const val SCOUT_JSON: String = """
        {
          "id": "p2-11-scout",
          "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
          "duration": 10,
          "victory": { "type": "defend", "side": "a" },
          "armies": [
            { "id": "a1", "name": "侦察", "side": "a", "initialPos": [0.0, 0.0],
              "strength": 10, "type": "regular", "morale": "steady", "intent": "rapid" },
            { "id": "b1", "name": "近敌", "side": "b", "initialPos": [0.001, 0.001],
              "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" },
            { "id": "b2", "name": "远敌", "side": "b", "initialPos": [0.40, 0.40],
              "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" }
          ]
        }
        """
    }
}
