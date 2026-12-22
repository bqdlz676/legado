package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.EventAction
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.model.visionRadiusCells
import io.legado.app.ui.map.crossing.terrain.GeoProjection
import io.legado.app.ui.map.crossing.terrain.HeightRaster
import io.legado.app.ui.map.crossing.terrain.TerrainMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 战役场景可执行断言（纯 JVM，不依赖 Android / Robolectric / 网络 / Room）。
 *
 * 数据锚点（基线提交 `0738f89fffd913142092c9d23783f05733b91aef`）：
 * - 垓下：`app/src/main/assets/map/campaigns/gaixia.json`
 *   胜利条件 ANNIHILATE `xiangyu` / 胜方 `han` / 回合上限 30；
 *   事件 1 第 8 回合 `moraleChange` → `wavering`，文案「四面楚歌」；
 *   事件 2 第 9 回合起 `strengthBelow < 4` → `surrender`，文案「楚军溃散，项羽自刎乌江」。
 * - 三家分晋：`app/src/main/assets/map/campaigns/sanjia.json`
 *   胜利条件 ANNIHILATE `zhibo` / 胜方 `zhao` / 回合上限 40。
 *
 * 期望口径全部取自真实实现输出，不在用例里写死想象的回合数 / 兵力：
 * - 胜方、目标军、回合上限读 `definition.victory` / `definition.duration`；
 * - 终局状态 / 胜方读 `controller.status` / `controller.winnerSide`；
 * - 事件命中读 [TriggerEngine.evaluate] 真实求值，日志条目读 `saveBranch().eventLog` 全表；
 * - 被围 / 退路格判据读 [IntentResolver] 真实常量与裁决输出。
 *
 * 本类只新增测试，不改生产逻辑；既有 bench 预算 `STEP_BUDGET_MS` 未动；无 `@Ignore`。
 */
class CampaignScenarioTest {

    private val focus = TerrainFocus(Geo(0.0, 0.0), 50.0)
    private val projection = GeoProjection(focus, CampaignController.GRID_N)

    // ── 资产读取（纯 JVM 文件通路；与既有 config 包根目录回退先例同一口径）──────────────

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private fun campaignAsset(id: String): String {
        val file = File(repositoryRoot(), "app/src/main/assets/map/campaigns/$id.json")
        assertTrue("战役资产缺失：${file.path}", file.isFile)
        return file.readText()
    }

    private fun plainMap(): TerrainMap {
        val data = IntArray(CampaignController.GRID_N * CampaignController.GRID_N) { 128 }
        val raster = HeightRaster.create(CampaignController.GRID_N, CampaignController.GRID_N, data, degradedHint = false)
        return TerrainMap(raster, projection, emptyList())
    }

    private fun corps(
        id: String,
        position: Cell,
        sideId: String,
        strength: Double = 8.0,
        morale: Morale = Morale.STEADY,
        intent: Intent = Intent.HOLD,
        type: ArmyType = ArmyType.REGULAR,
    ) = Corps(
        id = id,
        name = id,
        sideId = sideId,
        role = FactionRole.OWN,
        type = type,
        strength = strength,
        fatigue = 0.0,
        morale = morale,
        intent = intent,
        position = position,
        latLng = Geo(0.0, 0.0),
        target = null,
        supply = 5,
        supplyCutTurns = 0,
        alive = true,
        surrendered = false,
        exposed = false,
        highGround = false,
        route = emptyList(),
        lastKnown = emptyMap(),
        visionRadiusCells = type.visionRadiusCells,
    )

    // ── 用例 1：垓下 · 汉军在回合上限内歼灭项羽取胜 ────────────────────────────────

