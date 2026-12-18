package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.DiffField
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
 * M2 史实对照分支线比较器单测（纯 JVM）。
 * 把守：同回合无差异判一致；兵力 / 存亡差异落入对应 [DiffField]；基线缺失静默降级、不臆造史载；
 * 基线短于玩家线时缺侧回合出「未推进」占位；同一输入两次比较结果相等（确定性）。
 */
class HistoryComparerTest {

    private fun view(
        id: String = "army-1",
        strength: Double = 5.0,
        morale: Morale = Morale.STEADY,
        alive: Boolean = true,
        surrendered: Boolean = false,
    ): CorpsView = CorpsView(
        id = id,
        name = id,
        sideId = "A",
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
    )

    private fun snap(turn: Int, corps: List<CorpsView>): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = BattleStatus.ONGOING,
        winnerSide = null,
        corps = corps,
        events = emptyList(),
    )

    /** ① 两线同回合无差异时，[TurnDiff.turnIdentical] 为真。 */
    @Test
    fun `同回合无差异 turnIdentical 为真`() {
        val player = listOf(snap(1, listOf(view())))
        val baseline = listOf(snap(1, listOf(view())))

        val diffs = HistoryComparer.compare(player, baseline)

        assertEquals(1, diffs.size)
        assertFalse(diffs.first().missingSide)
        assertTrue(diffs.first().turnIdentical)
    }

    /** ② 兵力 / 存亡差异落入对应 [DiffField]，且整回合不算一致。 */
    @Test
    fun `兵力与存亡差异落入对应 DiffField`() {
        // 同一支军队：玩家线兵力 5.0、在阵；基线线兵力 3.0、溃散出局。
        val player = listOf(snap(1, listOf(view(strength = 5.0, alive = true))))
        val baseline = listOf(snap(1, listOf(view(strength = 3.0, alive = false))))

        val diffs = HistoryComparer.compare(player, baseline)

        assertEquals(1, diffs.size)
        val corpsDiff = diffs.first().corps.single()
        assertTrue(DiffField.STRENGTH in corpsDiff.fields)
        assertTrue(DiffField.STATUS in corpsDiff.fields)
        assertFalse(diffs.first().turnIdentical)
    }

    /** ③ 基线缺失（null / 空表）时不抛异常，返回空对比，不臆造史载快照。 */
    @Test
    fun `基线缺失不抛也不臆造史载`() {
        val player = listOf(snap(1, listOf(view())))

        assertTrue(HistoryComparer.compare(player, null).isEmpty())
        assertTrue(HistoryComparer.compare(player, emptyList()).isEmpty())
        assertTrue(HistoryComparer.compare(null, null).isEmpty())
        assertTrue(HistoryComparer.compare(emptyList(), emptyList()).isEmpty())
    }

    /** ④ 基线回合数少于玩家线时，缺侧回合沿用 missingSide 口径出「未推进」占位。 */
    @Test
    fun `基线回合数少于玩家线时缺侧回合出未推进占位`() {
        val player = listOf(snap(1, listOf(view())), snap(2, listOf(view())))
        val baseline = listOf(snap(1, listOf(view())))

        val diffs = HistoryComparer.compare(player, baseline)

        assertEquals(2, diffs.size)
        // 第一回合两侧齐。
        assertFalse(diffs[0].missingSide)
        // 第二回合基线未推进：缺侧占位，不算一致；基线侧快照为 null（不伪造史载）。
        assertTrue(diffs[1].missingSide)
        assertNull(diffs[1].right)
        assertFalse(diffs[1].turnIdentical)
    }

    /** ⑤ 确定性：同一快照序列两次比较结果逐项相等（纯函数、无时钟无随机）。 */
    @Test
    fun `同输入两次比较结果相等 确定性`() {
        val player = listOf(snap(1, listOf(view(strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(strength = 4.0, alive = false))))

        assertEquals(HistoryComparer.compare(player, baseline), HistoryComparer.compare(player, baseline))
    }
}
