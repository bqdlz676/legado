package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.terrain.HeightRaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY 单 7：CorpsView 详情投影补全（纯 JVM）。
 * 把守：快照详情卡所需字段（补给 / 断粮回合数 / 高地 / 暴露 / 路线降级）如实透出；
 * 未观测敌军的后勤信息与位置派生地形姿态随情报雾一并掩码，不下发缺省值冒充情报。
 */
class CampaignCorpsViewDetailTest {

    @Test
    fun `详情投影 本方快照带补给且等级钳制在 0..5`() {
        val controller = CampaignController.load(DETAIL_JSON, flatPlainRaster())
        controller.step()
        val own = controller.corps.first { it.id == "a1" }
        val view = controller.snapshot().corps.first { it.id == "a1" }

        assertNotNull("本方快照必须下发补给等级", view.supply)
        val supply = view.supply
        assertTrue("补给等级落在 0..5：$supply", supply != null && supply in 0..5)
        assertEquals("投影如实取内部补给", own.supply, supply)

        // 越界内部态兜底钳制：投影层不允许把 0..5 之外的等级带给壳层详情卡。
        own.supply = 9
        val clamped = controller.snapshot().corps.first { it.id == "a1" }
        assertEquals("超上限钳到 5", 5, clamped.supply ?: -1)

        own.supply = 0
        val empty = controller.snapshot().corps.first { it.id == "a1" }
        assertEquals("断粮补给等级为 0", 0, empty.supply ?: -1)
    }

    @Test
    fun `断粮回合数随回合推进增长 快照如实透出`() {
        val controller = CampaignController.load(DETAIL_JSON, flatPlainRaster())
        val own = controller.corps.first { it.id == "a1" }
        own.supply = 0
        own.supplyCutTurns = 0

        controller.step()
        assertEquals("断粮一回合后计数为 1", 1, own.supplyCutTurns)
        val first = controller.snapshot().corps.first { it.id == "a1" }
        assertEquals("快照透出断粮回合数 1", 1, first.supplyCutTurns)

        controller.step()
        assertEquals("断粮两回合后计数为 2", 2, own.supplyCutTurns)
        val second = controller.snapshot().corps.first { it.id == "a1" }
        assertEquals("快照透出断粮回合数 2", 2, second.supplyCutTurns)
    }

    @Test
    fun `已观测本方 高地 暴露 路线降级姿态如实透出`() {
        val controller = CampaignController.load(DETAIL_JSON, flatPlainRaster())
        val own = controller.corps.first { it.id == "a1" }
        own.highGround = true
        own.exposed = true
        own.routeDegraded = true

        val view = controller.snapshot().corps.first { it.id == "a1" }
        assertTrue("本方高地标志透出", view.highGround)
        assertTrue("本方暴露姿态透出", view.exposed)
        assertTrue("本方路线降级标志透出", view.routeDegraded)
    }

    @Test
    fun `未观测敌军 补给 断粮 高地 暴露 降级 一律掩码不泄露`() {
        val controller = CampaignController.load(DETAIL_JSON, flatPlainRaster())
        controller.step()
        val enemy = controller.corps.first { it.id == "b1" }
        // 内部态置成敏感真值：投影若误发，下方掩码断言即可识破。
        enemy.supply = 3
        enemy.supplyCutTurns = 2
        enemy.highGround = true
        enemy.exposed = true
        enemy.routeDegraded = true

        val view = controller.snapshot().corps.first { it.id == "b1" }
        assertFalse("视野外敌军不标记观测", view.observed)
        assertNull("未观测敌军补给等级不得下发", view.supply)
        assertNull("未观测敌军断粮回合数不得下发", view.supplyCutTurns)
        assertFalse("未观测敌军高地标志掩码", view.highGround)
        assertFalse("未观测敌军暴露姿态掩码", view.exposed)
        assertFalse("未观测敌军路线降级标志掩码", view.routeDegraded)
        // 既有情报口径回归：意图 / 路线同样不得泄露。
        assertNull("未观测敌军意图掩码", view.intent)
        assertTrue("未观测敌军规划路线清空", view.route.isEmpty())

        // 内部真值仍只留在运行态，投影只读不改。
        assertEquals(3, enemy.supply)
        assertEquals(2, enemy.supplyCutTurns)
        assertTrue(enemy.highGround)
        assertTrue(enemy.exposed)
        assertTrue(enemy.routeDegraded)
    }

    /** 平场栅格：高程常量值，保证通视恒真，布位距离即真实视野距离。 */
    private fun flatPlainRaster(): HeightRaster =
        HeightRaster.create(
            CampaignController.GRID_N,
            CampaignController.GRID_N,
            IntArray(CampaignController.GRID_N * CampaignController.GRID_N) { 16 },
            degradedHint = false,
        )

    private companion object {
        const val DETAIL_JSON: String = """
{
  "id": "goty03-detail",
  "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
  "duration": 10,
  "victory": { "type": "defend", "side": "a" },
  "armies": [
    { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.0, 0.0],
      "strength": 8, "type": "regular", "morale": "steady", "intent": "hold" },
    { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.40, 0.40],
      "strength": 8, "type": "regular", "morale": "steady", "intent": "hold" }
  ]
}
"""
    }
}
