package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回放导演栈事件派发单测（切片-07 / D2 修复 / GOTY 单 3）。
 *
 * 把守派发口径：断粮清补给不降士气、投降标记溃散、失守 / 被俘 / 全歼 / 暴露四动作落状态位、
 * 重复派发不二次结算、目标缺失 / 未接动作进告警台账且不抛异常。
 * 纯 JVM，时钟固定 0ms，不 sleep、不依赖系统时间。
 */
class ReplayDispatchTest {

    private fun director(armies: List<ArmyPiece>, events: List<BattleEvent>): ReplayDirector {
        val campaign = Campaign(
            id = "dispatch-test", title = "派发测试", era = "", context = "",
            rounds = 10,
            sides = listOf(
                BattleSide("a", "甲", SideRole.OWN),
                BattleSide("b", "乙", SideRole.ENEMY),
            ),
            armies = armies,
            phases = emptyList(),
            events = events,
            dailyLi = 50,
        )
        return ReplayDirector(campaign, { 0L })
    }

    private fun army(
        id: String,
        morale: Morale = Morale.STEADY,
        supply: Int = ArmyPiece.SUPPLY_FULL,
    ): ArmyPiece = ArmyPiece(
        id = id, name = id, sideId = "a",
        lat = 35.0, lng = 112.0, strength = 10, type = "regular",
        morale = morale, intent = Intent.ADVANCE, supply = supply,
    )

    @Test
    fun `supplyCut 清补给且不降士气`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SUPPLY_CUT, reason = "断粮测试"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals("断粮作用对象是补给，必须清零", 0, piece.supply)
        assertEquals("断粮不得错降士气", Morale.STEADY, piece.morale)
        assertTrue("正常派发不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `surrender 派发标记目标溃散`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SURRENDER, reason = "投降测试"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Morale.ROUT, piece.morale)
        assertTrue(piece.isRout)
    }

    @Test
    fun `已溃散棋子断粮不重复结算`() {
        val director = director(
            armies = listOf(army("a1", morale = Morale.ROUT)),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SUPPLY_CUT, reason = "溃兵断粮"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Morale.ROUT, piece.morale)
        assertEquals("已溃散棋子补给必须保留，不得被断粮分支清零",
            ArmyPiece.SUPPLY_FULL, piece.supply)
        assertTrue("已溃散棋子不重复结算补给", director.warnings.isEmpty())
    }

