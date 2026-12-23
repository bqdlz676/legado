package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-25 反馈提示纯函数单测：确定性、兵力损失、士气升降、空快照、边界缺编、入参不被改写。
 */
class FeedbackCuesTest {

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
    fun `同输入两次输出逐字相等（确定性）`() {
        val prev = snap(3, listOf(view(strength = 5.0, morale = Morale.HIGH)))
        val cur = snap(4, listOf(view(strength = 2.0, morale = Morale.WAVERING, exposed = true)))
        assertEquals(FeedbackCues.cues(prev, cur), FeedbackCues.cues(prev, cur))
    }

    @Test
    fun `兵力大幅下降产生提示且数字与夹具一致`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0)))
        val cur = snap(4, listOf(view(id = "a", strength = 2.0)))
        val cues = FeedbackCues.cues(prev, cur)
        val lossCue = cues.single { it.kind == FeedbackCues.CueKind.STRENGTH_LOSS }
        assertEquals(5.0, lossCue.strengthFrom!!, 0.0)
        assertEquals(2.0, lossCue.strengthTo!!, 0.0)
        assertEquals(3.0, lossCue.loss!!, 0.0)
        // 3/5 = 0.60 ≥ 0.30，损失分级 HIGH
        assertEquals(FeedbackCues.CueSeverity.HIGH, lossCue.severity)
    }

    @Test
    fun `士气降档出提示；升档不产生降档提示`() {
        val dropPrev = snap(3, listOf(view(morale = Morale.HIGH)))
        val dropCur = snap(4, listOf(view(morale = Morale.WAVERING)))
        val dropCues = FeedbackCues.cues(dropPrev, dropCur)
        assertTrue(dropCues.any { it.kind == FeedbackCues.CueKind.MORALE_DROP })
        val drop = dropCues.first { it.kind == FeedbackCues.CueKind.MORALE_DROP }
        assertEquals(Morale.HIGH, drop.moraleFrom)
        assertEquals(Morale.WAVERING, drop.moraleTo)

        val risePrev = snap(3, listOf(view(morale = Morale.WAVERING)))
        val riseCur = snap(4, listOf(view(morale = Morale.STEADY)))
        val riseCues = FeedbackCues.cues(risePrev, riseCur)
        assertFalse(riseCues.any { it.kind == FeedbackCues.CueKind.MORALE_DROP })
    }

    @Test
    fun `无变化与同快照返回空列表`() {
        val v = listOf(view(strength = 5.0, morale = Morale.STEADY))
        assertEquals(
            emptyList<FeedbackCues.FeedbackCue>(),
            FeedbackCues.cues(snap(3, v), snap(4, v.map { it.copy() })),
        )
        assertEquals(
            emptyList<FeedbackCues.FeedbackCue>(),
            FeedbackCues.cues(snap(3, v), snap(3, v)),
        )
    }

    @Test
    fun `空快照缺编与阵亡棋子边界不抛`() {
        val emptyPrev = snap(3, emptyList())
        val withOne = snap(4, listOf(view(id = "a", strength = 4.0)))
        assertTrue(FeedbackCues.cues(emptyPrev, withOne).any { it.kind == FeedbackCues.CueKind.CORPS_APPEARED })
        assertTrue(FeedbackCues.cues(withOne, emptyPrev).any { it.kind == FeedbackCues.CueKind.CORPS_LOST_IN_ORDER })

        val deadPrev = snap(3, listOf(view(id = "d", alive = false, strength = 0.0)))
        val deadCur = snap(4, listOf(view(id = "d", alive = false, strength = 0.0)))
        assertTrue(FeedbackCues.cues(deadPrev, deadCur).isEmpty())

        assertNull(FeedbackCues.cues(null, withOne).firstOrNull())
        assertTrue(FeedbackCues.cues(null, null).isEmpty())
    }

    @Test
    fun `调用不改输入快照`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, morale = Morale.HIGH, exposed = false)))
        val cur = snap(4, listOf(view(id = "a", strength = 2.0, morale = Morale.WAVERING, exposed = true)))
        val prevBefore = prev.corps.first().copy()
        val curBefore = cur.corps.first().copy()
        FeedbackCues.cues(prev, cur)
        assertEquals(prevBefore, prev.corps.first())
        assertEquals(curBefore, cur.corps.first())
        assertEquals(5.0, prev.corps.first().strength, 0.0)
        assertEquals(Morale.HIGH, prev.corps.first().morale)
    }
}
