package io.legado.app.core.host.heatday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HeatDayHost] 与 [HeatDayStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：连续段按 words>0；当前段从末条向前数；最热日并列取最早；非法日序判 Failed。
 */
class HeatDayHostTest {

    private val host = HeatDayHost()

    @Test
    fun `全正序列最长连续等于长度`() {
        assertEquals(4, host.longestRun(listOf(100, 200, 150, 300)))
    }

    @Test
    fun `全零序列最长连续为 0`() {
        assertEquals(0, host.longestRun(listOf(0, 0, 0)))
    }

    @Test
    fun `混合序列最长连续取最长一段`() {
        assertEquals(3, host.longestRun(listOf(300, 0, 200, 100, 50)))
    }

    @Test
    fun `首尾断段中间连续`() {
        assertEquals(2, host.longestRun(listOf(0, 100, 200, 0)))
    }

    @Test
    fun `当前连续 末尾全正等于尾部段长`() {
        assertEquals(3, host.currentRun(listOf(100, 0, 200, 100, 50)))
    }

    @Test
    fun `当前连续 末尾为零则为 0`() {
        assertEquals(0, host.currentRun(listOf(100, 200, 0)))
    }

    @Test
    fun `当前连续 单条正数为 1`() {
        assertEquals(1, host.currentRun(listOf(77)))
    }

    @Test
    fun `最热日取字数最大者`() {
        val top = host.hottest(listOf(HeatDayEntry(1, 120), HeatDayEntry(2, 430), HeatDayEntry(3, 90)))
        assertEquals(2, top.dayIndex)
        assertEquals(430, top.words)
    }

    @Test
    fun `最热日并列取最早条目`() {
        val top = host.hottest(listOf(HeatDayEntry(5, 300), HeatDayEntry(6, 300)))
        assertEquals(5, top.dayIndex)
    }

    @Test
    fun `空序列最热日返回占位 -1 0`() {
        val top = host.hottest(emptyList())
        assertEquals(-1, top.dayIndex)
        assertEquals(0, top.words)
    }

    @Test
    fun `空序列分析记 Empty`() {
        val m = host.analyze(emptyList(), 1000L)
        assertEquals(HeatDayState.Empty, m.state)
        assertEquals(0, m.longestStreak)
        assertEquals(-1, m.hottestDayIndex)
    }

    @Test
    fun `负字数分析记 Failed`() {
        val m = host.analyze(listOf(HeatDayEntry(1, -5)), 1000L)
        assertEquals(HeatDayState.Failed, m.state)
    }

    @Test
    fun `负日序分析记 Failed`() {
        val m = host.analyze(listOf(HeatDayEntry(-1, 50)), 1000L)
        assertEquals(HeatDayState.Failed, m.state)
    }

    @Test
    fun `重复日序分析记 Failed`() {
        val m = host.analyze(listOf(HeatDayEntry(2, 50), HeatDayEntry(2, 60)), 1000L)
        assertEquals(HeatDayState.Failed, m.state)
    }

    @Test
    fun `逆序日序分析记 Failed`() {
        val m = host.analyze(listOf(HeatDayEntry(5, 50), HeatDayEntry(3, 60)), 1000L)
        assertEquals(HeatDayState.Failed, m.state)
    }

    @Test
    fun `nowMs 为负分析记 Failed`() {
        val m = host.analyze(listOf(HeatDayEntry(1, 50)), -1L)
        assertEquals(HeatDayState.Failed, m.state)
    }

    // 手算：时间戳非法判定为 `nowMs < 0`，等于 0 不越界；单条合法序列落 Ready。
    @Test
    fun `nowMs 恰好为零边界仍记 Ready`() {
        val m = host.analyze(listOf(HeatDayEntry(1, 50)), 0L)
        assertEquals(HeatDayState.Ready, m.state)
    }

    // 手算：日序非法判定为 `dayIndex < 0`，序号 0 不越界；
    // 单条 0 序号合法，无缺口落 Ready。
    @Test
    fun `日序号恰好为零边界仍记 Ready`() {
        val m = host.analyze(listOf(HeatDayEntry(0, 50)), 1000L)
        assertEquals(HeatDayState.Ready, m.state)
    }

    // 手算：阅读日口径 `words > 0`，等于 0 记零日、等于 1 记阅读日；
    // 两条日序 1→2 连续，落 Ready，readingDayCount=1、zeroDayCount=1。
    @Test
    fun `字数一与零分别归阅读日与零日`() {
        val m = host.analyze(
            listOf(HeatDayEntry(1, 1), HeatDayEntry(2, 0)),
            1000L
        )
        assertEquals(HeatDayState.Ready, m.state)
        assertEquals(1, m.readingDayCount)
        assertEquals(1, m.zeroDayCount)
    }

    @Test
    fun `严格连续日序记 Ready 计数齐全`() {
        val entries = listOf(
            HeatDayEntry(1, 300),
            HeatDayEntry(2, 0),
            HeatDayEntry(3, 200),
            HeatDayEntry(4, 150),
        )
        val m = host.analyze(entries, 1000L)
        assertEquals(HeatDayState.Ready, m.state)
        assertEquals(2, m.longestStreak)
        assertEquals(2, m.currentStreak)
        assertEquals(3, m.readingDayCount)
        assertEquals(1, m.zeroDayCount)
        assertEquals(650, m.totalWords)
        assertEquals(1, m.hottestDayIndex)
        assertEquals(300, m.hottestWords)
    }

    @Test
    fun `日序有缺口记 Degraded`() {
        val entries = listOf(HeatDayEntry(1, 100), HeatDayEntry(4, 200))
        val m = host.analyze(entries, 1000L)
        assertEquals(HeatDayState.Degraded, m.state)
        // 两条 words 均 >0，连续阅读段最长=2（Host.kt:10-18 字数>0 即计）→ 2
        assertEquals(2, m.longestStreak)
    }

    @Test
    fun `尾部断段当前连续为 0`() {
        val entries = listOf(HeatDayEntry(1, 100), HeatDayEntry(2, 200), HeatDayEntry(3, 0))
        assertEquals(0, host.analyze(entries, 1000L).currentStreak)
    }

    @Test
    fun `汇总各段连续天数`() {
        val entries = listOf(
            HeatDayEntry(1, 100),
            HeatDayEntry(2, 200),
            HeatDayEntry(3, 0),
            HeatDayEntry(4, 50),
        )
        assertEquals(listOf(2, 1), HeatDaySummary.runsOf(entries))
    }

    @Test
    fun `汇总均值整除与阅读日均值`() {
        val entries = listOf(
            HeatDayEntry(1, 300),
            HeatDayEntry(2, 0),
            HeatDayEntry(3, 100),
        )
        val m = host.analyze(entries, 1000L)
        val s = HeatDaySummary.summarize(m)
        assertEquals(3, s.entryCount)
        assertEquals(133, s.avgWords)
        assertEquals(200, s.avgReadingWords)
        assertEquals(2, s.runCount)
        // words=[300,0,100]：0 字打断，两段各 1，最长连续=1（Host.kt:10-18）
        assertEquals(1, s.longestRun)
        assertEquals(1, s.currentRun)
    }

    @Test
    fun `无阅读日时阅读均值归零`() {
        val m = host.analyze(listOf(HeatDayEntry(1, 0), HeatDayEntry(2, 0)), 1000L)
        val s = HeatDaySummary.summarize(m)
        assertEquals(0, s.avgReadingWords)
        assertTrue(s.readingDayCount == 0)
    }

    @Test
    fun `空模型汇总各项归零`() {
        val s = HeatDaySummary.summarize(host.analyze(emptyList(), 1L))
        assertEquals(0, s.entryCount)
        assertEquals(0, s.totalWords)
        assertEquals(0, s.runCount)
    }

    // 对账 · 缺口序列只降级不丢弃，阅读日、总字数与最热日仍归集。
    @Test
    fun `degraded gap keeps reading totals and hottest`() {
        val entries = listOf(HeatDayEntry(1, 100), HeatDayEntry(3, 200))
        val m = host.analyze(entries, 1000L)
        assertEquals(HeatDayState.Degraded, m.state)
        assertEquals(2, m.readingDayCount)
        assertEquals(0, m.zeroDayCount)
        assertEquals(300, m.totalWords)
        assertEquals(3, m.hottestDayIndex)
        assertEquals(200, m.hottestWords)
    }

    // 对账 · 两条断开的阅读日各成一段，段数 2、最长与当前段均 1。
    @Test
    fun `gap entries split into two runs`() {
        val entries = listOf(HeatDayEntry(1, 100), HeatDayEntry(3, 200))
        val s = HeatDaySummary.summarize(host.analyze(entries, 1000L))
        // 两段 words 均 >0，runsOf 归为一段（Stats.kt:22-34）→ runCount=1；最长/当前连续=2
        assertEquals(1, s.runCount)
        assertEquals(2, s.longestRun)
        assertEquals(2, s.currentRun)
    }
}