    @Test
    fun `垓下 汉军在三十回合上限内歼灭项羽取胜`() {
        val controller = CampaignController.load(campaignAsset("gaixia"), null)
        val def = controller.definition

        // 源数据口径：胜方 han、目标 xiangyu、上限 30 回合（取自 JSON 胜利条件，不臆造）。
        assertEquals("han", def.victory.side)
        assertEquals("xiangyu", def.victory.target)
        assertEquals(30, def.duration)

        val snapshots = controller.runToEnd()
        assertTrue("推演应产出回合快照：${snapshots.size}", snapshots.isNotEmpty())

        assertEquals(BattleStatus.VICTORY, controller.status)
        assertEquals("han", controller.winnerSide)
        assertTrue("取胜回合应落在上限内：turn=${controller.turn} duration=${def.duration}",
            controller.turn in 1..def.duration)

        // ANNIHILATE 判定口径（VictoryChecker.kt）：目标军阵亡或投降即判胜。
        val xiangyu = controller.corps.firstOrNull { it.id == "xiangyu" }
        assertNotNull("目标军 xiangyu 应在棋盘名册内", xiangyu)
        assertFalse("歼灭口径：项羽部已失去作战能力", xiangyu!!.combatReady())

        // 终局理由经事件日志通道投影进末份快照 events（控制器不再另存理由副本）；
        // 断言末份快照事件含目标军 id，覆盖终局 reason 不回归。
        val terminalEvents = snapshots.last().events.map { it.text }
        assertTrue("终局理由应随事件日志回带目标军 id：$terminalEvents",
            terminalEvents.any { it.contains("xiangyu") })
    }

    // ── 用例 2：四面楚歌 · 第 8 回合触发器命中并写入事件日志 ──────────────────────────

    @Test
    fun `四面楚歌 第八回合触发器命中且日志落对应条目`() {
        val controller = CampaignController.load(campaignAsset("gaixia"), null)
        val siege = controller.definition.events.firstOrNull { it.reason == "四面楚歌" }
        assertNotNull("事件「四面楚歌」应在垓下事件表内", siege)

        // 真实事件字段：动作 moraleChange、目标 xiangyu、取值 wavering、声明回合 8。
        assertEquals(EventAction.MORALE_CHANGE, siege!!.action)
        assertEquals("xiangyu", siege.target)
        assertEquals("wavering", siege.value)
        assertNotNull(siege.trigger.turn)
        assertEquals(8, siege.trigger.turn!!)

        // 触发器层真实求值：第 7 回合未命中，第 8 回合命中（一次性语义另由 TriggerEngineTest 把守）。
        val miss = TriggerEngine.evaluate(
            events = controller.definition.events,
            corps = controller.corps,
            turn = 7,
            fired = emptySet(),
            focus = controller.definition.focus,
            gridN = CampaignController.GRID_N,
        )
        assertFalse("第 7 回合不应点燃「四面楚歌」", miss.any { it.event.reason == siege.reason })

        val hit = TriggerEngine.evaluate(
            events = controller.definition.events,
            corps = controller.corps,
            turn = 8,
            fired = emptySet(),
            focus = controller.definition.focus,
            gridN = CampaignController.GRID_N,
        )
        assertTrue("第 8 回合应命中「四面楚歌」", hit.any { it.event.reason == siege.reason })

        // 日志层：主战役可能提前终局，终局后 step 早退、不再重放触发器；故用同一条真实事件
        // 定义（动作 / 目标 / 取值 / 回合 / 文案均取自上表）装配一支兜底控制器推进到第 8 回合，
        // 核对全量事件日志里落有对应条目。
        val harnessJson = """
{
  "id": "gaixia-siege-harness",
  "terrainFocus": { "center": [117.2, 33.5], "radius": 80 },
  "duration": 10,
  "victory": { "type": "defend", "side": "chu" },
  "armies": [
    { "id": "xiangyu", "name": "项羽", "side": "chu", "initialPos": [117.19, 33.52],
      "strength": 10, "type": "elite", "morale": "wavering", "intent": "hold" }
  ],
  "events": [
    { "trigger": { "turn": ${siege.trigger.turn} }, "action": "moraleChange",
      "target": "${siege.target}", "value": "${siege.value}", "reason": "${siege.reason}" }
  ]
}
"""
        val harness = CampaignController.load(harnessJson, null)
        val triggerTurn = requireNotNull(siege.trigger.turn) { "围城触发回合缺失" }
        repeat(triggerTurn) { harness.step() }

        val logs = harness.saveBranch().eventLog.map { it.text }
        assertTrue("事件日志应包含「${siege.reason}」条目：$logs",
            logs.any { it.contains(siege.reason) })
    }

    // ── 用例 3：楚军被围 · 合围判据口径（四向受压 + 阈值）───────────────────────────

