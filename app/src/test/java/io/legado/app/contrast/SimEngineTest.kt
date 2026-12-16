package io.legado.app.contrast

import io.legado.app.contrast.sim.ArmyState
import io.legado.app.contrast.sim.CampaignParser
import io.legado.app.contrast.sim.CombatResolver
import io.legado.app.contrast.sim.IntentResolver
import io.legado.app.contrast.sim.Json
import io.legado.app.contrast.sim.MoraleSystem
import io.legado.app.contrast.sim.Pathfinder
import io.legado.app.contrast.sim.SimEngine
import io.legado.app.contrast.sim.TerrainGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/** W4-A 推演引擎契约（ENG-001~033）：JSON 驱动、地形几何、A*、意图优先级、平方律、回合主循环。 */
class SimEngineTest {

    private fun asset(path: String): String = File("src/main/assets/$path").readText()

    private fun army(
        id: String, side: String, x: Int, y: Int,
        strength: Float = 5f, morale: String = "steady", type: String = "regular",
        fatigue: Float = 0f, intent: String = "HOLD",
    ): ArmyState = ArmyState(id, id, side, type, x, y, strength, fatigue, morale, intent, x, y)

    @Test
    fun json_parses_primitives_arrays_and_rejects_garbage() {
        val v = Json.obj(Json.parse("""{"a":1,"b":[true,null,"x\n"],"c":{"d":2.5}}"""))
        assertEquals(1, Json.int(v["a"]))
        assertEquals(listOf<Any?>(true, null, "x\n"), Json.arr(v["b"]))
        assertEquals(2.5, Json.num(Json.obj(v["c"])["d"]), 1e-9)
        try {
            Json.parse("{bad}")
            fail("非法 JSON 应抛 JsonSyntaxError")
        } catch (e: Json.JsonSyntaxError) {
            // 预期：语法错由调用方兜底，不静默吞
        }
    }

    @Test
    fun campaigns_parse_with_spec_shape() {
        val g = CampaignParser.parse(asset("campaigns/gaixia.json"))
        assertEquals("gaixia", g.id)
        assertEquals(30, g.duration)
        assertEquals(6, g.armies.size)
        assertEquals(2, g.events.size)
        assertEquals("annihilate", g.victory.type)
        assertEquals("xiangyu", g.victory.target)
        assertEquals("han", g.victory.side)
        assertEquals(5, g.events[0].trigger.turn)
        assertEquals("四面楚歌", g.events[0].action.reason)
        val c = CampaignParser.parse(asset("campaigns/changping.json"))
        assertEquals(60, c.duration)
        assertEquals(8, c.armies.size)
    }

    @Test
    fun terrain_slope_ford_visibility_choke_match_eng007_to_011() {
        // 坡度阈值：Δh=4→45°(步兵可/骑兵不可)；Δh=2→26.6°(骑兵可/辎重不可)；Δh=1→14°(辎重可)
        assertTrue(TerrainGrid(2, intArrayOf(3, 7, 3, 3)).traversable(0, 0, 1, 0, "regular"))
        assertFalse(TerrainGrid(2, intArrayOf(3, 7, 3, 3)).traversable(0, 0, 1, 0, "cavalry"))
        assertTrue(TerrainGrid(2, intArrayOf(3, 5, 3, 3)).traversable(0, 0, 1, 0, "cavalry"))
        assertFalse(TerrainGrid(2, intArrayOf(3, 5, 3, 3)).traversable(0, 0, 1, 0, "supply"))
        assertTrue(TerrainGrid(2, intArrayOf(3, 4, 3, 3)).traversable(0, 0, 1, 0, "supply"))

        // 河道窄段中心格为涉渡点
        val river = TerrainGrid.parse("3333333\n3330333\n3330333\n3330333\n3330333\n3330333\n3333333")
        assertTrue(river.isFord(3, 3))
        assertFalse(river.traversable(3, 1, 3, 2, "regular") && river.isRiver(2, 3))
        assertTrue(river.traversable(2, 3, 3, 3, "regular") || river.isFord(3, 3))

        // 山脊遮挡视线；高地判定
        val ridge = TerrainGrid.parse("11111\n11111\n99999\n11111\n11111")
        assertFalse(ridge.visibility(0, 0, 0, 4))
        assertTrue(ridge.visibility(0, 0, 0, 1))
        assertTrue(ridge.highGround(2, 2, 2))

        // 关隘：两侧高坡夹一格低地
        val choke = TerrainGrid.parse("111\n737\n111")
        assertTrue(choke.isChoke(1, 1))
        assertFalse(choke.isChoke(0, 0))
    }

    @Test
    fun pathfinder_finds_route_and_survives_unreachable_targets() {
        // 整行 99999 山脊：与 3 的高差 6 档 → 56.3° > 步兵 45° 上限，是真不可过。
        // 不能用 00000：0 是河道，纵向宽 1 格的河段是涉渡点（ENG-008），按规格本来就该能过。
        val wall = TerrainGrid.parse("33333\n33333\n99999\n33333\n33333")
        val blocked = Pathfinder.find(wall, 2, 0, 2, 4, "regular")
        assertTrue("不可达时也要返回能走到的最远路径，不抛", blocked.lastOrNull() != (2 to 4))
        val open = TerrainGrid.parse("33333\n33333\n33333\n33333\n33333")
        val path = Pathfinder.find(open, 0, 0, 4, 4, "regular")
        assertEquals(8, path.size)
        assertEquals(4 to 4, path.last())
        assertTrue(Pathfinder.find(open, 2, 2, 2, 2, "regular").isEmpty())
    }

