package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战役回放导演单测（切片-07）：出生编排时序、推演时钟、事件派发、栏位空闲隐藏、
 * 剧场锁定、交战两阶段、棋子视觉派生。纯 JVM，时钟注入可直接推进毫秒断言。
 */
class ReplayDirectorTest {

    private fun director(now: Long = 0L, campaign: Campaign = SeedReplay.changping): Pair<ReplayDirector, MutableLongClock> {
        val clock = MutableLongClock(now)
        return ReplayDirector(campaign, clock::get) to clock
    }

    // ── 出生编排 ──

    @Test
    fun `出生编排按毫秒推进五个阶段`() {
        val (director, clock) = director(0)
        clock.set(200); assertEquals(BirthStage.GRID, director.birthStage(clock.get()))
        clock.set(600); assertEquals(BirthStage.RISE, director.birthStage(clock.get()))
        clock.set(900); assertEquals(BirthStage.FOG, director.birthStage(clock.get()))
        clock.set(1100); assertEquals(BirthStage.DROP, director.birthStage(clock.get()))
        clock.set(1300); assertEquals(BirthStage.READY, director.birthStage(clock.get()))
    }

    // ── 推演时钟 ──

    @Test
    fun `播放按 1_2 秒每回合推进，暂停后不走`() {
        val (director, clock) = director()
        director.play()
        director.update(ReplayConfig.TURN_DURATION_MS)
        assertEquals(1.0, director.turn, 1e-9)
        director.pause()
        director.update(ReplayConfig.TURN_DURATION_MS)
        assertEquals(1.0, director.turn, 1e-9)
    }

    @Test
    fun `播完自动暂停并钳制在总回合`() {
        val (director, _) = director()
        director.seek(30.0)
        director.play()
        director.update(10_000)
        assertFalse(director.playing)
        assertEquals(30.0, director.turn, 1e-9)
    }

    @Test
    fun `单步仅在暂停态可用，跳转钳制区间`() {
        val (director, _) = director()
        director.play()
        director.stepForward()
        assertEquals(0.0, director.turn, 1e-9)
        director.pause()
        director.stepForward()
        assertEquals(1.0, director.turn, 1e-9)
        director.seek(99.0)
        assertEquals(30.0, director.turn, 1e-9)
        director.seek(-3.0)
        assertEquals(0.0, director.turn, 1e-9)
    }

    @Test
    fun `阶段铜点跳转到该阶段首回合`() {
        val (director, _) = director()
        val phase = SeedReplay.changping.phases.first { it.label == "合围" }
        director.jumpPhase(phase)
        assertEquals(phase.turn.toDouble(), director.turn, 1e-9)
        assertEquals(phase.label, director.currentPhase()?.label)
    }

    // ── 事件派发 ──

    @Test
    fun `回合事件依次改变士气直至溃散`() {
        val (director, _) = director()

        director.seek(16.0)
        director.update(0)
        val lianpo = director.armies().first { it.id == "lianpo" }
        assertEquals(Morale.WAVERING, lianpo.morale)

        director.seek(22.0)
        director.update(0)
        val zhaokuo = director.armies().first { it.id == "zhaokuo" }
        // 断粮清补给，不降士气（D2 语义修正：旧实现错把 supplyCut 写成士气动摇）。
        assertEquals(0, zhaokuo.supply)
        assertEquals(Morale.STEADY, zhaokuo.morale)

        director.seek(28.0)
        director.update(0)
        val routed = director.armies().first { it.id == "zhaokuo" }
        assertEquals(Morale.ROUT, routed.morale)
    }

    // ── 栏位空闲隐藏 ──

    @Test
    fun `三秒无操作顶栏淡出底栏收起，碰屏恢复`() {
        val (director, clock) = director()
        director.update(0)
        assertTrue(director.topBarVisible)
        assertTrue(director.bottomBarExpanded)

        clock.set(ReplayConfig.TOP_BAR_IDLE_MS + 1)
        director.update(0)
        assertFalse(director.topBarVisible)
        assertFalse(director.bottomBarExpanded)

        director.interact()
        assertTrue(director.topBarVisible)
        assertTrue(director.bottomBarExpanded)
    }

    @Test
    fun `信息卡三秒超时收回`() {
        val (director, clock) = director()
        director.showInfo(ReplayInfoKind.PIECE, "白起", "主力 · 士气高昂")
        assertNotNull(director.infoCard)
        clock.set(ReplayConfig.INFO_CARD_TTL_MS)
        director.update(0)
        assertFalse(director.infoCard != null)
    }

