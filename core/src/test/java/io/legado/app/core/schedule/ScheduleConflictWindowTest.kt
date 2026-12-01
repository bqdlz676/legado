package io.legado.app.core.schedule

import io.legado.app.core.schedule.ScheduleConflictWindow
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ConflictPair
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ConflictWindowOutcome
import io.legado.app.core.schedule.ScheduleConflictWindowContract.PairKind
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ReminderTier
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ScheduleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScheduleConflictWindow] 冲突与提醒判定单测（纯 JVM，时刻固定注入）。
 *
 * 断言回源生产件 KDoc：半开区间重叠、缓冲吸收 / 超出缓冲报警、近程档优先、冷静期抑制与
 * 过期恢复、五条数据闸门、确定性。每条标注改坏推演，固定毫秒夹具下断言精确值。
 */
class ScheduleConflictWindowTest {

    /** 固定当前时刻（epoch 毫秒）；测试不读系统时钟。 */
    private val now = 1_000_000_000_000L

    /** 两档提前量：一小时档、十分钟档；择近时十分钟档优先。 */
    private val tiers = listOf(
        ReminderTier("t1h", "提前一小时", 3_600_000L),
        ReminderTier("t10m", "提前十分钟", 600_000L),
    )

    /** 以相对 now 的偏移造条目；偏移为正即未来时段。 */
    private fun item(id: String, startOffset: Long, endOffset: Long): ScheduleItem =
        ScheduleItem(id, id, now + startOffset, now + endOffset)

    private fun analyze(
        items: List<ScheduleItem>,
        bufferMillis: Long = 0L,
        cooldownMillis: Long = 60_000L,
        history: Map<String, Long> = emptyMap(),
        tiers: List<ReminderTier> = this.tiers,
    ): ConflictWindowOutcome =
        ScheduleConflictWindow.analyze(items, tiers, now, bufferMillis, cooldownMillis, history)

