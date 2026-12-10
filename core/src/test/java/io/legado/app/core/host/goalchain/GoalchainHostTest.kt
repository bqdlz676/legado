package io.legado.app.core.host.goalchain

import io.legado.app.core.host.goalchain.GoalchainEvent
import io.legado.app.core.host.goalchain.GoalchainHost
import io.legado.app.core.host.goalchain.GoalchainMark
import io.legado.app.core.host.goalchain.GoalchainStage
import io.legado.app.core.host.goalchain.GoalchainStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * goalchain 连读链状态机纯 JVM 单测。
 *
 * 判据回源 W711：当前连读、历史最长、断链标记、序号递增校验、跳空截断、
 * 大段断层失败态、四态显式。断言按字段全等比对，改坏即红。
 */
class GoalchainHostTest {

    private fun hostWith(vararg records: Pair<Int, Boolean>): GoalchainHost {
        val host = GoalchainHost()
        for (record in records) {
            host.accept(GoalchainEvent.RecordDay(record.first, record.second))
        }
        return host
    }

    // 正例 · 连续三天阅读：当前连读 3，历史最长 3，未断链。
    @Test
    fun `three consecutive reads streak three`() {
        val host = hostWith(0 to true, 1 to true, 2 to true)
        assertEquals(3, host.state().currentStreak)
        assertEquals(3, host.state().longestStreak)
        assertFalse(host.state().broken)
        assertEquals(3, host.state().loggedDays)
    }

    // 正例 · 中途漏读一天：当前连读归 1，断链成立，漏读计 1。
    @Test
    fun `miss day breaks current streak`() {
        val host = hostWith(0 to true, 1 to false, 2 to true)
        assertEquals(1, host.state().currentStreak)
        assertTrue(host.state().broken)
        assertEquals(1, host.stats().missDays)
    }

    // 正例 · 历史最长保留漏读前的连续段。
    @Test
    fun `longest streak keeps earlier run after miss`() {
        val host = hostWith(0 to true, 1 to true, 2 to false, 3 to true)
        assertEquals(2, host.state().longestStreak)
        assertEquals(1, host.state().currentStreak)
        assertTrue(host.state().broken)
    }

    // 边界 · 空链：连读全 0，最近序号占位 -1，状态 Empty。
    @Test
    fun `empty chain stage empty`() {
        val host = GoalchainHost()
        assertEquals(0, host.state().currentStreak)
        assertEquals(0, host.state().longestStreak)
        assertFalse(host.state().broken)
        assertEquals(-1, host.state().lastDayIndex)
        assertEquals(GoalchainStage.Empty, host.stage())
    }

    // 边界 · 单日阅读：当前与最长均为 1。
    @Test
    fun `single read day streak one`() {
        val host = hostWith(5 to true)
        assertEquals(1, host.state().currentStreak)
        assertEquals(1, host.state().longestStreak)
        assertEquals(5, host.state().lastDayIndex)
    }

    // 边界 · 单日未读：连读 0，断链成立。
    @Test
    fun `single miss day broken`() {
        val host = hostWith(5 to false)
        assertEquals(0, host.state().currentStreak)
        assertTrue(host.state().broken)
        assertEquals(1, host.stats().missDays)
    }

    // 边界 · 跳空一天：相邻性截断，两段各记 1。
    @Test
    fun `skipped day breaks adjacency`() {
        val host = hostWith(0 to true, 2 to true)
        assertEquals(1, host.state().currentStreak)
        assertEquals(1, host.state().longestStreak)
    }

    // 边界 · 间隔超过三十天计大段断层，进入 Failed。
    @Test
    fun `long gap enters failed stage`() {
        val host = hostWith(0 to true, 40 to true)
        assertEquals(GoalchainStage.Failed, host.stage())
        assertEquals(1, host.stats().longAbsence)
    }

