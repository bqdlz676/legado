package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.FeedbackCues
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-33 接线单测：壳层推进点纯函数 [feedbackCuesForAdvance] 与 [FeedbackCues.cues] 口径一致。
 *
 * 纯 JVM，不启 Compose 运行时；锁定三类接线行为：
 * 推进一回合后 cue 列表非空且与直接调用逐字相等；首帧历史为空（prev 为 null）不抛、回落空列表；
 * 调用不改入参快照。壳层 Compose 状态（feedbackCues 留档 / 重置清空）不在本层覆盖。
 */
class FeedbackCuesWireTest {

    private fun view(
        id: String = "army-1",
        name: String = id,
        sideId: String = "A",
        strength: Double = 5.0,
        morale: Morale = Morale.STEADY,
        alive: Boolean = true,
        surrendered: Boolean = false,
        exposed: Boolean = false,
    ) = CorpsView(
        id = id,
        name = name,
        sideId = sideId,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = 0.0,
        morale = morale,
        intent = Intent.HOLD,
        lat = 28.35,
        lng = 105.85,
        targetLat = null,
        targetLng = null,
        alive = alive,
        surrendered = surrendered,
        route = emptyList(),
        exposed = exposed,
    )

    private fun snap(turn: Int, corps: List<CorpsView>) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = BattleStatus.ONGOING,
        winnerSide = null,
        corps = corps,
        events = emptyList(),
    )

    @Test
    fun `推进一回合后 cues 非空且与 FeedbackCues 直接调用结果一致`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, morale = Morale.HIGH)))
        val current = snap(4, listOf(view(id = "a", strength = 2.0, morale = Morale.WAVERING, exposed = true)))

        val wired = feedbackCuesForAdvance(listOf(prev), current)

        assertTrue(wired.isNotEmpty())
        assertEquals(FeedbackCues.cues(prev, current), wired)
    }

    @Test
    fun `首帧历史为空时 prev 为 null 不抛并回落空列表`() {
        val current = snap(1, listOf(view(id = "a", strength = 4.0)))

        val wired = feedbackCuesForAdvance(emptyList(), current)

        assertTrue(wired.isEmpty())
        assertEquals(emptyList<FeedbackCues.FeedbackCue>(), FeedbackCues.cues(null, current))
    }

    @Test
    fun `current 为 null 时回落空列表不抛`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0)))

        val wired = feedbackCuesForAdvance(listOf(prev), null)

        assertTrue(wired.isEmpty())
        assertEquals(emptyList<FeedbackCues.FeedbackCue>(), FeedbackCues.cues(prev, null))
    }

    @Test
    fun `接线调用不改输入快照`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, morale = Morale.HIGH, exposed = false)))
        val current = snap(4, listOf(view(id = "a", strength = 2.0, morale = Morale.WAVERING, exposed = true)))
        val prevBefore = prev.corps.first().copy()
        val currentBefore = current.corps.first().copy()

        feedbackCuesForAdvance(listOf(prev), current)

        assertEquals(prevBefore, prev.corps.first())
        assertEquals(currentBefore, current.corps.first())
        assertEquals(5.0, prev.corps.first().strength, 0.0)
        assertEquals(Morale.HIGH, prev.corps.first().morale)
    }
}