    // ── 剧场模式 ──

    @Test
    fun `剧场模式锁定选中与碰屏，退出后恢复`() {
        val (director, clock) = director()
        director.enterTheater()
        assertTrue(director.theaterMode)
        director.selectPiece("baiqi")
        assertFalse(director.selectedPieceId == "baiqi")
        director.interact()
        assertTrue(director.theaterMode)
        director.exitTheater()
        assertFalse(director.theaterMode)
    }

    // ── 交战效果 ──

    @Test
    fun `敌我棋子相邻触发交战，两阶段后结束`() {
        val campaign = Campaign(
            id = "clash-test", title = "测试交战", era = "", context = "",
            rounds = 10,
            sides = listOf(
                BattleSide("a", "甲", SideRole.OWN),
                BattleSide("b", "乙", SideRole.ENEMY),
            ),
            armies = listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE, 35.01, 112.01),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 8, "regular",
                    Morale.HIGH, Intent.ADVANCE, 35.00, 112.00),
            ),
            phases = emptyList(), events = emptyList(), dailyLi = 50,
        )
        val (director, clock) = director(campaign = campaign)
        director.update(0)
        assertEquals(1, director.clashes.size)

        val clash = director.clashes.first()
        clock.set(100)
        assertEquals(ClashStage.RING, clash.stage(clock.get()))
        assertTrue(clash.ringRadiusDp(clock.get()) > 0f)
        clock.set(400)
        assertEquals(ClashStage.CHARGE, clash.stage(clock.get()))
        assertEquals(2, clash.chargeCycles(clock.get()))
        clock.set(700)
        assertEquals(ClashStage.DONE, clash.stage(clock.get()))
        director.update(0)
        assertTrue(director.clashes.isEmpty())
    }

    @Test
    fun `冲击环 200ms 扩到 120dp`() {
        val effect = ClashEffect("c1", LatLng(35.0, 112.0), 0)
        assertEquals(ReplayConfig.CLASH_RING_RADIUS_DP, effect.ringRadiusDp(200), 0.01f)
        val sparks = effect.sparks()
        assertTrue(sparks.size in ReplayConfig.SPARKS_MIN..ReplayConfig.SPARKS_MAX)
    }

    @Test
    fun `遭遇光环 300ms 内有效`() {
        val ring = EncounterRing("e1", LatLng(35.0, 112.0), 0)
        assertTrue(ring.active(150))
        assertFalse(ring.active(300))
    }

    // ── 棋子 / 箭头视觉 ──

    @Test
    fun `溃散碎片 6 到 8 片，超时留残影圈`() {
        val rout = ArmyPiece("r1", "溃兵", "b", 35.0, 112.0, 5, "militia",
            Morale.ROUT, Intent.RETREAT)
        val visual = PieceVisual.of(rout, SideRole.ENEMY, selected = false, routElapsedMs = 0)
        assertNotNull(visual.routShards)
        assertTrue(visual.routShards!!.size in ReplayConfig.ROUT_SHARDS_MIN..ReplayConfig.ROUT_SHARDS_MAX)
        val late = PieceVisual.of(rout, SideRole.ENEMY, selected = false,
            routElapsedMs = ReplayConfig.ROUT_DURATION_MS + 1)
        assertTrue(late.residualRing)
    }

    @Test
    fun `设伏棋子虚化 0_3，选中呼吸加快到 400ms`() {
        val ambush = ArmyPiece("am1", "伏兵", "a", 35.0, 112.0, 6, "cavalry",
            Morale.HIGH, Intent.AMBUSH)
        val visual = PieceVisual.of(ambush, SideRole.OWN, selected = false)
        assertEquals(ReplayConfig.AMBUSH_OPACITY, visual.opacity, 0f)

        val normal = ArmyPiece("n1", "正兵", "a", 35.1, 112.1, 10, "elite",
            Morale.HIGH, Intent.ADVANCE)
        val selected = PieceVisual.of(normal, SideRole.OWN, selected = true)
        assertEquals(ReplayConfig.SELECTED_BREATH_MS, selected.breathMs)
    }

    @Test
    fun `主力棋子尺寸乘 1_5 倍`() {
        val main = ArmyPiece("m1", "主力", "a", 35.0, 112.0, 14, "elite",
            Morale.HIGH, Intent.ADVANCE)
        val minor = ArmyPiece("s1", "偏师", "a", 35.2, 112.2, 5, "militia",
            Morale.HIGH, Intent.ADVANCE)
        val mainVisual = PieceVisual.of(main, SideRole.OWN, false)
        val minorVisual = PieceVisual.of(minor, SideRole.OWN, false)
        assertTrue(mainVisual.scale > minorVisual.scale)
        assertTrue(mainVisual.scale / minorVisual.scale > ReplayConfig.MAIN_FORCE_SCALE * 0.9)
    }

    @Test
    fun `意图映射箭头五种样式，设伏不出兵锋`() {
        assertEquals(ArrowStyle.SOLID, BattleArrow.styleFor(Intent.ADVANCE))
        assertEquals(ArrowStyle.DASHED, BattleArrow.styleFor(Intent.RAPID))
        assertEquals(ArrowStyle.ARC, BattleArrow.styleFor(Intent.FLANK))
        assertEquals(ArrowStyle.SCATTER, BattleArrow.styleFor(Intent.RETREAT))
        assertEquals(ArrowStyle.AMBUSH_DOT, BattleArrow.styleFor(Intent.AMBUSH))

        val ambush = ArmyPiece("am2", "伏兵", "a", 35.0, 112.0, 6, "cavalry",
            Morale.HIGH, Intent.AMBUSH)
        assertFalse(BattleArrow.fromPiece(ambush, SideRole.OWN) != null)
    }

    // ── 兵力阈值条件触发（GOTY 单 4，审计第五节单 4：回放条件触发事件落地）──

    /**
     * 构造一条 `turn = null` 的兵力阈值条件事件战役；阈值走事件 value 整数字串承载，
     * 与活栈 TriggerEngine 的 strengthBelow 口径对齐，不另造平衡数值。
     */
    private fun conditionDirector(
        strength: Int,
        threshold: String?,
        action: EventAction = EventAction.SURRENDER,
    ): ReplayDirector {
        val piece = ArmyPiece("c1", "条件军", "a", 35.0, 112.0, strength, "regular",
            Morale.STEADY, Intent.ADVANCE)
        val campaign = Campaign(
            id = "cond-test", title = "阈值条件", era = "", context = "",
            rounds = 10,
            sides = listOf(
                BattleSide("a", "甲", SideRole.OWN),
                BattleSide("b", "乙", SideRole.ENEMY),
            ),
            armies = listOf(piece),
            phases = emptyList(),
            events = listOf(
                BattleEvent(turn = null, targetId = "c1", action = action,
                    value = threshold, reason = "兵力跌破阈值"),
            ),
            dailyLi = 50,
        )
        return director(campaign = campaign).first
    }

    @Test
    fun `阈值条件：兵力高于或等于阈值不触发`() {
        val above = conditionDirector(strength = 10, threshold = "5")
        above.update(0)
        var piece = above.armies().first { it.id == "c1" }
        assertEquals("兵力高于阈值不得点燃", Morale.STEADY, piece.morale)
        assertTrue("未触发不应产生告警", above.warnings.isEmpty())

        // 严格低于语义：兵力等于阈值同样不触发（对齐活栈 strength >= 阈值即不命中）。
        val equal = conditionDirector(strength = 5, threshold = "5")
        equal.update(0)
        piece = equal.armies().first { it.id == "c1" }
        assertEquals("兵力等于阈值不属于跌破，不得点燃", Morale.STEADY, piece.morale)
        assertTrue(equal.warnings.isEmpty())
    }

    @Test
    fun `阈值条件：兵力跌破阈值当回合触发`() {
        val director = conditionDirector(strength = 4, threshold = "5")
        director.update(0)
        val piece = director.armies().first { it.id == "c1" }
        assertEquals("跌破阈值当回合即点燃投降动作", Morale.ROUT, piece.morale)
        assertTrue(piece.isRout)
        assertTrue("触发落地不应产生告警", director.warnings.isEmpty())
    }

    @Test
    fun `阈值条件：已触发不重复结算`() {
        val director = conditionDirector(strength = 4, threshold = "5", action = EventAction.CAPTURE)
        director.update(0)
        director.update(0)
        val piece = director.armies().first { it.id == "c1" }
        assertTrue("条件点燃后被俘位落地", piece.surrendered)
        assertTrue("被俘未死，alive 仍为 true", piece.alive)
        assertTrue("重复帧不得二次结算告警", director.warnings.isEmpty())
    }

    @Test
    fun `阈值条件：字段缺失或非法回落兜底不崩不误触发`() {
        val missing = conditionDirector(strength = 10, threshold = null)
        missing.update(0)
        var piece = missing.armies().first { it.id == "c1" }
        assertEquals("缺阈值不得误触发", Morale.STEADY, piece.morale)
        assertTrue(
            "缺失阈值应登记一条兜底告警：${missing.warnings}",
            missing.warnings.any { it.contains("兵力阈值") && it.contains("value=null") },
        )

        val illegal = conditionDirector(strength = 10, threshold = "below")
        illegal.update(0)
        illegal.update(0)
        piece = illegal.armies().first { it.id == "c1" }
        assertEquals("非法阈值不得误触发", Morale.STEADY, piece.morale)
        assertEquals("非法阈值告警每事件只记一次，不得逐帧刷屏", 1, illegal.warnings.size)
    }

    // ── GOTY 单 15：回放消费者尊重出局 / 被俘状态（GOTY-04 状态位接通到配对与胜方反推）──

    /**
     * 构造两侧战役导演：a = OWN，b = ENEMY，无阶段 / 无事件，供配对过滤与胜方反推断言。
     */
    private fun twoSideDirector(armies: List<ArmyPiece>): ReplayDirector {
        val campaign = Campaign(
            id = "alive-test", title = "出局被俘口径", era = "", context = "",
            rounds = 10,
            sides = listOf(
                BattleSide("a", "甲", SideRole.OWN),
                BattleSide("b", "乙", SideRole.ENEMY),
            ),
            armies = armies,
            phases = emptyList(), events = emptyList(), dailyLi = 50,
        )
        return director(campaign = campaign).first
    }

    @Test
    fun `出局与被俘棋子不参与新交战配对`() {
        val director = twoSideDirector(
            listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                // 失守出局：残兵仍在，但不得再作为交战对象配对。
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 8, "regular",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
                // 被俘收编：未死但已脱离本方战斗序列，同样不进入配对池。
                ArmyPiece("b2", "乙二", "b", 35.008, 112.008, 7, "regular",
                    Morale.STEADY, Intent.ADVANCE, surrendered = true),
            ),
        )

        director.update(0)
        assertTrue("出局 / 被俘棋子贴近活棋也不得触发交战：${director.clashes}",
            director.clashes.isEmpty())
    }

    @Test
    fun `出局与被俘棋子不计入存活战力，另一侧反推判胜`() {
        // 侧 b 仅剩失守残兵 + 被俘棋子，侧 a 尚有活棋；反推胜方必须为 a。
        val director = twoSideDirector(
            listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 8, "regular",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
                ArmyPiece("b2", "乙二", "b", 35.008, 112.008, 7, "regular",
                    Morale.STEADY, Intent.ADVANCE, surrendered = true),
            ),
        )
        assertEquals("出局 / 被俘不计存活战力，仅剩 a 在阵，应反推 a 胜",
            "a", director.resolveVictorSideId())

        // 边界：被俘棋子 alive 仍为 true、有兵、士气未溃散；旧口径会误把它算作 b 方战力，
        // 导致双方都有存活战力而落兜底；新口径同样排除被俘单位。
        val capturedOnly = twoSideDirector(
            listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 7, "regular",
                    Morale.STEADY, Intent.ADVANCE, surrendered = true),
            ),
        )
        assertEquals("被俘单方不构成本方存活战力，应反推 a 胜",
            "a", capturedOnly.resolveVictorSideId())
    }

    @Test
    fun `全存活棋子配对与胜方反推回归既有口径`() {
        val director = twoSideDirector(
            listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 8, "regular",
                    Morale.HIGH, Intent.ADVANCE),
            ),
        )

        director.update(0)
        assertEquals("两侧全存活时交战配对仍照常触发", 1, director.clashes.size)
        // 两侧都有存活战力时运行态反推不命中（size=2），回落确定性兜底 OWN 视角阵营。
        assertEquals("全存活回归：胜方回落兜底 OWN 侧", "a", director.resolveVictorSideId())
    }

    // ── GOTY 单 20：事件反推胜方尊重存活 / 被俘状态（收口 GOTY-15 观察项 O1）──

    /**
     * 构造两侧战役导演并点燃第 1 回合事件：a = OWN，b = ENEMY，供事件反推胜方口径断言。
     * 先 seek 到回合 1 再 update，投降 / 溃散等状态位按派发层落地后再交给胜方解析读取。
     */
    private fun eventVictorDirector(armies: List<ArmyPiece>, events: List<BattleEvent>): ReplayDirector {
        val campaign = Campaign(
            id = "victor-event-test", title = "事件反推胜方", era = "", context = "",
            rounds = 10,
            sides = listOf(
                BattleSide("a", "甲", SideRole.OWN),
                BattleSide("b", "乙", SideRole.ENEMY),
            ),
            armies = armies,
            phases = emptyList(), events = events, dailyLi = 50,
        )
        val director = director(campaign = campaign).first
        director.seek(1.0)
        director.update(0)
        return director
    }

    @Test
    fun `投降事件不得把已全灭一侧反推为胜方`() {
        // 侧 a 尚有活棋，侧 b 已全歼（出局 + 兵力清零）；投降事件点名 a 为败方。
        // 旧口径事件反推会把非败方 b 判为胜方——即把全灭一侧反推为胜方；新口径候选胜方
        // 须仍握有存活战力，b 不在存活侧集合内，回落兜底 OWN 侧 a，绝不返回 b。
        val director = eventVictorDirector(
            armies = listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 0, "regular",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
            ),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SURRENDER, reason = "甲方投降"),
            ),
        )
        val victor = director.resolveVictorSideId()
        assertNotEquals("已全灭的 b 侧不得被事件反推为胜方", "b", victor)
        assertEquals("投降方 a 溃散后双方均无存活战力，回落确定性兜底 OWN 侧", "a", victor)
    }

    @Test
    fun `事件反推：候选胜方仍有存活战力时照旧采信事件方`() {
        // 侧 a 活棋在阵；侧 b 一部投降溃散、另一部仍在阵。两侧都有存活战力，事件点名 b 为败方，
        // 候选 a 在存活侧集合内，事件反推照旧返回 a，不被存活过滤误伤（回归 GOTY-15 既有口径）。
        val director = eventVictorDirector(
            armies = listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 10, "elite",
                    Morale.HIGH, Intent.ADVANCE),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 8, "regular",
                    Morale.STEADY, Intent.ADVANCE),
                ArmyPiece("b2", "乙二", "b", 35.008, 112.008, 6, "regular",
                    Morale.HIGH, Intent.ADVANCE),
            ),
            events = listOf(
                BattleEvent(turn = 1, targetId = "b1", action = EventAction.SURRENDER, reason = "乙一投降"),
            ),
        )
        assertEquals("候选胜方 a 仍有存活战力，事件反推应判 a 胜", "a", director.resolveVictorSideId())
    }

    @Test
    fun `双方全灭与无事件混合边界：不崩且给确定性兜底结果`() {
        // 混合边界一：两侧全部全歼（出局 + 兵力清零），另有投降事件点名 a；存活侧集合为空，
        // 事件反推无候选，回落兜底，不抛异常、不返回 null。
        val wiped = eventVictorDirector(
            armies = listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 0, "elite",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 0, "regular",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
            ),
            events = listOf(
                BattleEvent(turn = 1, targetId = "a1", action = EventAction.SURRENDER, reason = "甲方投降"),
            ),
        )
        val wipedVictor = wiped.resolveVictorSideId()
        assertNotNull("全灭混合边界不得返回 null", wipedVictor)
        assertEquals("全灭双方回落确定性兜底 OWN 侧", "a", wipedVictor)

        // 混合边界二：两侧全灭且无事件；存活侧为空、事件反推落空，同样回落兜底不崩。
        val silent = eventVictorDirector(
            armies = listOf(
                ArmyPiece("a1", "甲一", "a", 35.000, 112.000, 0, "elite",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
                ArmyPiece("b1", "乙一", "b", 35.005, 112.005, 0, "regular",
                    Morale.STEADY, Intent.ADVANCE, alive = false),
            ),
            events = emptyList(),
        )
        assertEquals("无事件全灭边界同样回落兜底 OWN 侧", "a", silent.resolveVictorSideId())
    }

    private class MutableLongClock(var value: Long) {
        fun get(): Long = value
        fun set(v: Long) { value = v }
    }
}