    @Test
    fun `被围判据 三向正交受压达到合围阈值 相邻应战优先于突围`() {
        val map = plainMap()
        val chu = corps("xiangyu", Cell(16, 16), sideId = "chu",
            morale = Morale.WAVERING, intent = Intent.ROUT)
        val han = listOf(
            corps("han1", Cell(15, 16), sideId = "han"),
            corps("han2", Cell(17, 16), sideId = "han"),
            corps("han3", Cell(16, 15), sideId = "han"),
        )

        // 真实判据锚点：IntentResolver.surrounded 四向 = col±1 / row±1，阈值 SURROUND_DIRS；
        // 棋盘越界方向视同受压。此处三向正交邻格落敌军、第四向 (16,17) 空置，受压计数 = 3，达到阈值。
        assertEquals(3, IntentResolver.SURROUND_DIRS)

        val decision = IntentResolver.resolve(chu, emptyList(), han, map, emptyList(), emptyList())

        // baseline 优先级顺序：规则 1 相邻应战先于规则 3 四面突围（被围三向均为邻接格），
        // 故公开裁决先落 FIGHT；突围分支理由文案锚点见 IntentResolver.kt「四面受围，向最弱方向突围」。
        assertEquals(Intent.FIGHT, decision.intent)
        assertEquals(Cell(15, 16), decision.target)
    }

    @Test
    fun `合围阈值未达 两向受压不判突围`() {
        val map = plainMap()
        val chu = corps("xiangyu", Cell(16, 16), sideId = "chu", intent = Intent.ROUT)
        val han = listOf(
            corps("han1", Cell(15, 16), sideId = "han"),
            corps("han2", Cell(17, 16), sideId = "han"),
        )

        val decision = IntentResolver.resolve(chu, emptyList(), han, map, emptyList(), emptyList())

        // 仅两向受压（计数 2 < SURROUND_DIRS 3），不落入四面突围分支。
        assertFalse("两向受压不应判 BREAKOUT", decision.intent == Intent.BREAKOUT)
    }

    // ── 用例 4：溃逃退路格 · 溃散军突围落点为远离敌军的可通行邻格 ────────────────────

    @Test
    fun `溃逃退路格 溃散军落点为远离敌军的可通行八向邻格`() {
        val map = plainMap()
        val chu = corps("xiangyu", Cell(16, 16), sideId = "chu", morale = Morale.BROKEN)
        val enemy = corps("han1", Cell(16, 12), sideId = "han")

        val decision = IntentResolver.resolve(chu, emptyList(), listOf(enemy), map, emptyList(), emptyList())

        // 规则 2：士气溃散 → ROUT；退路格由 farthestFromEnemies 在八向可通行邻格中取离敌军最远者。
        assertEquals(Intent.ROUT, decision.intent)
        val escape = decision.target
        assertNotNull("溃逃应给出退路格落点", escape)
        assertTrue("退路格须在八向邻格内：$escape", map.neighbors8(chu.position).contains(escape!!))
        assertTrue("退路格须可通行：$escape", map.passable(escape, ArmyType.REGULAR))
        assertTrue("退路格离敌军的八向距离不应短于当前格",
            octile(escape, enemy.position) >= octile(chu.position, enemy.position) - 1e-9)
    }

    // ── 用例 5：三家分晋 · 混战跑通，双方仍有活军，回合单调递增 ──────────────────────

    @Test
    fun `三家分晋 推进一回合不崩 智赵双方仍有活军 回合单调递增`() {
        val controller = CampaignController.load(campaignAsset("sanjia"), null)
        assertEquals("zhao", controller.definition.victory.side)
        assertEquals("zhibo", controller.definition.victory.target)

        val turns = mutableListOf<Int>()
        // 单回合冒烟推进：终局则止步，不硬撑回合数。
        if (controller.status == BattleStatus.ONGOING) {
            controller.step()
            turns += controller.turn
        }

        // 回合号单调递增（本用例单步，守住 1；多回合序列由调用方按序追加断言）。
        assertEquals(listOf(1), turns)
        assertTrue("回合号应自洽：turn=${controller.turn} elapsed=${controller.elapsedDays}",
            controller.turn == controller.elapsedDays)

        val ready = controller.corps.filter { it.combatReady() }
        assertTrue("棋盘上仍有可作战军队：${ready.size}", ready.isNotEmpty())
        assertTrue("智氏仍有活军", ready.any { it.sideId == "zhi" })
        assertTrue("赵氏仍有活军", ready.any { it.sideId == "zhao" })
    }
}