    // 非法 · 负天序号：整次记录驳回，天数不变。
    @Test
    fun `negative day index invalid`() {
        val host = GoalchainHost()
        val result = host.accept(GoalchainEvent.RecordDay(-1, true))
        assertEquals(GoalchainMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertEquals(0, host.state().loggedDays)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 重复天序号：未严格递增，驳回。
    @Test
    fun `duplicate day index invalid`() {
        val host = hostWith(0 to true)
        val result = host.accept(GoalchainEvent.RecordDay(0, true))
        assertEquals(GoalchainMark.INVALID, result.mark)
        assertEquals(1, host.state().loggedDays)
    }

    // 非法 · 天序号回退：驳回，快照保持原样。
    @Test
    fun `backward day index invalid`() {
        val host = hostWith(3 to true, 4 to true)
        val result = host.accept(GoalchainEvent.RecordDay(2, true))
        assertEquals(GoalchainMark.INVALID, result.mark)
        assertEquals(2, host.state().loggedDays)
        assertEquals(2, host.state().currentStreak)
    }

    // 正例 · 连读逐天增长，streakGrown 随当前段变长累计。
    @Test
    fun `streak grown counted per extension`() {
        val host = GoalchainHost()
        host.accept(GoalchainEvent.RecordDay(0, true))
        host.accept(GoalchainEvent.RecordDay(1, true))
        assertEquals(2, host.stats().streakGrown)
    }

    // 正例 · Reset 清空全部记录；累计事件数不清零。
    @Test
    fun `reset clears records while events retained`() {
        val host = hostWith(0 to true, 1 to false)
        host.accept(GoalchainEvent.Reset)
        assertEquals(0, host.state().loggedDays)
        assertEquals(GoalchainStage.Empty, host.stage())
        assertTrue(host.stats().events >= 3)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith(0 to true)
        val stats = host.stats()
        assertFalse(GoalchainStats.Empty === stats)
        assertTrue(stats.snapshot().containsKey("longAbsence"))
        assertEquals(0, GoalchainStats.Empty.snapshot()["missDays"])
    }

    @Test
    fun `reset retains invalid and miss day counters but clears streak`() {
        val host = hostWith(0 to true, 1 to false)
        host.accept(GoalchainEvent.RecordDay(-1, true))
        host.accept(GoalchainEvent.Reset)
        assertEquals(1, host.stats().missDays)
        assertEquals(1, host.stats().invalid)
        assertEquals(0, host.state().loggedDays)
        assertEquals(0, host.state().currentStreak)
        assertEquals(0, host.state().longestStreak)
    }

    @Test
    fun `mixed batch tallies events invalid streak grown`() {
        val host = GoalchainHost()
        host.accept(GoalchainEvent.RecordDay(0, true))
        host.accept(GoalchainEvent.RecordDay(1, true))
        host.accept(GoalchainEvent.RecordDay(3, true))
        host.accept(GoalchainEvent.RecordDay(-1, true))
        assertEquals(4, host.stats().events)
        assertEquals(1, host.stats().invalid)
        assertEquals(2, host.stats().streakGrown)
        assertEquals(0, host.stats().longAbsence)
    }

    @Test
    fun `day index above max bound rejected`() {
        val host = GoalchainHost()
        val result = host.accept(GoalchainEvent.RecordDay(2_000_000_001, true))
        assertEquals(GoalchainMark.INVALID, result.mark)
        assertEquals(0, host.state().loggedDays)
    }

    @Test
    fun `failed long absence stays failed after later valid record`() {
        val host = hostWith(0 to true, 40 to true, 41 to true)
        assertEquals(GoalchainStage.Failed, host.stage())
        assertEquals(1, host.stats().longAbsence)
        assertEquals(3, host.state().loggedDays)
    }

    // 边界 · 间隔恰为三十天不计大段断层，仍为 Ready。
    @Test
    fun `gap exactly thirty days not counted long absence`() {
        val host = hostWith(0 to true, 30 to true)
        assertEquals(GoalchainStage.Ready, host.stage())
        assertEquals(0, host.stats().longAbsence)
    }

    // 边界 · 天序号恰为上界合法采纳。
    @Test
    fun `day index at upper bound accepted`() {
        val host = GoalchainHost()
        val result = host.accept(GoalchainEvent.RecordDay(2_000_000_000, true))
        assertEquals(GoalchainMark.OK, result.mark)
        assertEquals(1, host.state().loggedDays)
        assertEquals(2_000_000_000, host.state().lastDayIndex)
    }
}
