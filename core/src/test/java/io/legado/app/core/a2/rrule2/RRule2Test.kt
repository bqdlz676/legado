package io.legado.app.core.a2.rrule2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rrule2 三件（RRuleKernel2 / RRuleField2 / RRule2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：FREQ/INTERVAL/BYDAY 子集解析、展开 N 次、排除日跳过、
 * 月日兜底、年上界越界终止；非法频次 / COUNT≤0 / 负锚点判 INVALID。
 * 本层只算日期序列：测试不启线程、不读系统时钟，锚点时刻全部显式带入（UTC 纪元秒）。
 */
class RRule2Test {

    private val epoch202601010000 = 1767225600L // 2026-01-01 00:00:00Z（周四）

    /** 正例：DAILY 每日展开，序号 0/1/2，时刻逐日推进。 */
    @Test
    fun dailyEveryDay() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(3, expand.occurrences.size)
        assertEquals(listOf(1767225600L, 1767312000L, 1767398400L), expand.occurrences.map { it.epochSecond })
        assertEquals(listOf(0, 1, 2), expand.occurrences.map { it.index })
    }

    /** 正例：INTERVAL=2 隔日步进。 */
    @Test
    fun dailyInterval2() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;INTERVAL=2;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(listOf(1767225600L, 1767398400L, 1767571200L), expand.occurrences.map { it.epochSecond })
    }

    /** 正例：WEEKLY 限定周一 / 周五，锚点周四，命中 1 月 2 日（五）、5 日（一）、9 日（五）。 */
    @Test
    fun weeklyByDay() {
        val rule = RRuleKernel2.parse("FREQ=WEEKLY;BYDAY=MO,FR;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(3, expand.occurrences.size)
        assertEquals(listOf(1767312000L, 1767571200L, 1767916800L), expand.occurrences.map { it.epochSecond })
    }

    /** 正例：COUNT=3 恰好展开三条非排除条目。 */
    @Test
    fun countExact() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(3, expand.occurrences.count { !it.excluded })
        assertFalse(expand.terminated)
    }

    /** 边界：排除日命中后跳过，不计入 COUNT；序列保留被排除条目且序号为 -1。 */
    @Test
    fun exdateSkipped() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=2", exDates = listOf(1767312000L))
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(3, expand.occurrences.size)
        assertEquals(1, expand.occurrences.count { it.excluded })
        assertEquals(-1, expand.occurrences.first { it.excluded }.index)
        assertEquals(listOf(0, 1), expand.occurrences.filter { !it.excluded }.map { it.index })
    }

    /** 正例：MONTHLY 同月日步进，命中 1/2/3 月 1 日。 */
    @Test
    fun monthlySameDay() {
        val rule = RRuleKernel2.parse("FREQ=MONTHLY;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(listOf(1767225600L, 1769904000L, 1772323200L), expand.occurrences.map { it.epochSecond })
    }

    /** 正例：YEARLY 同年同月日步进。 */
    @Test
    fun yearlyStep() {
        val rule = RRuleKernel2.parse("FREQ=YEARLY;COUNT=3")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(listOf(1767225600L, 1798761600L, 1830297600L), expand.occurrences.map { it.epochSecond })
    }

    /** 钳制：INTERVAL≤0 夹回 1，规则回执 CLAMPED；展开按每日步进。 */
    @Test
    fun intervalClamped() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;INTERVAL=0;COUNT=2")
        assertEquals(RRuleMark2.CLAMPED, rule.mark)
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(listOf(1767225600L, 1767312000L), expand.occurrences.map { it.epochSecond })
    }

    /** 边界：月锚日 31 在短月夹回当月末日；第二次展开条目记 CLAMPED。 */
    @Test
    fun monthlyDayClamp() {
        val rule = RRuleKernel2.parse("FREQ=MONTHLY;COUNT=2")
        val expand = RRuleKernel2.expand(rule, 1769817600L) // 2026-01-31 00:00:00Z
        assertEquals(1769817600L, expand.occurrences[0].epochSecond)
        assertEquals(1772236800L, expand.occurrences[1].epochSecond) // 2026-02-28 00:00:00Z
        assertEquals(RRuleMark2.CLAMPED, expand.occurrences[1].mark)
    }

    /** 边界：锚点日本身纳入序列，序号从 0 起。 */
    @Test
    fun anchorIncluded() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=1")
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(epoch202601010000, expand.occurrences.first().epochSecond)
        assertEquals(0, expand.occurrences.first().index)
    }

    /** 非法：FREQ=HOURLY 不在简化子集，整式 INVALID；展开回空。 */
    @Test
    fun invalidUnknownFreq() {
        val rule = RRuleKernel2.parse("FREQ=HOURLY;COUNT=2")
        assertEquals(RRuleMark2.INVALID, rule.mark)
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertTrue(expand.occurrences.isEmpty())
        assertEquals(RRuleMark2.INVALID, expand.mark)
    }

    /** 非法：COUNT=0 判 INVALID。 */
    @Test
    fun invalidCountZero() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=0")
        assertEquals(RRuleMark2.INVALID, rule.mark)
    }

    /** 非法：锚点时刻为负，展开回执 INVALID 且序列为空。 */
    @Test
    fun invalidNegativeStart() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;COUNT=2")
        val expand = RRuleKernel2.expand(rule, -1L)
        assertTrue(expand.occurrences.isEmpty())
        assertEquals(RRuleMark2.INVALID, expand.mark)
    }

    /** 推定：BYDAY 挂在 DAILY 上被忽略，规则回执 ASSUMED；展开仍按每日。 */
    @Test
    fun byDayIgnoredOnDaily() {
        val rule = RRuleKernel2.parse("FREQ=DAILY;BYDAY=MO;COUNT=2")
        assertEquals(RRuleMark2.ASSUMED, rule.mark)
        val expand = RRuleKernel2.expand(rule, epoch202601010000)
        assertEquals(2, expand.occurrences.size)
    }

    /** 统计快照三态分桶对账：PLAIN / CLAMPED / INVALID / ASSUMED 解析各一，展开一批。 */
    @Test
    fun statsSnapshotBuckets() {
        val recorder = RRule2Stats2Recorder()
        val plain = RRuleKernel2.parse("FREQ=DAILY;COUNT=3")
        val clamped = RRuleKernel2.parse("FREQ=DAILY;INTERVAL=0;COUNT=2")
        val bad = RRuleKernel2.parse("FREQ=HOURLY;COUNT=2")
        val assumed = RRuleKernel2.parse("FREQ=DAILY;BYDAY=MO;COUNT=2")
        recorder.recordParse(plain)
        recorder.recordParse(clamped)
        recorder.recordParse(bad)
        recorder.recordParse(assumed)
        recorder.recordExpand(RRuleKernel2.expand(plain, epoch202601010000))
        val snap = recorder.snapshot()
        assertEquals(5, snap.rounds)
        assertEquals(4, snap.parseCount)
        assertEquals(1, snap.expandCount)
        assertEquals(3, snap.occurrenceCount)
        assertEquals(0, snap.excludedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
    }
}
