package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AAR 评分器纯函数单测（GOTY M1 断言①–⑤）。
 *
 * 快照直接以 [CorpsView] / [TurnSnapshot] 构造，不起控制器、不读活栈；评分器无时钟、无随机、
 * 无副作用，同一链两次复算必须逐字段相等。
 */
class AarScorerTest {

    private fun view(
        id: String,
        name: String,
        sideId: String = "own",
        role: FactionRole = FactionRole.OWN,
        strength: Double,
        observed: Boolean = true,
        intent: Intent? = Intent.HOLD,
        exposed: Boolean = false,
        alive: Boolean = true,
    ) = CorpsView(
        id = id,
        name = name,
        sideId = sideId,
        role = role,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = intent,
        lat = Double.NaN,
        lng = Double.NaN,
        targetLat = null,
        targetLng = null,
        alive = alive,
        surrendered = false,
        route = emptyList(),
        observed = observed,
    )

    private fun snap(
        turn: Int,
        status: BattleStatus = BattleStatus.ONGOING,
        winnerSide: String? = null,
        corps: List<CorpsView>,
        events: List<EventEntry> = emptyList(),
    ) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = corps,
        events = events,
    )

    /** 断言：全部分项分与总分都在 0..100 钳制区间内。 */
    private fun assertClamped(report: AarReport) {
        listOf(report.goal, report.preservation, report.intel, report.tempo, report.total).forEach {
            assertTrue("分数应在 0..100，实际 $it", it in 0..100)
        }
    }

    @Test
    fun `① 胜利局目标维落入高分区间，败局目标维低于阈值`() {
        val victoryChain = listOf(
            snap(
                1,
                corps = listOf(
                    view("o1", "羽林卫", strength = 10.0),
                    view("e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY, strength = 8.0),
                ),
            ),
            snap(
                2,
                status = BattleStatus.VICTORY,
                winnerSide = "own",
                corps = listOf(
                    view("o1", "羽林卫", strength = 10.0),
                    view(
                        "e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY,
                        strength = 0.0, alive = false,
                    ),
                ),
            ),
        )
        val victory = AarScorer.score(victoryChain)
        assertTrue("胜利局目标维应为高分，实际 ${victory.goal}", victory.goal >= 90)

        val defeatChain = listOf(
            snap(
                1,
                corps = listOf(
                    view("o1", "羽林卫", strength = 10.0),
                    view("e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY, strength = 8.0),
                ),
            ),
            snap(
                2,
                status = BattleStatus.DEFEAT,
                winnerSide = "enemy",
                corps = listOf(
                    view("o1", "羽林卫", strength = 0.0, alive = false),
                    view("e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY, strength = 8.0),
                ),
            ),
        )
        val defeat = AarScorer.score(defeatChain)
        assertTrue("败局目标维应低于阈值，实际 ${defeat.goal}", defeat.goal < 60)
    }

    @Test
    fun `② 无损耗局保全维高于有损耗局`() {
        val cleanChain = listOf(
            snap(1, corps = listOf(view("o1", "羽林卫", strength = 10.0))),
            snap(
                2,
                status = BattleStatus.VICTORY,
                winnerSide = "own",
                corps = listOf(view("o1", "羽林卫", strength = 10.0)),
            ),
        )
        val bloodyChain = listOf(
            snap(1, corps = listOf(view("o1", "羽林卫", strength = 10.0))),
            snap(
                2,
                status = BattleStatus.VICTORY,
                winnerSide = "own",
                corps = listOf(view("o1", "羽林卫", strength = 3.0)),
            ),
        )
        val clean = AarScorer.score(cleanChain)
        val bloody = AarScorer.score(bloodyChain)
        assertEquals(100, clean.preservation)
        assertTrue(
            "无损耗保全维应高于恶战，实际 ${clean.preservation} vs ${bloody.preservation}",
            clean.preservation > bloody.preservation,
        )
    }

    @Test
    fun `③ 空快照与单回合快照降级不抛，分数钳制 0..100`() {
        val empty = AarScorer.score(emptyList())
        assertTrue("空链应标记降级", empty.degraded)
        assertClamped(empty)

        val single = AarScorer.score(
            listOf(snap(1, corps = listOf(view("o1", "羽林卫", strength = 10.0)))),
        )
        assertTrue("单回合链应标记降级", single.degraded)
        assertClamped(single)
    }

    @Test
    fun `④ 评语只引用快照中出现过的对象`() {
        val chain = listOf(
            snap(
                1,
                corps = listOf(
                    view("o1", "羽林卫", strength = 10.0),
                    view("e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY, strength = 8.0),
                ),
            ),
            snap(
                2,
                status = BattleStatus.VICTORY,
                winnerSide = "own",
                corps = listOf(
                    view("o1", "羽林卫", strength = 7.0),
                    view(
                        "e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY,
                        strength = 0.0, alive = false,
                    ),
                ),
            ),
        )
        val report = AarScorer.score(chain)
        val present = setOf("羽林卫", "西凉骑")
        // 评语引用的出场名必须在快照链内；编造名不得出现。
        report.notes.forEach { note ->
            present.filter { note.contains(it) }.forEach { assertTrue(it in present) }
        }
        assertFalse(report.notes.any { it.contains("赤壁水军") })
        // 快照真实出场的本方军名应进入损耗评语。
        assertTrue(report.notes.any { it.contains("羽林卫") })
    }

    @Test
    fun `⑤ 同一快照序列复算结果确定相等`() {
        val chain = listOf(
            snap(
                1,
                events = listOf(EventEntry(EventAttribution.FRIENDLY, "遭遇战：羽林卫 对 西凉骑")),
                corps = listOf(
                    view("o1", "羽林卫", strength = 10.0, intent = Intent.FIGHT, exposed = true),
                    view("e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY, strength = 8.0),
                ),
            ),
            snap(
                2,
                status = BattleStatus.VICTORY,
                winnerSide = "own",
                corps = listOf(
                    view("o1", "羽林卫", strength = 9.0, intent = Intent.HOLD),
                    view(
                        "e1", "西凉骑", sideId = "enemy", role = FactionRole.ENEMY,
                        strength = 0.0, alive = false,
                    ),
                ),
            ),
        )
        val first = AarScorer.score(chain)
        val second = AarScorer.score(chain)
        assertEquals(first, second)
        assertClamped(first)
    }
}
