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
 * M2 史实对照差异短句注释单测（纯 JVM）。
 * 把守：同输入两次逐字相等（确定性）；差异行保留真实回合号 / 实体名 / 原值刻度；
 * 空与 null 不抛；基线缺失入口不编造实体名；不改写输入；禁用措辞逐行不出现。
 */
class HistoryContrastNoteTest {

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
        events: List<EventEntry> = emptyList(),
        winner: String? = null,
        status: BattleStatus = BattleStatus.ONGOING,
    ): TurnSnapshot = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = status,
        winnerSide = winner,
        corps = corps,
        events = events,
    )

    /** ① 确定性：同一对比条目两次折行，结果逐字相等（纯函数、无时钟无随机）。 */
    @Test
    fun `同输入两次注释逐字相等 确定性`() {
        val player = listOf(snap(1, listOf(view(strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(strength = 3.0, alive = false))))
        val diffs = HistoryComparer.compare(player, baseline)

        assertEquals(HistoryContrastNote.notes(diffs), HistoryContrastNote.notes(diffs))
    }

    /** ② 每条军队差异行含原回合号、实体名与两侧原值刻度，数值不被改写。 */
    @Test
    fun `差异行保留回合号实体名与原值刻度`() {
        val player = listOf(snap(1, listOf(view(name = "关羽", strength = 5.0, alive = true))))
        val baseline = listOf(snap(1, listOf(view(name = "关羽", strength = 3.0, alive = false))))
        val diffs = HistoryComparer.compare(player, baseline)

        val lines = HistoryContrastNote.notes(diffs)

        assertTrue(lines.isNotEmpty())
        val corpsLine = lines.single { it.contains("关羽") }
        assertTrue(corpsLine.contains("回合 1"))
        assertTrue(corpsLine.contains("5.0"))
        assertTrue(corpsLine.contains("3.0"))
    }

    /** ③ 空表与 null 入参不抛异常，返回空列表。 */
    @Test
    fun `空与 null 入参不抛且为空`() {
        assertTrue(HistoryContrastNote.notes(null).isEmpty())
        assertTrue(HistoryContrastNote.notes(emptyList()).isEmpty())
    }

    /** ④ 基线缺失入口只出克制提示，输出中不含任何敌军 / 实体名，不替史载补结论。 */
    @Test
    fun `基线缺失提示不编造实体名`() {
        val lines = HistoryContrastNote.baselineMissingNotes()

        assertEquals(1, lines.size)
        assertTrue(lines.first().contains("无史实基线"))
        assertFalse(lines.first().contains("关羽"))
        assertFalse(lines.first().contains("army-1"))
    }

    /** ⑤ 折行过程不改写输入：调用前后快照序列与军队视图逐项相等。 */
    @Test
    fun `注释生成不改写输入`() {
        val player = listOf(snap(1, listOf(view(name = "关羽", strength = 5.0))))
        val baseline = listOf(snap(1, listOf(view(name = "关羽", strength = 3.0, alive = false))))
        val beforePlayer = player.toList()
        val beforeCorps = player.first().corps.toList()

        HistoryContrastNote.notes(HistoryComparer.compare(player, baseline))

        assertEquals(beforePlayer, player)
        assertEquals(beforeCorps, player.first().corps)
    }

    /** ⑥ 禁用措辞逐行 assertFalse：宿命 / 鼓动 / 判语类词一律不进注释。 */
    @Test
    fun `禁用词逐行不出现`() {
        val player = listOf(
            snap(
                turn = 1,
                corps = listOf(view(name = "关羽", strength = 5.0)),
                events = listOf(EventEntry(EventAttribution.FRIENDLY, "关羽进逼")),
            ),
        )
        val baseline = listOf(
            snap(
                turn = 1,
                corps = listOf(view(name = "关羽", strength = 4.0)),
                events = listOf(EventEntry(EventAttribution.ENEMY, "敌军退却")),
                winner = "B",
            ),
        )
        val lines = HistoryContrastNote.notes(HistoryComparer.compare(player, baseline))
        val baselineLine = HistoryContrastNote.baselineMissingNotes()

        for (line in lines + baselineLine) {
            for (word in HistoryContrastNote.FORBIDDEN_WORDS) {
                assertFalse("禁用词「$word」出现在：$line", line.contains(word))
            }
        }
    }
}
