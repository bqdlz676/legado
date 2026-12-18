package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.AarNarrative
import io.legado.app.ui.map.crossing.engine.AarScorer
import io.legado.app.ui.map.crossing.engine.MarkKind
import io.legado.app.ui.map.crossing.engine.TimelineMark
import io.legado.app.ui.map.crossing.engine.TimelineMarks
import io.legado.app.ui.map.crossing.engine.VictoryProgress
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.PivotEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.model.VictoryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P1-7 战后结算卡展示态映射单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守：
 * ① 总分 / 星级 / 四维分项逐字段取自 [AarScorer]，叙述行逐字取自 [AarNarrative]，壳层不重算；
 * ② 时间轴打点逐条透传，终局条目折成中文短标（「终局：胜」）；
 * ③ 胜利进度投影在时有条件逐条映射（含复合子条）；缺失时条件列空表并标 projectionMissing；
 * ④ 空快照链降级不抛；百分比越界被钳制；星级条五格封顶；
 * ⑤ 同输入两次构建逐字段相等（确定性）。
 */
class SettlementViewTest {

    private fun corps(
        id: String,
        sideId: String,
        role: FactionRole,
        strength: Double,
        observed: Boolean = true,
        exposed: Boolean = false,
    ) = CorpsView(
        id = id,
        name = id,
        sideId = sideId,
        role = role,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = Morale.STEADY,
        lat = 28.0,
        lng = 105.0,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = emptyList(),
        observed = observed,
        exposed = exposed,
    )

