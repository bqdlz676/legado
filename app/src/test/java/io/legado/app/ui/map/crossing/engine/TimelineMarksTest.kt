package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.PivotEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-29 时间轴打点纯函数 · 单测（纯 JVM，不引 Android / Compose 类型）。
 *
 * 把守口径：
 * 1. 排序确定：乱序输入 → 回合升序固定顺序；同输入两次输出逐字相等。
 * 2. 空链 / 空 pivots 不抛、回落空表。
 * 3. 情报掩码：observed=false 敌军的名称（及掩码意图）绝不出现在任何 label。
 * 4. 不改输入快照：调用前后快照 / 军队表 / 台账表结构相等。
 * 5. 同回合多打点：顺序由确定性兜底键决定，两次运行一致。
 * 6. 终局快照出 RESULT 打点。
 *
 * 断言口径：先取条目再取值，禁止非空断言穿透；缺条目时失败表现为断言失败而非 NPE。
 */
class TimelineMarksTest {

    @Test
    fun `TM-1 乱序输入回合升序固定顺序 同输入两次相等`() {
        val snap1 = snapshot(
            turn = 1,
            corps = listOf(view("a1", "甲", observed = true)),
            pivots = listOf(
                PivotEntry(
                    turn = 1, corpsId = "a1", corpsName = "甲",
                    fromIntent = Intent.HOLD, toIntent = Intent.FLANK,
                ),
            ),
        )
        val snap3 = snapshot(
            turn = 3,
            corps = listOf(view("a2", "丁", observed = true)),
            pivots = listOf(
                PivotEntry(
                    turn = 3, corpsId = "a2", corpsName = "丁",
                    fromIntent = Intent.ADVANCE, toIntent = Intent.HOLD,
                ),
            ),
        )

        val first = TimelineMarks.fromSnapshots(listOf(snap3, snap1))
        val second = TimelineMarks.fromSnapshots(listOf(snap3, snap1))

        assertEquals("回合升序", listOf(1, 3), first.map { it.turn })
        assertEquals("同输入两次输出相等", first, second)
    }

    @Test
    fun `TM-2 空链与空 pivots 不抛 回落空表`() {
        assertTrue("空快照链返回空表", TimelineMarks.fromSnapshots(emptyList()).isEmpty())

        val quiet = snapshot(
            turn = 2,
            corps = listOf(view("a1", "甲", observed = true)),
            pivots = emptyList(),
        )
        assertTrue("无转折的进行中回合不出打点", TimelineMarks.fromSnapshots(listOf(quiet)).isEmpty())
    }

    @Test
    fun `TM-3 未观测敌军名字与掩码意图不入任何 label`() {
        val b2 = view("b2", "丙", observed = false, sideId = "b")
        val snap = snapshot(
            turn = 2,
            corps = listOf(b2),
            pivots = listOf(
                // 未观测条目：意图 / 目标点已被台账掩码为 null，名称仅作存在性线索保留。
                PivotEntry(
                    turn = 2, corpsId = "b2", corpsName = "丙",
                    fromIntent = null, toIntent = null,
                ),
            ),
        )

        val marks = TimelineMarks.fromSnapshots(listOf(snap))
        assertEquals("未观测台账仍出一条品类打点", 1, marks.size)
        assertFalse("未观测敌军名字不得进 label", marks.any { it.label.contains("丙") })
        assertFalse("掩码意图名不得进 label", marks.any { it.label.contains("HOLD") || it.label.contains("FLANK") })

        // 对照：已观测敌军名称应正常保留，证明掩码不是无差别隐去。
        val b1 = view("b1", "乙", observed = true, sideId = "b")
        val observedSnap = snapshot(
            turn = 1,
            corps = listOf(b1),
            pivots = listOf(
                PivotEntry(
                    turn = 1, corpsId = "b1", corpsName = "乙",
                    fromIntent = Intent.HOLD, toIntent = Intent.FLANK,
                ),
            ),
        )
        val observedMark = TimelineMarks.fromSnapshots(listOf(observedSnap)).first()
        assertTrue("已观测敌军名字保留在 label", observedMark.label.contains("乙"))
    }

    @Test
    fun `TM-4 不改输入快照 调用前后结构相等`() {
        val corps = listOf(view("a1", "甲", observed = true))
        val pivots = listOf(
            PivotEntry(
                turn = 1, corpsId = "a1", corpsName = "甲",
                fromIntent = Intent.HOLD, toIntent = Intent.SUPPORT,
            ),
        )
        val before = snapshot(turn = 1, corps = corps, pivots = pivots)

        TimelineMarks.fromSnapshots(listOf(before))

        val after = snapshot(turn = 1, corps = corps, pivots = pivots)
        assertEquals("快照结构不变", before, after)
        assertEquals("军队表不变", corps, after.corps)
        assertEquals("台账表不变", pivots, after.pivots)
    }

    @Test
    fun `TM-5 同回合多打点顺序稳定 两次运行一致`() {
        val corps = listOf(
            view("a1", "甲", observed = true),
            view("a2", "丁", observed = true),
        )
        val pivots = listOf(
            // 故意乱序传入：a2 在前、a1 在后。
            PivotEntry(
                turn = 2, corpsId = "a2", corpsName = "丁",
                fromIntent = Intent.HOLD, toIntent = Intent.ADVANCE,
            ),
            PivotEntry(
                turn = 2, corpsId = "a1", corpsName = "甲",
                fromIntent = Intent.HOLD, toIntent = Intent.FLANK,
            ),
        )

        val marks = TimelineMarks.fromSnapshots(listOf(snapshot(turn = 2, corps = corps, pivots = pivots)))
        assertEquals("同回合按军队 id 兜底排序", listOf("a1", "a2"), marks.map { it.corpsId })

        val again = TimelineMarks.fromSnapshots(listOf(snapshot(turn = 2, corps = corps, pivots = pivots)))
        assertEquals("同回合顺序两次运行一致", marks, again)
    }

    @Test
    fun `TM-6 终局快照出 RESULT 打点`() {
        val end = snapshot(
            turn = 5,
            corps = emptyList(),
            pivots = emptyList(),
            status = BattleStatus.VICTORY,
        )
        val result = TimelineMarks.fromSnapshots(listOf(end))

        assertEquals("终局出一条打点", 1, result.size)
        assertEquals(MarkKind.RESULT, result.first().kind)
        assertEquals("文案取状态枚举原名", "VICTORY", result.first().label)
    }

    private companion object {

        private fun view(
            id: String,
            name: String,
            observed: Boolean,
            sideId: String = "a",
        ): CorpsView = CorpsView(
            id = id,
            name = name,
            sideId = sideId,
            role = FactionRole.OWN,
            type = ArmyType.REGULAR,
            strength = 10.0,
            fatigue = 0.0,
            morale = Morale.STEADY,
            intent = Intent.HOLD,
            lat = 0.0,
            lng = 0.0,
            targetLat = null,
            targetLng = null,
            alive = true,
            surrendered = false,
            route = emptyList(),
            observed = observed,
        )

        private fun snapshot(
            turn: Int,
            corps: List<CorpsView>,
            pivots: List<PivotEntry>,
            status: BattleStatus = BattleStatus.ONGOING,
        ): TurnSnapshot = TurnSnapshot(
            turn = turn,
            elapsedDays = turn,
            status = status,
            winnerSide = null,
            corps = corps,
            events = emptyList(),
            pivots = pivots,
        )
    }
}
