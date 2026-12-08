package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.BranchCompareAssembly
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.CompareSession
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAction
import io.legado.app.ui.map.crossing.model.EventDef
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.model.TriggerDef
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import io.legado.app.ui.map.crossing.model.visionRadiusCells
import io.legado.app.ui.map.crossing.terrain.HeightRaster
import io.legado.app.ui.map.crossing.terrain.TerrainCost
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U12 四渡赤水引擎 · v1 可观察行为基线快照（P0-c，返工 v2 前冻结）。
 *
 * 【快照口径】本类锁定的是**当前工作树代码的实际行为**，不是规格期望值。期望值来源 =
 * 源码常量/公式推演 + 既有测试先例（CampaignControllerTest / VictoryCheckerTest /
 * TriggerEngineTest / TerrainCostTest / SnapshotDiffTest 已断言过的同口径取值）；
 * 本环境禁本地编译与跑测，测试能否真跑绿以 push 后云端 CI 为准。
 *
 * 【覆盖维度】
 *  1. 兵种速度 / 视野半径 / 战斗倍率 / 士气疲劳 / 天候地形代价等常量口径；
 *  2. 兰彻斯特遭遇战结算纯函数的推演数值（等力 / 伏击 / 高地三例）；
 *  3. 确定性推演场景：HOLD 平场三回合的回合序列、状态、兵力、疲劳、补给；
 *  4. 胜负判定纯函数：歼灭 / 防御 / 溃退三态 v1 结论；
 *  5. 条件触发器：JSON 下标顺序点燃 + 一次性去重；
 *  6. 砍功能 S1（情报模糊半径）v1 现状：内部半径出口存在，但快照视图未下发半径 / 盲区文案；
 *  7. 砍功能 S4（分支并列对比）v1 现状：存档回滚一致 + 对比装配纯函数三态；
 *  8. 砍功能 S5（手动拖拽意图）v1 现状：控制器 overrides 接口接受任意意图；
 *  9. 确定性来源：固定种子合成高程场两次生成逐像素相等。
 *
 * 【未覆盖】shell 层（CrossingShell 等 android.graphics 依赖）手势盘可选意图集；
 * HeightMapRasterCache 的 nanoTime LRU 逐出次序（时钟依赖不可注入）。详见基线文档。
 */
class CrossingV1BaselineTest {

    private val focus = TerrainFocus(Geo(0.0, 0.0), 50.0)
    private val gridN = CampaignController.GRID_N

    // ── 夹具构造 ──────────────────────────────────────────────

    private fun corps(
        id: String,
        side: String,
        strength: Double = 5.0,
        morale: Morale = Morale.STEADY,
        alive: Boolean = true,
        surrendered: Boolean = false,
        latLng: Geo = Geo(0.0, 0.0),
    ) = Corps(
        id = id,
        name = id,
        sideId = side,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = morale,
        intent = Intent.HOLD,
        position = Cell(16, 16),
        latLng = latLng,
        target = null,
        supply = 5,
        supplyCutTurns = 0,
        alive = alive,
        surrendered = surrendered,
        exposed = false,
        highGround = false,
        route = emptyList(),
        lastKnown = emptyMap(),
        visionRadiusCells = 4,
    )

    private fun baselineView(id: String) = CorpsView(
        id = id,
        name = id,
        sideId = "a",
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 5.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = Intent.HOLD,
        lat = 28.35,
        lng = 105.85,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = emptyList(),
    )

    /** 平场栅格：全域同高程（约 439m 丘陵平地），通视恒真、无水面 / 关隘，供确定性布位。 */
    private fun flatPlainRaster(): HeightRaster =
        HeightRaster.create(
            gridN,
            gridN,
            IntArray(gridN * gridN) { 16 },
            degradedHint = false,
        )

    // ── 维度 1：常量口径锁定 ───────────────────────────────────

    @Test
    fun `基线-01 兵种速度基数与视野半径锁定 v1 口径`() {
        // 出处：Enums.kt:55-60（speedBase）；CampaignModels.kt:205-211（visionRadiusCells）。
        assertEquals(1.40, ArmyType.CAVALRY.speedBase, 1e-9)
        assertEquals(1.10, ArmyType.ELITE.speedBase, 1e-9)
        assertEquals(1.00, ArmyType.REGULAR.speedBase, 1e-9)
        assertEquals(0.80, ArmyType.MILITIA.speedBase, 1e-9)

        assertEquals(6, ArmyType.CAVALRY.visionRadiusCells)
        assertEquals(5, ArmyType.ELITE.visionRadiusCells)
        assertEquals(4, ArmyType.REGULAR.visionRadiusCells)
        assertEquals(3, ArmyType.MILITIA.visionRadiusCells)
    }

