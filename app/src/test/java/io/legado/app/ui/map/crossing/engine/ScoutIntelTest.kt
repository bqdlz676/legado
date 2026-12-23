package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M10 侦察指令与情报时效纯函数单测（纯 JVM，不依赖 Android runtime）。
 *
 * 锁定验收条文前四条纯函数部分：
 * - 侦察当回合可报告视野内敌军，未进入视野仍不透视；
 * - 陈旧报告模糊半径随龄期增大且封顶；
 * - 侦察军付出疲劳 / 暴露代价，非零且强度越界钳制；
 * - 侦察不改变兵力与据点归属（纯函数不改输入）；
 * - 同输入复算确定相等。
 *
 * 距离口径全部走顶层单源 octile：横纵一步 1.0，对角一步根号二约 1.4142。
 */
class ScoutIntelTest {

    private fun corps(
        id: String,
        position: Cell,
        type: ArmyType = ArmyType.REGULAR,
        strength: Double = 8.0,
        fatigue: Double = 0.0,
        intent: Intent = Intent.HOLD,
        exposed: Boolean = false,
    ) = Corps(
        id = id,
        name = id,
        sideId = "own",
        role = FactionRole.OWN,
        type = type,
        strength = strength,
        fatigue = fatigue,
        morale = Morale.STEADY,
        intent = intent,
        position = position,
        latLng = Geo(0.0, 0.0),
        target = null,
        supply = 5,
        supplyCutTurns = 0,
        alive = true,
        surrendered = false,
        exposed = exposed,
        highGround = false,
        route = emptyList(),
        lastKnown = emptyMap(),
        visionRadiusCells = 4,
    )

    @Test
    fun `视野内敌军可报 视野外不透视`() {
        val scout = corps("scout", Cell(0, 0), intent = Intent.RAPID)
        val radius = ScoutIntel.scoutVisionRadiusCells(scout.type, scout.intent)
        // 常规兵种基础视野 4，侦察意图 ×1.5 外扩为 6。
        assertEquals(6, radius)

        val near = ScoutIntel.probeEnemy(scout.position, Cell(3, 0), radius)
        assertTrue("三格内敌军应被探测", near is ScoutIntel.ScoutContact.Detected)
        assertEquals(3.0, (near as ScoutIntel.ScoutContact.Detected).distanceCells, 1e-9)

        val far = ScoutIntel.probeEnemy(scout.position, Cell(8, 0), radius)
        assertTrue("八格外敌军不在视野内，不得透视", far is ScoutIntel.ScoutContact.NotDetected)
        assertFalse("未探测不得带出敌军格位", far is ScoutIntel.ScoutContact.Detected)

        // 非侦察意图回落基础视野：常规 4 格，五格外即不可见。
        val holdScout = corps("hold", Cell(0, 0), intent = Intent.HOLD)
        assertEquals(4, ScoutIntel.scoutVisionRadiusCells(holdScout.type, holdScout.intent))
        val outside = ScoutIntel.probeEnemy(holdScout.position, Cell(5, 0), 4)
        assertTrue("非侦察意图五格外不可见", outside is ScoutIntel.ScoutContact.NotDetected)

        // FLANK 同为命令层映射落点，享受侦察视野放大。
        assertEquals(6, ScoutIntel.scoutVisionRadiusCells(ArmyType.REGULAR, Intent.FLANK))
    }

    @Test
    fun `陈旧报告模糊半径随龄期增大且封顶`() {
        val type = ArmyType.REGULAR
        val fresh = ScoutIntel.staleReportRadiusCells(type, 0)
        val oneTurn = ScoutIntel.staleReportRadiusCells(type, 1)
        val twoTurn = ScoutIntel.staleReportRadiusCells(type, 2)
        val stale = ScoutIntel.staleReportRadiusCells(type, 100)

        assertEquals(0, fresh)
        assertTrue("龄期 1 半径应大于刚目睹", oneTurn > fresh)
        assertTrue("龄期 2 半径应大于龄期 1", twoTurn > oneTurn)
        // 口径：基础视野 4 + 龄期 × 1 格，封顶 MAX_STALE_RADIUS_CELLS。
        assertEquals(5, oneTurn)
        assertEquals(6, twoTurn)
        assertEquals(CampaignController.MAX_STALE_RADIUS_CELLS, stale)
        assertTrue("超长龄期半径不得突破封顶", stale <= CampaignController.MAX_STALE_RADIUS_CELLS)
    }

