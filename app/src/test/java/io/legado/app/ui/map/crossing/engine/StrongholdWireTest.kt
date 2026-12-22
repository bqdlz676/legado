package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.terrain.HeightRaster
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
 *   置位；用例 1 走合成兜底野地（点位不落 choke 格，缓存按野地回落）；用例 2 走专用关隘
 *   栅格（[chokeRaster]，落点格是按 [TerrainMap.detectChokes] 口径构造的真实关隘格，
 *   分类闸门由控制器自身判定，测试侧不强制 isStronghold）；用例 3 在控制器外固定关隘分类，
 *   只校验达阈后取值口径。
 * - 交战损耗仍走 CombatResolver 既有链路、疲劳推进仍走 MoraleSystem；本单未把系数 / 缓解量
 *   注入这两条入口（文件域不在本单），缓存仅落可用状态。
 *
 * 断言合计 19 条：用例 1 八条、用例 2 七条、用例 3 四条。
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
        val b = checkNotNull(bonus)
        assertFalse("首回合未达据守阈值，增益不得生效", b.qualified)
        assertEquals("未达阈值防御系数回落 1.0", 1.0, b.defenseCoefficient, 1e-9)
        assertEquals("未达阈值疲劳缓解回落 0.0", 0.0, b.fatigueRelief, 1e-9)

        // 归属 / 计数与活表一致：投影不改写两张据点表。
        assertEquals(1, branch.captureHold.size)
        assertEquals(1, branch.captureHold.values.firstOrNull())
        assertEquals("a", branch.pointHolders.values.firstOrNull())
        // 兵力守恒：跟踪层不增减 strength，双方总兵力仍为初始 16。
        assertEquals(16.0, branch.corps.sumOf { it.strength }, 1e-9)
    }

    @Test
    fun `连续据守达阈：回合数进缓存 重复投影确定不变`() {
        // 专用关隘栅格：胜利点落点格 (16,15) 是真实 chokeCells 成员，控制器按地形分类置关隘，
        // 不走测试侧强制 isStronghold；达阈后缓存回带据守回合数。
        val controller = CampaignController.load(fixtureJson, chokeRaster())
        controller.step()
        controller.step()
        val branch = controller.saveBranch()

        val bonus = controller.strongholdBonusFor("a")
        assertNotNull("据点应有占据方裁决条目", bonus)
        assertEquals("连续据守两回合应进缓存", 2, bonus!!.holdRounds)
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

    /**
     * 关隘地形栅格：胜利点 [0.01, 0.01] 投影到格 (col=16, row=15)（投影口径见
     * [GeoProjection.toCell]，focus 中心 [0,0]、半径 50km、网格 32×32）。
     *
     * 按 [TerrainMap.detectChokes] 口径把该格构造为真实关隘：
     * - 本格像素 90（≈2471m，MOUNTAIN，落在 1500–3500m 山地带，非积雪）；
     * - 北、东两邻像素 120（≈3294m，高于本格），构成「两侧高坡」（high ≥ 2）；
     * - 其余六邻置零高程水面，夹出可通行邻格 ≤ 3 的狭窄通道（dry ≤ CHOKE_MAX_PASSABLE）；
     * - 西南水格外侧补一高坡格 (15,17) 抬高该水格坡度，使其不被判为渡口（渡口坡度
     *   ≤12°），该格不在本格八邻域内，不参与关隘计数。
     *
     * 为什么手算高程而非走合成场：合成兜底场该格复算为积雪野地，不在 chokeCells 内；
     * 本栅格只服务用例 2 的「关隘达阈」路径，地形数值与关隘判定一一对应，不依赖随机 /
     * 正弦场的未确认落格。除关隘环带与渡口消歧格外全域取低丘像素 16（≈439m），保证其余军位可通行。
     */
    private fun chokeRaster(): HeightRaster {
        val n = CampaignController.GRID_N
        val data = IntArray(n * n) { 16 }
        fun set(col: Int, row: Int, value: Int) { data[row * n + col] = value }

        val centerCol = 16
        val centerRow = 15
        set(centerCol, centerRow, 90)
        // 两侧高坡：相邻高程高于本格，满足「两侧有高坡」计数。
        set(centerCol, centerRow - 1, 120)
        set(centerCol + 1, centerRow, 120)
        // 六邻零高程水面：夹出狭窄通道。
        listOf(
            centerCol - 1 to centerRow - 1,
            centerCol + 1 to centerRow - 1,
            centerCol - 1 to centerRow,
            centerCol - 1 to centerRow + 1,
            centerCol to centerRow + 1,
            centerCol + 1 to centerRow + 1,
        ).forEach { (col, row) -> set(col, row, 0) }
        // 渡口消歧：抬高西南水格 (15,16) 的外侧邻格 (15,17)，使该水格坡度 > 12°、不被
        // 判为渡口；该格不在关隘格八邻域，不影响 dry / high 计数。
        set(centerCol - 1, centerRow + 2, 120)

        return HeightRaster.create(n, n, data, degradedHint = false)
    }
}