    @Test
    fun `目标棋子缺失记告警且不抛异常`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "ghost", action = EventAction.SURRENDER, reason = "幽灵目标"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Morale.STEADY, piece.morale)
        assertTrue(
            "缺失目标必须进告警台账：${director.warnings}",
            director.warnings.any { it.contains("目标 ghost 缺失") },
        )
    }

    // ── 本批补接：六种有状态位动作真分支 ──

    @Test
    fun `setIntent 改写棋子意图字段`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SET_INTENT,
                    value = "flank", reason = "侧翼机动"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Intent.FLANK, piece.intent)
        assertTrue("意图改写不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `setIntent 非法标签记告警并保留原意图，不静默回落 ADVANCE`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SET_INTENT,
                    value = "pincer", reason = "代号钳击"),
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SET_INTENT,
                    value = null, reason = "空标签"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals("非法标签不得改写意图字段", Intent.ADVANCE, piece.intent)
        assertEquals("未知标签与空标签各记一条告警", 2, director.warnings.size)
        assertTrue(
            "未知标签告警必须写明动作与非法 value：${director.warnings}",
            director.warnings.any {
                it.contains("SET_INTENT") && it.contains("pincer") && it.contains("未生效")
            },
        )
        assertTrue(
            "空标签告警必须进台账：${director.warnings}",
            director.warnings.any { it.contains("SET_INTENT") && it.contains("value=null") },
        )
    }

    @Test
    fun `setTarget 写入目标经纬度`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SET_TARGET,
                    value = "35.85,112.85", reason = "转进落点"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(35.85, piece.targetLat!!, 1e-9)
        assertEquals(112.85, piece.targetLng!!, 1e-9)
        assertTrue(piece.hasTarget)
        assertTrue("目标写入不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `strengthChange 按增减量改兵力且钳制非负`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.STRENGTH_CHANGE,
                    value = "-3", reason = "战损折兵"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(7, piece.strength)
        assertTrue("兵力变动不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `ambush 转入设伏意图并虚化`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.AMBUSH, reason = "关隘设伏"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Intent.AMBUSH, piece.intent)
        val visual = PieceVisual.of(piece, SideRole.OWN, selected = false)
        assertEquals(ReplayConfig.AMBUSH_OPACITY, visual.opacity, 0f)
    }

    @Test
    fun `flank 转入包抄意图`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.FLANK, reason = "侧翼包抄"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Intent.FLANK, piece.intent)
    }

    @Test
    fun `retreat 转入撤退意图`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.RETREAT, reason = "收兵回撤"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertEquals(Intent.RETREAT, piece.intent)
    }

    // ── supply 消费链：断粮视觉后果 ──

    @Test
    fun `断粮棋子视觉压暗并标记 starved，满补给棋子不受影响`() {
        val starved = army("a1", supply = 0)
        val full = army("a2", supply = ArmyPiece.SUPPLY_FULL)

        val starvedVisual = PieceVisual.of(starved, SideRole.OWN, selected = false)
        val fullVisual = PieceVisual.of(full, SideRole.OWN, selected = false)

        assertTrue(starvedVisual.supplyStarved)
        assertFalse(fullVisual.supplyStarved)
        assertTrue("断粮棋子透明度必须低于满补给", starvedVisual.opacity < fullVisual.opacity)
        assertTrue("断粮棋子顶光必须短于满补给", starvedVisual.topLightUnits < fullVisual.topLightUnits)
    }

    // ── warnings 上限 / 复位 ──

    @Test
    fun `告警台账超上限截断保最新条目`() {
        val director = director(armies = emptyList(), events = emptyList())

        repeat(ReplayDirector.MAX_WARNINGS + 5) { index ->
            director.recordWarning("告警 $index")
        }

        assertEquals(ReplayDirector.MAX_WARNINGS, director.warnings.size)
        assertTrue(
            "截断后必须保留最新一条：${director.warnings.last()}",
            director.warnings.last().contains("告警 ${ReplayDirector.MAX_WARNINGS + 4}"),
        )

        director.clearWarnings()
        assertTrue("复位后台账应为空", director.warnings.isEmpty())
    }

    // ── 本批补接：失守 / 被俘 / 全歼 / 暴露四动作落地（GOTY 单 3，审计第五节单 3）──

    @Test
    fun `defendFall 守方失守出局`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.DEFEND_FALL, reason = "城破失守"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertFalse("失守棋子必须出局", piece.alive)
        assertTrue(piece.isOut)
        assertEquals("失守保留残余兵力", 10, piece.strength)
        assertEquals("失守不改士气", Morale.STEADY, piece.morale)
        assertFalse("失守不得误标被俘", piece.surrendered)
        assertFalse("失守不得误标暴露", piece.exposed)
        assertTrue("落地动作不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `capture 标记被俘且仍在阵`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.CAPTURE, reason = "兵败被俘"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertTrue("被俘是被俘收编态，不是阵亡出局", piece.alive)
        assertTrue(piece.surrendered)
        assertFalse("被俘不得误标暴露", piece.exposed)
        assertEquals(10, piece.strength)
        assertTrue("落地动作不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `annihilate 全歼出局并清零兵力`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.ANNIHILATE, reason = "全军覆没"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertFalse("全歼棋子必须出局", piece.alive)
        assertTrue(piece.isOut)
        assertEquals("全歼兵力清零", 0, piece.strength)
        assertFalse("全歼不得误标被俘", piece.surrendered)
        assertTrue("落地动作不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `feignedRetreat 标记暴露且仍在阵`() {
        val director = director(
            armies = listOf(army("a1")),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.FEIGNED_RETREAT, reason = "佯退诱敌"),
            ),
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertTrue("佯退是暴露姿态，不是阵亡出局", piece.alive)
        assertTrue(piece.exposed)
        assertFalse("佯退不得误标被俘", piece.surrendered)
        assertTrue("落地动作不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `四动作重复派发不二次结算`() {
        // 同一回合把四类动作各派发两遍：导演 appliedEvents 按去重键登记之外，
        // 分支内对已落状态位再幂等一次；第二遍不得翻转 / 扰动已落状态。
        val once = listOf(
            BattleEvent(turn = 1, targetId = "a1", action = EventAction.DEFEND_FALL, reason = "失守重复"),
            BattleEvent(turn = 1, targetId = "a1", action = EventAction.CAPTURE, reason = "被俘重复"),
            BattleEvent(turn = 1, targetId = "a1", action = EventAction.ANNIHILATE, reason = "全歼重复"),
            BattleEvent(turn = 1, targetId = "a1", action = EventAction.FEIGNED_RETREAT, reason = "暴露重复"),
        )
        val director = director(armies = listOf(army("a1")), events = once + once)

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertTrue(piece.isOut)
        assertTrue(piece.surrendered)
        assertTrue(piece.exposed)
        assertEquals(0, piece.strength)
        assertTrue("重复派发不得产生二次结算告警", director.warnings.isEmpty())
    }

    @Test
    fun `四动作缺目标 id 记告警且不改状态`() {
        val missing = listOf(
            EventAction.DEFEND_FALL,
            EventAction.CAPTURE,
            EventAction.ANNIHILATE,
            EventAction.FEIGNED_RETREAT,
        )
        val director = director(
            armies = listOf(army("a1")),
            events = missing.map {
                BattleEvent(turn = 1, targetId = "ghost", action = it, reason = "幽灵目标")
            },
        )

        director.seek(1.0)
        director.update(0)

        val piece = director.armies().first { it.id == "a1" }
        assertTrue("缺目标不得改动出局位", piece.alive)
        assertFalse("缺目标不得标记被俘", piece.surrendered)
        assertFalse("缺目标不得标记暴露", piece.exposed)
        assertEquals("缺目标不得改动兵力", 10, piece.strength)
        assertEquals("缺目标动作各记一条告警", missing.size, director.warnings.size)
        assertTrue(
            "缺目标告警必须写明目标缺失：${director.warnings}",
            director.warnings.all { it.contains("目标 ghost 缺失") },
        )
    }
}