    @Test
    fun `基线-02 战斗倍率与士气疲劳阈值锁定 v1 口径`() {
        // 出处：CombatResolver.kt:51-57；MoraleSystem.kt:58-67。
        assertEquals(2.0, CombatResolver.AMBUSH_MULTIPLIER, 1e-9)
        assertEquals(1.5, CombatResolver.HIGH_GROUND_MULTIPLIER, 1e-9)
        assertEquals(0.4, CombatResolver.CASUALTY_RATE, 1e-9)

        assertEquals(5.0, MoraleSystem.FATIGUE_MAX, 1e-9)
        assertEquals(4.0, MoraleSystem.FATIGUE_MORALE_DROP, 1e-9)
        assertEquals(3, MoraleSystem.SUPPLY_CUT_TURNS)
        assertEquals(0.5, MoraleSystem.SUPPLY_CUT_FATIGUE_ADD, 1e-9)
    }

    @Test
    fun `基线-03 天候折减与地形代价表锁定 v1 口径`() {
        // 出处：TerrainCost.kt:21-27（地形系数）、TerrainCost.kt:50-56（天候折减）。
        assertEquals(1.0, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.PLAIN, false), 1e-9)
        assertEquals(1.4, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.HILL, false), 1e-9)
        assertEquals(2.0, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.MOUNTAIN, false), 1e-9)
        assertEquals(2.5, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.SNOW, false), 1e-9)
        assertEquals(3.0, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.WATER, true), 1e-9)
        assertEquals(99.0, TerrainCost.terrainFactor(io.legado.app.ui.map.crossing.model.TerrainKind.WATER, false), 1e-9)

        assertEquals(1.0, TerrainCost.weatherModifier(null), 1e-9)
        assertEquals(1.0, TerrainCost.weatherModifier("clear"), 1e-9)
        assertEquals(0.90, TerrainCost.weatherModifier("fog"), 1e-9)
        assertEquals(0.85, TerrainCost.weatherModifier("wind"), 1e-9)
        assertEquals(0.75, TerrainCost.weatherModifier("rain"), 1e-9)
        assertEquals(0.60, TerrainCost.weatherModifier("snow"), 1e-9)
    }

    @Test
    fun `基线-04 控制器网格、日行、遭遇、日志常量锁定 v1 口径`() {
        // 出处：CampaignController.kt:1038-1044、1175-1184。
        assertEquals(32, CampaignController.GRID_N)
        assertEquals(4, CampaignController.BASE_DAILY_CELLS)
        assertEquals(1, CampaignController.ENCOUNTER_RANGE)
        assertEquals(8, CampaignController.LOG_TAIL)
        assertEquals(64, CampaignController.LOG_CAPACITY)
        assertEquals(8, CampaignController.MAX_STALE_RADIUS_CELLS)
        assertEquals(1, CampaignController.STALE_DRIFT_CELLS_PER_TURN)
    }

    // ── 维度 2：遭遇战结算纯函数推演值 ─────────────────────────

    @Test
    fun `基线-05 等力交战：双方各损两成均值，攻方胜、守方不退`() {
        // 手算：effA=10²=100，effD=10²=100，pool=(10+10)×0.5×0.4=4.0；
        // attackerLoss=4×100/200=2.0，defenderLoss=4×100/200=2.0；effA≥effD 攻方胜。
        val outcome = CombatResolver.resolve(
            corps("a", "a", strength = 10.0),
            corps("d", "b", strength = 10.0),
            ambushed = false,
            highGroundDef = false,
        )
        assertEquals(2.0, outcome.attackerLoss, 1e-9)
        assertEquals(2.0, outcome.defenderLoss, 1e-9)
        assertEquals(true, outcome.attackerWon)
        assertFalse(outcome.defenderRetreated)
    }

    @Test
    fun `基线-06 伏击方：战力翻倍，守方损耗按占比放大`() {
        // 手算：effA=10²×2=200，effD=100，effSum=300，pool=4.0；
        // attackerLoss=4×100/300≈1.3333，defenderLoss=4×200/300≈2.6667。
        val outcome = CombatResolver.resolve(
            corps("a", "a", strength = 10.0),
            corps("d", "b", strength = 10.0),
            ambushed = true,
            highGroundDef = false,
        )
        assertEquals(4.0 * 100.0 / 300.0, outcome.attackerLoss, 1e-9)
        assertEquals(4.0 * 200.0 / 300.0, outcome.defenderLoss, 1e-9)
        assertEquals(true, outcome.attackerWon)
    }

    @Test
    fun `基线-07 高地防御：守方战力一倍半，攻方不胜且守方后撤`() {
        // 手算：effA=100，effD=10²×1.5=150，effSum=250，pool=4.0；
        // attackerLoss=4×150/250=2.4，defenderLoss=4×100/250=1.6；
        // effA<effD 攻方不胜；defenderLoss(1.6)≤attackerLoss(2.4) → 守方后撤。
        val outcome = CombatResolver.resolve(
            corps("a", "a", strength = 10.0),
            corps("d", "b", strength = 10.0),
            ambushed = false,
            highGroundDef = true,
        )
        assertEquals(4.0 * 150.0 / 250.0, outcome.attackerLoss, 1e-9)
        assertEquals(4.0 * 100.0 / 250.0, outcome.defenderLoss, 1e-9)
        assertFalse(outcome.attackerWon)
        assertEquals(true, outcome.defenderRetreated)
    }

    // ── 维度 3：确定性推演场景（HOLD 平场三回合）────────────────

    @Test
    fun `基线-08 HOLD 平场三回合：回合天数同步递增，兵力疲劳补给零漂移`() {
        val controller = CampaignController.load(HOLD_JSON, flatPlainRaster())
        assertEquals(0, controller.turn)
        assertEquals(0, controller.elapsedDays)

        val snaps = (1..3).map { controller.step() }
        assertEquals(listOf(1, 2, 3), snaps.map { it.turn })
        assertEquals(listOf(1, 2, 3), snaps.map { it.elapsedDays })
        assertTrue(snaps.all { it.status == BattleStatus.ONGOING })
        assertTrue(snaps.all { it.corps.size == 2 })

        // HOLD 零行军：marchCells=0 → 不扣补给、不增疲劳（MoraleSystem.kt:34-40）。
        controller.corps.forEach { c ->
            assertEquals(true, c.alive, "维度=兵力存活：${c.id} 应存活")
            assertEquals("维度=疲劳：${c.id} 疲劳保持 0", 0.0, c.fatigue, 1e-9)
            assertEquals("维度=补给：${c.id} 补给保持 5", 5, c.supply)
        }
    }

    // ── 维度 4：胜负判定纯函数 v1 结论 ─────────────────────────

    @Test
    fun `基线-09 歼灭、防御、溃退三态胜负判定锁定 v1 结论`() {
        val point = Geo(lat = 28.35, lng = 105.85)
        val pointKey = "${"%.4f".format(point.lng)},${"%.4f".format(point.lat)}"

        // ANNIHILATE：目标被歼 / 投降 → 胜；目标存活且回合耗尽 → 负。
        val anniDef = VictoryDef(VictoryType.ANNIHILATE, "a1", "a", null, 3, "AND", emptyList())
        val dead = VictoryChecker.check(
            anniDef, listOf(corps("a1", "a", alive = false)), 1, 30,
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals(BattleStatus.VICTORY, dead.status)
        assertEquals("a", dead.winnerSide)
        val exhausted = VictoryChecker.check(
            anniDef, listOf(corps("a1", "a")), 31, 30,
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals(BattleStatus.DEFEAT, exhausted.status)

        // DEFEND：敌方占据据点 → 负；防御方溃散 → 负；撑满回合且友方占据 → 胜。
        val defendDef = VictoryDef(VictoryType.DEFEND, null, "a", point, 3, "AND", emptyList())
        val lost = VictoryChecker.check(
            defendDef, listOf(corps("a1", "a")), 5, 30,
            emptyMap(), mapOf(pointKey to "b"), emptySet(),
        )
        assertEquals(BattleStatus.DEFEAT, lost.status)
        val defendersGone = VictoryChecker.check(
            defendDef, emptyList(), 5, 30,
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals(BattleStatus.DEFEAT, defendersGone.status)
        val held = VictoryChecker.check(
            defendDef, listOf(corps("a1", "a")), 30, 30,
            emptyMap(), mapOf(pointKey to "a"), emptySet(),
        )
        assertEquals(BattleStatus.VICTORY, held.status)

        // ROUT：敌军全部 BROKEN → 胜；仍有稳态敌军 → 进行中。
        val routDef = VictoryDef(VictoryType.ROUT, null, "a", null, 3, "AND", emptyList())
        val routed = VictoryChecker.check(
            routDef, listOf(corps("b1", "b", morale = Morale.BROKEN)), 5, 30,
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals(BattleStatus.VICTORY, routed.status)
        val steady = VictoryChecker.check(
            routDef, listOf(corps("b1", "b", morale = Morale.STEADY)), 5, 30,
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals(BattleStatus.ONGOING, steady.status)
    }

    // ── 维度 5：触发器顺序与一次性去重 ─────────────────────────

    @Test
    fun `基线-10 触发器按 JSON 下标顺序点燃，已点燃回合内不重复`() {
        val events = listOf(
            EventDef(TriggerDef(turn = 1, null, null, null, null), EventAction.MORALE_CHANGE, "a1", "steady", null, "事件甲"),
            EventDef(TriggerDef(turn = 1, null, null, null, null), EventAction.MORALE_CHANGE, "a1", "wavering", null, "事件乙"),
        )
        val army = listOf(corps("a1", "a"))
        val matches = TriggerEngine.evaluate(events, army, turn = 1, fired = emptySet(), focus, gridN)
        assertEquals("维度=触发顺序：命中下标应按 JSON 下标 0、1 排列", listOf(0, 1), matches.map { it.index })

        val fired = matches.map { it.index }.toSet()
        val again = TriggerEngine.evaluate(events, army, turn = 1, fired = fired, focus, gridN)
        assertEquals("维度=一次性语义：已点燃事件不得重复命中", emptyList<TriggerEngine.Match>(), again)
    }

    @Test
    fun `基线-11 控制器首回合点燃两条 turn-1 事件，日志按序留档且不重复`() {
        val controller = CampaignController.load(TRIGGER_JSON, flatPlainRaster())
        val first = controller.step()
        val texts = first.events.map { it.text }
        val idxJia = texts.indexOfFirst { it.contains("事件甲") }
        val idxYi = texts.indexOfFirst { it.contains("事件乙") }
        assertTrue("首回合应点燃事件甲（idx=$idxJia）", idxJia >= 0)
        assertTrue("首回合应点燃事件乙（idx=$idxYi）", idxYi >= 0)
        assertTrue("维度=触发顺序：甲先于乙", idxJia < idxYi)

        val second = controller.step()
        // 一次性语义：第二回合不得再补点燃同一批 turn-1 事件。
        assertEquals("第二回合事件条数不应因重复点燃而增加", first.events.size, second.events.size)
    }

    // ── 维度 6：砍功能 S1 · 情报模糊半径 v1 现状 ────────────────

    @Test
    fun `基线-12 S1 内部半径出口存在，但快照视图未下发半径与盲区文案字段`() {
        // v1 现状（当前工作树）：决策层感知位置 / 内部半径出口（reportRadiusCells /
        // blindZoneLabel）已落地；但 Corps.toView 未填充 CorpsView.reportRadiusCells /
        // blindZoneLabel，视图快照两字段恒为缺省 null。返工 v2 以此为对照基线。
        val fog = CampaignController.load(FOG_JSON, flatPlainRaster())
        fog.step()
        val fogView = fog.snapshot().corps.first { it.id == "b1" }
        assertFalse("从未侦察敌军不应标记观测", fogView.observed)
        assertNull(fogView.reportLat)
        assertNull("v1 视图未下发模糊半径字段", fogView.reportRadiusCells)
        assertNull("v1 视图未下发盲区文案字段", fogView.blindZoneLabel)
        assertNull("内部出口：从未侦察敌军半径为 null", fog.reportRadiusCells("b1"))
        assertEquals(CampaignController.BLIND_ZONE_LABEL, fog.blindZoneLabel("b1"))

        val near = CampaignController.load(NEAR_JSON, flatPlainRaster())
        near.step()
        val nearView = near.snapshot().corps.first { it.id == "b1" }
        assertEquals(true, nearView.observed, "近距离敌军应被标记观测")
        assertEquals("内部出口：刚目睹半径为 0", 0, near.reportRadiusCells("b1"))
        assertNull("v1 已观测视图同样未下发半径字段", nearView.reportRadiusCells)
        assertNull(nearView.blindZoneLabel)
    }

    // ── 维度 7：砍功能 S4 · 分支并列对比 v1 现状 ───────────────

    @Test
    fun `基线-13 S4 分支存档回滚一致，对比装配纯函数三态齐备`() {
        val controller = CampaignController.load(HOLD_JSON, flatPlainRaster())
        controller.step()
        val branch = controller.saveBranch()
        val strengthAtBranch = controller.corps.map { it.strength }
        repeat(3) { controller.step() }

        controller.restoreBranch(branch)
        assertEquals(branch.turn, controller.turn)
        assertEquals(branch.elapsedDays, controller.elapsedDays)
        controller.corps.forEachIndexed { index, corps ->
            assertEquals("回滚后兵力应与存档一致", strengthAtBranch[index], corps.strength, 1e-6)
        }

        // 装配三态：无存档 → NeedArchive；双线一致 → Ready.identical；存档线全空 → Invalidated。
        val needArchive = BranchCompareAssembly.prepare(emptyList(), null, null, null)
        assertTrue(needArchive is CompareSession.NeedArchive)

        val snap = TurnSnapshot(1, 1, BattleStatus.ONGOING, null, listOf(baselineView("x")), emptyList())
        val ready = BranchCompareAssembly.prepare(listOf(snap), listOf(snap.copy()), null, null)
        assertTrue(ready is CompareSession.Ready)
        assertTrue((ready as CompareSession.Ready).identical)

        val deadSnap = TurnSnapshot(1, 1, BattleStatus.ONGOING, null, emptyList(), emptyList())
        val invalidated = BranchCompareAssembly.prepare(listOf(snap), listOf(deadSnap), null, null)
        assertTrue(invalidated is CompareSession.Invalidated)
    }

    // ── 维度 8：砍功能 S5 · 手动覆盖意图 v1 现状 ────────────────

    @Test
    fun `基线-14 S5 控制器 overrides 接口接受任意意图并落到军队意图`() {
        // v1 现状：step(overrides) 接口层支持任意 Intent 覆盖（壳层手势盘可选集属
        // shell/android 层，不在本纯 JVM 基线覆盖域）。
        val controller = CampaignController.load(HOLD_JSON, flatPlainRaster())
        controller.step(mapOf("a1" to Intent.FLANK))
        assertEquals("手动覆盖意图应落到军队运行态", Intent.FLANK,
            controller.corps.first { it.id == "a1" }.intent)
    }

    // ── 维度 9：确定性来源核查 ──────────────────────────────────

    @Test
    fun `基线-15 固定种子合成高程场两次生成逐像素相等，无进程内随机漂移`() {
        val first = HeightRaster.synthetic(seed = 42L, gridN = gridN, degraded = true)
        val second = HeightRaster.synthetic(seed = 42L, gridN = gridN, degraded = true)
        assertArrayEquals(first.data, second.data)
    }

    // ── 夹具 JSON ──────────────────────────────────────────────

    private companion object {
        /** HOLD 平场确定性场景：双 REGULAR 据守，相隔远端，首回合不接触交战。 */
        const val HOLD_JSON: String = """
        {
          "id": "baseline-hold",
          "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
          "duration": 20,
          "victory": { "type": "defend", "side": "a" },
          "armies": [
            { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.01, 0.01],
              "strength": 5, "type": "regular", "fatigue": 0, "morale": "steady", "intent": "hold", "supply": 5 },
            { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.40, 0.40],
              "strength": 5, "type": "regular", "fatigue": 0, "morale": "steady", "intent": "hold", "supply": 5 }
          ]
        }
        """

        /** 触发器顺序用例：两条 turn-1  moraleChange 事件，下标 0 / 1。 */
        const val TRIGGER_JSON: String = """
        {
          "id": "baseline-trigger",
          "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
          "duration": 10,
          "victory": { "type": "defend", "side": "a" },
          "armies": [
            { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.01, 0.01],
              "strength": 5, "type": "regular", "morale": "steady", "intent": "hold" },
            { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.40, 0.40],
              "strength": 5, "type": "regular", "morale": "steady", "intent": "hold" }
          ],
          "events": [
            { "trigger": { "turn": 1 }, "action": "moraleChange", "target": "a1", "value": "wavering", "reason": "事件甲" },
            { "trigger": { "turn": 1 }, "action": "moraleChange", "target": "a1", "value": "steady", "reason": "事件乙" }
          ]
        }
        """

        /** 情报雾用例：敌军远在视野外，从未被目睹。 */
        const val FOG_JSON: String = """
        {
          "id": "baseline-fog",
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

        /** 近距离用例：双方近乎同格，首回合即在视野内被目睹。 */
        const val NEAR_JSON: String = """
        {
          "id": "baseline-near",
          "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
          "duration": 10,
          "victory": { "type": "defend", "side": "a" },
          "armies": [
            { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.000, 0.000],
              "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" },
            { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.001, 0.001],
              "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" }
          ]
        }
        """
    }
}
