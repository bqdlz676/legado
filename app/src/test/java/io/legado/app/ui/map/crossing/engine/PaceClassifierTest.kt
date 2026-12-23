package io.legado.app.ui.map.crossing.engine

import io.legado.app.help.audio.bgm.BgmPhase
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 节奏阶段裁决单测（规格 M7 验收条文，沙盘推演-GOTY标杆设计-20261218.md:196-199）。
 * 纯 JVM：不接控制器、不接音频池，只对 [PaceClassifier] 的快照 → 阶段分流逐条断言。
 */
class PaceClassifierTest {

    @Test
    fun `回合0且无遭遇判 DEPLOY`() {
        val snapshot = snapshot(
            turn = 0,
            status = BattleStatus.ONGOING,
            events = emptyList(),
            corps = listOf(corpsView(route = emptyList())),
        )
        assertEquals(BgmPhase.DEPLOY, PaceClassifier.classify(snapshot, "A", null))
    }

    @Test
    fun `有行军无遭遇判 MARCH`() {
        val snapshot = snapshot(
            turn = 1,
            status = BattleStatus.ONGOING,
            events = emptyList(),
            corps = listOf(corpsView(route = listOf(Geo(30.0, 120.0)))),
        )
        assertEquals(BgmPhase.MARCH, PaceClassifier.classify(snapshot, "A", BgmPhase.DEPLOY))
    }

    @Test
    fun `有交战判 CLASH`() {
        val snapshot = snapshot(
            turn = 1,
            status = BattleStatus.ONGOING,
            events = listOf(
                EventEntry(EventAttribution.NEUTRAL, "遭遇战：甲军 对 乙军（伏击=false，高地=false）"),
            ),
            corps = listOf(corpsView(route = emptyList())),
        )
        assertEquals(BgmPhase.CLASH, PaceClassifier.classify(snapshot, "A", BgmPhase.MARCH))
    }

    @Test
    fun `终局胜方与己方一致判 POST_WIN 不一致判 POST_LOSE`() {
        val win = snapshot(
            turn = 5,
            status = BattleStatus.VICTORY,
            winnerSide = "A",
            events = emptyList(),
            corps = emptyList(),
        )
        assertEquals(BgmPhase.POST_WIN, PaceClassifier.classify(win, "A", BgmPhase.CLASH))

        val lose = win.copy(winnerSide = "B")
        assertEquals(BgmPhase.POST_LOSE, PaceClassifier.classify(lose, "A", BgmPhase.CLASH))
    }

    @Test
    fun `战后轨之后的定格第二读判 FINALE`() {
        val finished = snapshot(
            turn = 5,
            status = BattleStatus.VICTORY,
            winnerSide = "A",
            events = emptyList(),
            corps = emptyList(),
        )
        assertEquals(BgmPhase.FINALE, PaceClassifier.classify(finished, "A", BgmPhase.POST_WIN))
        assertEquals(BgmPhase.FINALE, PaceClassifier.classify(finished, "A", BgmPhase.POST_LOSE))
    }

    @Test
    fun `空快照与缺胜负字段回落 MARCH 不抛`() {
        assertEquals(BgmPhase.MARCH, PaceClassifier.classify(null, "A", null))

        val finishedNoWinner = snapshot(
            turn = 5,
            status = BattleStatus.DRAW,
            winnerSide = null,
            events = emptyList(),
            corps = emptyList(),
        )
        assertEquals(BgmPhase.MARCH, PaceClassifier.classify(finishedNoWinner, "A", null))
    }

    @Test
    fun `同一快照重复裁决结果确定相等`() {
        val snapshot = snapshot(
            turn = 2,
            status = BattleStatus.ONGOING,
            events = listOf(EventEntry(EventAttribution.NEUTRAL, "遭遇战：甲军 对 乙军")),
            corps = listOf(corpsView(route = listOf(Geo(30.0, 120.0)))),
        )
        val first = PaceClassifier.classify(snapshot, "A", BgmPhase.MARCH)
        val second = PaceClassifier.classify(snapshot, "A", BgmPhase.MARCH)
        assertEquals(first, second)
        assertSame(first, second)
    }

    private fun snapshot(
        turn: Int,
        status: BattleStatus,
        winnerSide: String? = null,
        events: List<EventEntry>,
        corps: List<CorpsView>,
    ): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winnerSide,
        corps = corps,
        events = events,
    )

    private fun corpsView(route: List<Geo>): CorpsView = CorpsView(
        id = "c1",
        name = "甲军",
        sideId = "A",
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 100.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = null,
        lat = 30.0,
        lng = 120.0,
        targetLat = null,
        targetLng = null,
        alive = true,
        surrendered = false,
        route = route,
    )
}