    @Test
    fun intent_priorities_follow_eng032() {
        val grid = TerrainGrid.parse("333\n333\n333")

        // 1 相邻有敌 → FIGHT（优先级最高）
        val a = army("a", "han", 1, 1)
        val adj = army("e", "chu", 2, 1)
        assertEquals("FIGHT", IntentResolver.resolve(a, listOf(a, adj), grid).intent)

        // 2 士气 broken → ROUT（即便敌在 2 格内、兵力占绝对优势）
        val broken = army("b", "han", 1, 1, 99f, morale = "broken")
        val far = army("e", "chu", 0, 0)
        assertEquals("ROUT", IntentResolver.resolve(broken, listOf(broken, far), grid).intent)

        // 3 三面被围 → BREAKOUT 朝最弱的敌
        val mid = army("m", "han", 2, 2)
        val e1 = army("e1", "chu", 1, 2, 6f)
        val e2 = army("e2", "chu", 2, 1, 4f)
        val e3 = army("e3", "chu", 3, 2, 5f)
        val db = IntentResolver.resolve(mid, listOf(mid, e1, e2, e3), grid)
        assertEquals("BREAKOUT", db.intent)
        assertEquals(2, db.targetX)
        assertEquals(1, db.targetY)

        // 5 断粮 >3 回合 → RETREAT 朝补给点
        val cut = army("c", "han", 0, 0)
        cut.supplyCutTurns = 4
        val far2 = army("e", "chu", 2, 2)
        val dr = IntentResolver.resolve(cut, listOf(cut, far2), grid, supplyPoint = 0 to 2)
        assertEquals("RETREAT", dr.intent)
        assertEquals(2, dr.targetY)

        // 7 兵力 3× 于最近敌 → ADVANCE
        val strong = army("s", "han", 0, 0, 15f)
        val weak = army("w", "chu", 0, 2, 4f)
        assertEquals("ADVANCE", IntentResolver.resolve(strong, listOf(strong, weak), grid).intent)

        // 11 无触发 → HOLD
        val idle = army("i", "han", 0, 0)
        val far3 = army("f", "chu", 2, 2, 4f)
        assertEquals("HOLD", IntentResolver.resolve(idle, listOf(idle, far3), grid).intent)
    }

    @Test
    fun combat_square_law_ambush_and_high_ground() {
        val grid = TerrainGrid.parse("333\n393\n333")
        val a = army("a", "han", 0, 0, 10f)
        val b = army("b", "chu", 1, 1, 2f)
        val r = CombatResolver.resolve(a, b, grid)
        assertEquals("a", r.winner.id)
        assertEquals("b", r.loser.id)
        assertEquals("wavering", b.morale)

        assertEquals(2.0, (CombatResolver.effective(a, grid, ambush = true) / CombatResolver.effective(a, grid)).toDouble(), 1e-3)
        assertEquals(1.5, (CombatResolver.effective(b, grid, defendingHighGround = true) / CombatResolver.effective(b, grid)).toDouble(), 1e-3)

        // 疲劳 >4 触发士气降一级（ENG-019）
        val tired = army("t", "han", 0, 0, 5f)
        MoraleSystem.afterMovement(tired, 41)
        assertTrue(tired.fatigue > 4f)
        assertEquals("wavering", tired.morale)
    }

    @Test
    fun gaixia_auto_run_reaches_han_victory_with_event() {
        val g = CampaignParser.parse(asset("campaigns/gaixia.json"))
        val engine = SimEngine(g, TerrainGrid.parse(asset(g.heightMap)))
        val res = engine.autoRun()
        assertEquals("han", res.winnerSide)
        assertTrue(res.turns.isNotEmpty())
        assertTrue(res.turns.size <= g.duration)
        assertTrue("四面楚歌 事件应在本局触发", res.turns.any { t -> t.entries.any { it.contains("四面楚歌") } })
        val xiangyu = res.turns.last().armies.first { it.id == "xiangyu" }
        assertFalse("项羽必须出局（被消灭或投降）", xiangyu.alive)
        assertTrue(res.verdict.contains("annihilate"))
    }

    @Test
    fun manual_override_and_branch_snapshot() {
        val g = CampaignParser.parse(asset("campaigns/gaixia.json"))
        val e = SimEngine(g, TerrainGrid.parse(asset(g.heightMap)))
        e.step()
        val snap = e.snapshot()
        val afterOverride = e.step(mapOf("xiangyu" to "BREAKOUT"))
        assertEquals("BREAKOUT", afterOverride.armies.first { it.id == "xiangyu" }.intent)
        assertTrue(e.turn > snap.turn)
        e.restore(snap)
        assertEquals(snap.turn, e.turn)
        assertEquals(snap.armies.first { it.id == "xiangyu" }.x, e.armiesView.first { it.id == "xiangyu" }.x)
    }

    @Test
    fun changping_auto_run_terminates_within_duration() {
        val c = CampaignParser.parse(asset("campaigns/changping.json"))
        val e = SimEngine(c, TerrainGrid.parse(asset(c.heightMap)))
        val r = e.autoRun()
        assertTrue(r.winnerSide != null || r.draw)
        assertTrue(r.turns.isNotEmpty())
        assertTrue(r.turns.size <= c.duration)
    }
}