    @Test
    fun `不重叠且间隔充足判定无冲突`() {
        // 红点：把不相交区间误判成重叠，Clear 分支不会命中，下面类型断言与空对列表断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 9_000_000L, 10_800_000L),
        )
        val outcome = analyze(items, bufferMillis = 0L)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val clear = outcome as ConflictWindowOutcome.Clear
        assertEquals(2, clear.items.size)
        assertTrue(clear.absorbed.isEmpty())
        assertEquals(2, clear.reminders.size)
    }

    @Test
    fun `半开区间端点相接不判重叠`() {
        // 红点：右闭区间口径把 A.end == B.start 当成相交，应落 Clear 却进 Conflicts，类型断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 7_200_000L, 10_800_000L),
        )
        val outcome = analyze(items, bufferMillis = 0L)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        assertTrue((outcome as ConflictWindowOutcome.Clear).absorbed.isEmpty())
    }

    @Test
    fun `真重叠识别为硬冲突对`() {
        // 红点：重叠条件写反或漏判，Conflicts 分支不命中，pairs 数量与重叠毫秒断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 5_400_000L, 9_000_000L),
        )
        val outcome = analyze(items, bufferMillis = 0L)
        assertTrue(outcome is ConflictWindowOutcome.Conflicts)
        val conflicts = outcome as ConflictWindowOutcome.Conflicts
        assertEquals(1, conflicts.pairs.size)
        val pair: ConflictPair = conflicts.pairs.first()
        assertEquals("A", pair.earlierId)
        assertEquals("B", pair.laterId)
        assertEquals(PairKind.OVERLAP, pair.kind)
        assertEquals(1_800_000L, pair.overlapMillis)
    }

    @Test
    fun `缓冲期吸收相邻小间隔不报警`() {
        // 红点：缓冲吸收未生效，间隔 30s 被误报成冲突，应落 Clear 却进 Conflicts。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 7_230_000L, 10_800_000L),
        )
        val outcome = analyze(items, bufferMillis = 60_000L)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val clear = outcome as ConflictWindowOutcome.Clear
        assertEquals(1, clear.absorbed.size)
        assertEquals(PairKind.BUFFER_ABSORBED, clear.absorbed.first().kind)
        assertEquals(30_000L, clear.absorbed.first().gapMillis)
    }

    @Test
    fun `重叠超出缓冲期仍报警`() {
        // 红点：缓冲把硬重叠一并吞掉，应 Conflicts 却落 Clear，pairs 数量断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 6_000_000L, 10_800_000L),
        )
        // 缓冲 5 分钟；重叠 20 分钟（1_200_000ms）超出缓冲，硬冲突。
        val outcome = analyze(items, bufferMillis = 300_000L)
        assertTrue(outcome is ConflictWindowOutcome.Conflicts)
        val conflicts = outcome as ConflictWindowOutcome.Conflicts
        assertEquals(1, conflicts.pairs.size)
        assertEquals(PairKind.OVERLAP, conflicts.pairs.first().kind)
        assertEquals(1_200_000L, conflicts.pairs.first().overlapMillis)
    }

    @Test
    fun `轻微相接重叠在缓冲内被吸收`() {
        // 红点：缓冲只吸间隔不吸轻微相接，200s 重叠会被误报；吸收对类别断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("B", 7_000_000L, 10_800_000L),
        )
        val outcome = analyze(items, bufferMillis = 300_000L)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val absorbed = (outcome as ConflictWindowOutcome.Clear).absorbed
        assertEquals(1, absorbed.size)
        assertEquals(PairKind.BUFFER_ABSORBED, absorbed.first().kind)
        assertEquals(200_000L, absorbed.first().overlapMillis)
    }

    @Test
    fun `提醒档位近程优先择小提前量`() {
        // 红点：择档取了最大提前量而非近程档，tierId 与提醒时刻两处精确断言会红。
        val items = listOf(item("A", 500_000L, 3_600_000L))
        val outcome = analyze(items)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val decision = (outcome as ConflictWindowOutcome.Clear).reminders.first()
        assertFalse(decision.suppressed)
        assertEquals("t10m", decision.chosenTier?.tierId)
        // 提醒时刻 = 起点 - 十分钟提前量。
        assertEquals(now + 500_000L - 600_000L, decision.remindAtMillis)
    }

    @Test
    fun `冷静期内同一日程重复提醒被抑制`() {
        // 红点：冷静期未生效，抑制态被当成正常择档；suppressed 与原因断言会红。
        val items = listOf(item("A", 3_600_000L, 7_200_000L))
        val history = mapOf("A" to now - 1_000L)
        val outcome = analyze(items, cooldownMillis = 60_000L, history = history)
        assertTrue(outcome is ConflictWindowOutcome.Suppressed)
        val suppressed = outcome as ConflictWindowOutcome.Suppressed
        assertEquals(1, suppressed.reminders.size)
        val decision = suppressed.reminders.first()
        assertTrue(decision.suppressed)
        assertNull(decision.chosenTier)
        assertTrue(decision.suppressReason != null && decision.suppressReason!!.isNotEmpty())
    }

    @Test
    fun `冷静期过期后恢复提醒`() {
        // 红点：过期历史仍压着提醒，应未抑制却 suppressed，档位断言会红。
        val items = listOf(item("A", 3_600_000L, 7_200_000L))
        // 上次提醒在 120 秒前，冷静期 60 秒，已过期。
        val history = mapOf("A" to now - 120_000L)
        val outcome = analyze(items, cooldownMillis = 60_000L, history = history)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val decision = (outcome as ConflictWindowOutcome.Clear).reminders.first()
        assertFalse(decision.suppressed)
        assertTrue(decision.chosenTier != null)
        assertNull(decision.suppressReason)
    }

    @Test
    fun `起止倒序拒绝为数据不足`() {
        // 红点：倒挂区间被当成正常日程进比对，InsufficientData 分支不命中，类型断言会红。
        val items = listOf(item("A", 7_200_000L, 3_600_000L))
        val outcome = analyze(items)
        assertTrue(outcome is ConflictWindowOutcome.InsufficientData)
        assertTrue((outcome as ConflictWindowOutcome.InsufficientData).reason.contains("起止倒挂"))
    }

    @Test
    fun `缓冲期为负拒绝为数据不足`() {
        // 红点：负缓冲未闸门，会进两两比对产生不可靠吸收判定；类型断言会红。
        val items = listOf(item("A", 3_600_000L, 7_200_000L))
        val outcome = analyze(items, bufferMillis = -1L)
        assertTrue(outcome is ConflictWindowOutcome.InsufficientData)
        assertTrue((outcome as ConflictWindowOutcome.InsufficientData).reason.contains("缓冲"))
    }

    @Test
    fun `提前量档为空拒绝为数据不足`() {
        // 红点：空档位被静默当成无提醒放行，InsufficientData 分支不命中。
        val items = listOf(item("A", 3_600_000L, 7_200_000L))
        val outcome = analyze(items, tiers = emptyList())
        assertTrue(outcome is ConflictWindowOutcome.InsufficientData)
        assertTrue((outcome as ConflictWindowOutcome.InsufficientData).reason.contains("档位"))
    }

    @Test
    fun `日程列表为空拒绝为数据不足`() {
        // 红点：空表被当成无冲突放行，Clear 分支误命中；类型与原因断言会红。
        val outcome = analyze(emptyList())
        assertTrue(outcome is ConflictWindowOutcome.InsufficientData)
        assertTrue((outcome as ConflictWindowOutcome.InsufficientData).reason.contains("为空"))
    }

    @Test
    fun `时间戳越界拒绝为数据不足`() {
        // 红点：越界时间戳未闸门，会参与区间比对；两个夹具分别命中上界与下界分支。
        val upper = listOf(
            ScheduleItem("A", "A", ScheduleConflictWindowContract.Contract.MAX_EPOCH_MILLIS + 1L,
                ScheduleConflictWindowContract.Contract.MAX_EPOCH_MILLIS + 3_600_000L),
        )
        val upperOutcome = analyze(upper)
        assertTrue(upperOutcome is ConflictWindowOutcome.InsufficientData)

        val lower = listOf(ScheduleItem("B", "B", -1L, 3_600_000L))
        val lowerOutcome = analyze(lower)
        assertTrue(lowerOutcome is ConflictWindowOutcome.InsufficientData)
    }

    @Test
    fun `已开始日程无档位命中`() {
        // 红点：已开始仍回退到某档位，chosenTier 非 null，下面 null 断言会红。
        val items = listOf(item("A", -1_000L, 3_600_000L))
        val outcome = analyze(items)
        assertTrue(outcome is ConflictWindowOutcome.Clear)
        val decision = (outcome as ConflictWindowOutcome.Clear).reminders.first()
        assertTrue(decision.remainingMillis < 0L)
        assertNull(decision.chosenTier)
        // 无档位时提醒时刻回退为起点。
        assertEquals(now - 1_000L, decision.remindAtMillis)
    }

    @Test
    fun `同一输入两次判定结果确定一致`() {
        // 红点：比对 / 排序引入抽签或可变顺序，两次结果不等；sealed data class 全等比较会红。
        val items = listOf(
            item("B", 5_400_000L, 9_000_000L),
            item("A", 3_600_000L, 7_200_000L),
            item("C", 12_000_000L, 15_600_000L),
        )
        val first = analyze(items, bufferMillis = 60_000L)
        val second = analyze(items, bufferMillis = 60_000L)
        assertEquals(first, second)
    }

    @Test
    fun `重复条目标识拒绝为数据不足`() {
        // 红点：重复标识被当成两条独立日程，提醒与冲突归集会串号；类型断言会红。
        val items = listOf(
            item("A", 3_600_000L, 7_200_000L),
            item("A", 9_000_000L, 10_800_000L),
        )
        val outcome = analyze(items)
        assertTrue(outcome is ConflictWindowOutcome.InsufficientData)
        assertTrue((outcome as ConflictWindowOutcome.InsufficientData).reason.contains("重复"))
    }
}