    @Test
    fun `侦察代价非零且随强度钳制不越界`() {
        val mild = ScoutIntel.scoutCost(fatigueBefore = 0.0, intensity = 1)
        assertTrue("疲劳增量应为正", mild.fatigueAdded > 0.0)
        assertEquals(0.5, mild.fatigueAdded, 1e-9)
        assertTrue("主动侦察应暴露阵位", mild.exposed)

        val heavy = ScoutIntel.scoutCost(fatigueBefore = 0.0, intensity = 3)
        assertEquals(1.5, heavy.fatigueAdded, 1e-9)
        assertTrue("强度越高疲劳代价越大", heavy.fatigueAdded > mild.fatigueAdded)

        // 高疲劳 + 高强度：结果疲劳钳到 FATIGUE_MAX，不越界。
        val capped = ScoutIntel.scoutCost(fatigueBefore = 4.9, intensity = 3)
        assertEquals(MoraleSystem.FATIGUE_MAX, capped.resultingFatigue, 1e-9)
        assertTrue("疲劳不得为负", capped.resultingFatigue >= 0.0)

        // 非法强度钳制：0 落最低档、9 落最高档。
        assertEquals(0.5, ScoutIntel.scoutCost(0.0, 0).fatigueAdded, 1e-9)
        assertEquals(1.5, ScoutIntel.scoutCost(0.0, 9).fatigueAdded, 1e-9)
    }

    @Test
    fun `侦察不改兵力与据点归属 纯函数`() {
        val scout = corps("scout", Cell(0, 0), strength = 8.0, fatigue = 1.0, intent = Intent.RAPID)
        val strengthBefore = scout.strength
        val lossesBefore = scout.losses
        val fatigueBefore = scout.fatigue
        val exposedBefore = scout.exposed
        val aliveBefore = scout.alive

        // 纯函数路径：视野半径、龄期半径、探测闸门、代价输出均只读入参。
        ScoutIntel.scoutVisionRadiusCells(scout.type, scout.intent)
        ScoutIntel.staleReportRadiusCells(scout.type, 2)
        ScoutIntel.probeEnemy(scout.position, Cell(5, 0), 6)
        ScoutIntel.scoutCost(scout.fatigue, 2)

        assertEquals("兵力不得被侦察改动", strengthBefore, scout.strength, 1e-9)
        assertEquals("累计损失不得被侦察改动", lossesBefore, scout.losses, 1e-9)
        assertEquals("当前疲劳不得被侦察回写", fatigueBefore, scout.fatigue, 1e-9)
        assertEquals("暴露姿态不得被侦察回写", exposedBefore, scout.exposed)
        assertEquals("存亡状态不得被侦察改动", aliveBefore, scout.alive)
        // 据点归属表由控制器持有；本层不接收、不回写任何归属表，侦察路径不产生易主。
    }

    @Test
    fun `同输入复算确定相等`() {
        val first = ScoutIntel.probeEnemy(Cell(0, 0), Cell(3, 2), 6)
        val second = ScoutIntel.probeEnemy(Cell(0, 0), Cell(3, 2), 6)
        assertEquals(first, second)

        val costFirst = ScoutIntel.scoutCost(1.0, 2)
        val costSecond = ScoutIntel.scoutCost(1.0, 2)
        assertEquals(costFirst, costSecond)

        assertEquals(
            ScoutIntel.staleReportRadiusCells(ArmyType.ELITE, 4),
            ScoutIntel.staleReportRadiusCells(ArmyType.ELITE, 4),
        )
    }
}
