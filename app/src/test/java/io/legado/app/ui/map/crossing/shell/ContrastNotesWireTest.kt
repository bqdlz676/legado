package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.HistoryContrastNote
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
 * P3-15 史实对照注记壳层纯函数单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守：两线非空时差异条目等长、注记按回合顺序对齐；一致回合不出行；基线 null / 空表走缺失单句且
 * 差异为空；基线短于玩家线时缺侧回合出 missingSide 占位、不补造史载回合；注记原样带出实体名与两侧
 * 数值；有基线时不出现基线缺失提示句；装配不改写输入快照。对照与文案口径不在本层重复覆盖。
 */
class ContrastNotesWireTest {

    private fun view(
        id: String = "army-1",
        name: String = id,
        strength: Double = 5.0,
        morale: Morale = Morale.STEADY,
        alive: Boolean = true,
        surrendered: Boolean = false,
    ): CorpsView = CorpsView(
        id = id,
        name = name,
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

    private fun snap(
        turn: Int,
        corps: List<CorpsView>,
        winner: String? = null,
        status: BattleStatus = BattleStatus.ONGOING,
    ): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winner,
        corps = corps,
        events = emptyList(),
    )

    /** ① 两线非空：差异条目数与线长等长，注记按回合顺序逐行对齐（先第 1 回合、后第 2 回合）。 */
    @Test
    fun `两线非空 差异条目等长且注记按回合顺序对齐`() {
        val player = listOf(
            snap(1, listOf(view(name = "甲", strength = 5.0))),
            snap(2, listOf(view(name = "甲", strength = 5.0))),
        )
        val baseline = listOf(
            snap(1, listOf(view(name = "甲", strength = 3.0, alive = false))),
            snap(2, listOf(view(name = "甲", strength = 4.0))),
        )

        val result = ContrastNotesWire.assemble(player, baseline)

        assertFalse(result.baselineMissing)
        assertEquals(2, result.diffs.size)
        // 顺序对齐：注记 = 第 1 回合条目折行 + 第 2 回合条目折行，不串回合。
        val firstTurnNotes = HistoryContrastNote.notes(listOf(result.diffs[0]))
        val secondTurnNotes = HistoryContrastNote.notes(listOf(result.diffs[1]))
        assertEquals(firstTurnNotes + secondTurnNotes, result.notes)
        assertTrue(result.notes.isNotEmpty())
    }

    /** ② 两侧完全一致的回合：差异条目在，但不出任何注记行。 */
    @Test
    fun `两侧一致回合不出注记行`() {
        val player = listOf(snap(1, listOf(view())))
        val baseline = listOf(snap(1, listOf(view())))

        val result = ContrastNotesWire.assemble(player, baseline)

        assertEquals(1, result.diffs.size)
        assertTrue(result.diffs.first().turnIdentical)
        assertTrue(result.notes.isEmpty())
    }

    /** ③ 基线 null / 空表：差异为空，结果只走 baselineMissingNotes() 单句提示。 */
    @Test
    fun `基线 null 或空表 走缺失单句且差异为空`() {
        val player = listOf(snap(1, listOf(view())))

        val missingNull = ContrastNotesWire.assemble(player, null)
        val missingEmpty = ContrastNotesWire.assemble(player, emptyList())

        for (result in listOf(missingNull, missingEmpty)) {
            assertTrue(result.baselineMissing)
            assertTrue(result.diffs.isEmpty())
            assertEquals(HistoryContrastNote.baselineMissingNotes(), result.notes)
            assertEquals(1, result.notes.size)
            assertEquals(HistoryContrastNote.BASELINE_MISSING_NOTE, result.notes.first())
        }
    }

    /** ④ 基线短于玩家线：缺侧回合出 missingSide 占位，基线侧快照为 null，不补造史载回合。 */
    @Test
    fun `基线短于玩家线 缺侧回合占位不补造史载`() {
        val player = listOf(
            snap(1, listOf(view())),
            snap(2, listOf(view())),
        )
        val baseline = listOf(snap(1, listOf(view())))

        val result = ContrastNotesWire.assemble(player, baseline)

        assertEquals(2, result.diffs.size)
        assertFalse(result.diffs[0].missingSide)
        assertTrue(result.diffs[1].missingSide)
        assertNull(result.diffs[1].right)
        assertTrue(result.notes.any { it.contains("史载线未推进到本回合") })
    }

    /** ⑤ 注记行原样带出实体名与两侧数值，不替换成形容性刻度。 */
    @Test
    fun `注记行原样带出实体名与两侧数值`() {
        val player = listOf(snap(1, listOf(view(name = "甲", strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(name = "甲", strength = 3.0, alive = false))))

        val result = ContrastNotesWire.assemble(player, baseline)

        val line = result.notes.single { it.contains("甲") }
        assertTrue(line.contains("回合 1"))
        assertTrue(line.contains("5.0"))
        assertTrue(line.contains("3.0"))
    }

    /** ⑥ 有基线时：注记中不出现基线缺失提示句，标记位为 false。 */
    @Test
    fun `有基线时不出现基线缺失提示句`() {
        val player = listOf(snap(1, listOf(view(name = "甲", strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(name = "甲", strength = 3.0, alive = false))))

        val result = ContrastNotesWire.assemble(player, baseline)

        assertFalse(result.baselineMissing)
        assertTrue(result.notes.none { it == HistoryContrastNote.BASELINE_MISSING_NOTE })
    }

    /** ⑦ 装配只读：调用前后快照序列与军队视图逐项相等，不改写输入。 */
    @Test
    fun `装配不改写输入快照`() {
        val player = listOf(snap(1, listOf(view(name = "甲", strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(name = "甲", strength = 3.0))))
        val beforePlayer = player.toList()
        val beforeCorps = player.first().corps.toList()

        ContrastNotesWire.assemble(player, baseline)

        assertEquals(beforePlayer, player)
        assertEquals(beforeCorps, player.first().corps)
    }
}
