package io.legado.app.ui.map.crossing.shell

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxDebounce
import io.legado.app.ui.map.crossing.engine.FeedbackCues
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
 * P2-12 [CuePlaybackPlan] 纯 JVM 单测（不引 Compose / Android）。
 *
 * 把守口径：
 * - 两快照 cue 列表逐条映射，刻意静音的 null 键不进可播序列；
 * - 同一事件连发沿用既有 [SfxDebounce] 去抖丢弃口径（不手写第二套时间窗）；
 * - 终局 VICTORY / DEFEAT 各落一条固定映射；投降 / 归建等贴不上语义保持静音。
 */
class CuePlaybackPlanTest {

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

    private fun snap(turn: Int, corps: List<CorpsView>, status: BattleStatus = BattleStatus.ONGOING) =
        TurnSnapshot(
            turn = turn,
            elapsedDays = turn,
            status = status,
            winnerSide = null,
            corps = corps,
            events = emptyList(),
        )

    @Test
    fun `两快照 cue 逐条映射 静音键不进可播序列`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, morale = Morale.HIGH, exposed = false)))
        val current = snap(4, listOf(view(id = "a", strength = 2.0, morale = Morale.WAVERING, exposed = true)))

        val cues = FeedbackCues.cues(prev, current)
        val planned = CuePlaybackPlan.plan(cues)

        // 士气降档刻意静音：计划条目保留，键为 null；兵力损失 → 墨爆，暴露接敌 → 交战大鼓。
        val moraleDrop = planned.single { it.cue.kind == FeedbackCues.CueKind.MORALE_DROP }
        assertNull(moraleDrop.key)
        assertEquals(
            listOf(SfxAssetKeys.SFX_BUBBLE_INK, SfxAssetKeys.SFX_BATTLE_CLASH),
            CuePlaybackPlan.keys(cues),
        )
    }

    @Test
    fun `连发同键经既有去抖丢弃 超出间隔放行`() {
        val clock = object : () -> Long {
            var now: Long = 0L
            override fun invoke(): Long = now
        }
        // 复用既有 SfxDebounce 实例口径；计划层只产出键，闸门 / 去抖不在本层另造。
        val debounce = SfxDebounce(nowMsSupplier = clock)
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, exposed = false)))
        val current = snap(4, listOf(view(id = "a", strength = 2.0, exposed = true)))
        val keys = CuePlaybackPlan.keys(FeedbackCues.cues(prev, current))
        assertTrue(keys.isNotEmpty())

        // 首轮回放全部放行；同一键 30ms 内重复触发丢弃，61ms 后再放行。
        keys.forEach { assertTrue(debounce.shouldAllow(it)) }
        clock.now = 30L
        keys.forEach { key ->
            assertFalse("间隔内重复丢弃: $key", debounce.shouldAllow(key))
        }
        clock.now = 61L
        keys.forEach { assertTrue("超出间隔放行: $it", debounce.shouldAllow(it)) }
    }

    @Test
    fun `终局胜利落 success 终局败落 error`() {
        assertEquals(SfxAssetKeys.SFX_SUCCESS, CuePlaybackPlan.terminalKey(snap(9, emptyList(), BattleStatus.VICTORY)))
        assertEquals(SfxAssetKeys.SFX_ERROR, CuePlaybackPlan.terminalKey(snap(9, emptyList(), BattleStatus.DEFEAT)))
        assertNull(CuePlaybackPlan.terminalKey(snap(9, emptyList(), BattleStatus.ONGOING)))
        assertNull(CuePlaybackPlan.terminalKey(snap(9, emptyList(), BattleStatus.DRAW)))
        assertNull(CuePlaybackPlan.terminalKey(null))
    }

    @Test
    fun `投降归建与溃散 cue 映射取舍固定`() {
        val prev = snap(3, listOf(view(id = "a", strength = 5.0, alive = true, surrendered = false)))
        val current = snap(
            4,
            listOf(
                view(id = "a", strength = 5.0, alive = false, surrendered = true),
                view(id = "b", strength = 3.0, alive = true),
            ),
        )

        val planned = CuePlaybackPlan.plan(FeedbackCues.cues(prev, current))
        val surrendered = planned.single { it.cue.kind == FeedbackCues.CueKind.SURRENDERED }
        val appeared = planned.single { it.cue.kind == FeedbackCues.CueKind.CORPS_APPEARED }
        val routed = planned.single { it.cue.kind == FeedbackCues.CueKind.ROUTED }

        assertNull(surrendered.key)
        assertNull(appeared.key)
        assertEquals(SfxAssetKeys.SFX_BUBBLE_INK, routed.key)
        assertEquals(listOf(SfxAssetKeys.SFX_BUBBLE_INK), CuePlaybackPlan.keys(planned.map { it.cue }))
    }
}