    private fun snap(
        turn: Int,
        status: BattleStatus,
        winner: String?,
        corps: List<CorpsView>,
        pivots: List<PivotEntry> = emptyList(),
    ) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winner,
        corps = corps,
        events = emptyList(),
        pivots = pivots,
    )

    /** 三回合终局链：己方 100→95→88，敌方 80→70→20，末回合胜。 */
    private fun chain(): List<TurnSnapshot> = listOf(
        snap(0, BattleStatus.ONGOING, null, listOf(
            corps("o1", "A", FactionRole.OWN, 100.0),
            corps("e1", "B", FactionRole.ENEMY, 80.0),
        )),
        snap(1, BattleStatus.ONGOING, null, listOf(
            corps("o1", "A", FactionRole.OWN, 95.0),
            corps("e1", "B", FactionRole.ENEMY, 70.0),
        )),
        snap(2, BattleStatus.VICTORY, "A", listOf(
            corps("o1", "A", FactionRole.OWN, 88.0),
            corps("e1", "B", FactionRole.ENEMY, 20.0),
        )),
    )

    /** 同上，但第 1 回合带一条己方意图覆盖台账。 */
    private fun chainWithPivot(): List<TurnSnapshot> {
        val base = chain()
        val pivot = PivotEntry(
            turn = 1,
            corpsId = "o1",
            corpsName = "o1",
            fromIntent = Intent.HOLD,
            toIntent = Intent.ADVANCE,
        )
        return listOf(base[0], base[1].copy(pivots = listOf(pivot)), base[2])
    }

    @Test
    fun `终局链结算视图逐字段取自评分器与叙述器`() {
        val chain = chain()
        val view = buildSettlementView(chain, "A", null)
        val report = AarScorer.score(chain)

        assertEquals(report, view.report)
        assertEquals(report.total, view.total)
        assertEquals(report.stars, view.stars)
        assertEquals("胜", view.headline)
        assertFalse(view.degraded)
        assertEquals(AarNarrative.narrate(chain, "A").lines, view.narrativeLines)
        assertEquals(settlementStarsText(report.stars), view.starText)
        assertTrue("抬头应含终局档位", view.statusLine.contains("VICTORY"))
        assertTrue("抬头应含胜方", view.statusLine.contains("胜方 A"))
        assertTrue("抬头应含末回合", view.statusLine.contains("末回合 2"))
    }

    @Test
    fun `四维分项按枚举顺序一一对应`() {
        val view = buildSettlementView(chain(), "A", null)
        val report = view.report

        assertEquals(
            listOf("目标达成", "兵力保全", "节奏效率", "情报使用"),
            view.dimensions.map { it.label },
        )
        assertEquals(
            listOf(report.goal, report.preservation, report.tempo, report.intel),
            view.dimensions.map { it.score },
        )
    }

    @Test
    fun `时间轴打点逐条映射且终局条目出中文短标`() {
        val chain = chainWithPivot()
        val view = buildSettlementView(chain, "A", null)
        val engineMarks = TimelineMarks.fromSnapshots(chain)

        assertEquals(engineMarks.size, view.marks.size)
        assertEquals(2, view.marks.size)
        // 第 1 回合台账条：文案沿用引擎已掩码输出，不另行改写。
        assertEquals(1, view.marks[0].turn)
        assertFalse(view.marks[0].isResult)
        assertEquals(engineMarks[0].label, view.marks[0].label)
        // 第 2 回合终局条：枚举原名折中文短标。
        assertEquals(2, view.marks[1].turn)
        assertTrue(view.marks[1].isResult)
        assertEquals("终局：胜", view.marks[1].label)
    }

    @Test
    fun `终局打点文本对败平两种档位同口径`() {
        assertEquals("终局：败", settlementMarkLabel(TimelineMark(3, MarkKind.RESULT, "DEFEAT")))
        assertEquals("终局：平", settlementMarkLabel(TimelineMark(4, MarkKind.RESULT, "DRAW")))
    }

    @Test
    fun `投影缺失时条件列空表并标缺失`() {
        val view = buildSettlementView(chain(), "A", null)

        assertTrue(view.projectionMissing)
        assertTrue(view.conditions.isEmpty())
        assertEquals(0, view.overallPercent)
    }

    @Test
    fun `投影在时进度与条件逐条映射含复合子条`() {
        val projection = VictoryProgress.ProgressProjection(
            status = BattleStatus.VICTORY,
            winnerSide = "A",
            turn = 2,
            duration = 10,
            conditions = listOf(
                VictoryProgress.ConditionProgress(
                    type = VictoryType.COMPOUND,
                    met = true,
                    percent = 80,
                    detail = "组合条件（AND）：2 条子条件",
                    children = listOf(
                        VictoryProgress.ConditionProgress(VictoryType.CAPTURE, true, 100, "已占领 3/3 回合"),
                        VictoryProgress.ConditionProgress(VictoryType.ROUT, false, 50, "敌军溃散 1/2"),
                    ),
                ),
            ),
            overallPercent = 80,
        )

        val view = buildSettlementView(chain(), "A", projection)

        assertFalse(view.projectionMissing)
        assertEquals(80, view.overallPercent)
        assertEquals(1, view.conditions.size)
        val root = view.conditions[0]
        assertEquals("复合", root.label)
        assertTrue(root.met)
        assertEquals(80, root.percent)
        assertEquals("组合条件（AND）：2 条子条件", root.detail)
        assertEquals(listOf("占领", "击溃"), root.children.map { it.label })
        assertEquals(listOf(true, false), root.children.map { it.met })
        assertEquals(listOf(100, 50), root.children.map { it.percent })
        assertEquals(listOf("已占领 3/3 回合", "敌军溃散 1/2"), root.children.map { it.detail })
        assertTrue(root.children.all { it.children.isEmpty() })
    }

    @Test
    fun `越界百分比被钳制在零到一百`() {
        val projection = VictoryProgress.ProgressProjection(
            status = BattleStatus.ONGOING,
            winnerSide = null,
            turn = 1,
            duration = 8,
            conditions = listOf(
                VictoryProgress.ConditionProgress(VictoryType.CAPTURE, false, 250, "越界样例"),
            ),
            overallPercent = 120,
        )

        val view = buildSettlementView(chain(), "A", projection)

        assertEquals(100, view.conditions[0].percent)
        assertEquals(100, view.overallPercent)
    }

    @Test
    fun `空快照链降级不抛`() {
        val view = buildSettlementView(emptyList(), "A", null)

        assertTrue(view.degraded)
        assertEquals("未收束", view.headline)
        assertEquals(0, view.total)
        assertEquals(listOf("尚无回合快照。"), view.narrativeLines)
        assertTrue(view.marks.isEmpty())
        assertTrue(view.statusLine.contains("无终局记录"))
        assertTrue(view.projectionMissing)
    }

    @Test
    fun `星级条五格封顶且越界钳制`() {
        assertEquals("☆☆☆☆☆", settlementStarsText(-1))
        assertEquals("☆☆☆☆☆", settlementStarsText(0))
        assertEquals("★★★★☆", settlementStarsText(4))
        assertEquals("★★★★★", settlementStarsText(5))
        assertEquals("★★★★★", settlementStarsText(9))
    }

    @Test
    fun `终局标题五种输入各有短标`() {
        assertEquals("胜", settlementHeadline(BattleStatus.VICTORY))
        assertEquals("败", settlementHeadline(BattleStatus.DEFEAT))
        assertEquals("平", settlementHeadline(BattleStatus.DRAW))
        assertEquals("未终局", settlementHeadline(BattleStatus.ONGOING))
        assertEquals("未收束", settlementHeadline(null))
    }

    @Test
    fun `同输入两次构建逐字段相等`() {
        assertEquals(
            buildSettlementView(chain(), "A", null),
            buildSettlementView(chain(), "A", null),
        )
    }
}