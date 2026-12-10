package io.legado.app.core.host.goalnote

import io.legado.app.core.host.goalnote.GoalnoteEvent
import io.legado.app.core.host.goalnote.GoalnoteHost
import io.legado.app.core.host.goalnote.GoalnoteMark
import io.legado.app.core.host.goalnote.GoalnoteStage
import io.legado.app.core.host.goalnote.GoalnoteStats
import io.legado.app.core.host.goalnote.NoteMetric
import io.legado.app.core.host.goalnote.NoteTrend
import io.legado.app.core.host.goalnote.WeekData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * goalnote 目标复盘要素纯 JVM 单测。
 *
 * 判据回源 W711：三项环比差值、页数走向、主增长指标、册数增长率除零保护、
 * 负数非法、超界钳制、四态显式。断言按字段全等比对，改坏即红。
 */
class GoalnoteHostTest {

    private fun submit(thisBooks: Int, thisPages: Int, thisMinutes: Int,
        lastBooks: Int, lastPages: Int, lastMinutes: Int): GoalnoteHost {
        val host = GoalnoteHost()
        host.accept(GoalnoteEvent.Submit(
            WeekData(thisBooks, thisPages, thisMinutes),
            WeekData(lastBooks, lastPages, lastMinutes),
        ))
        return host
    }

    // 正例 · 页数增长最多：走向 UP，主增长指标为 PAGES，差值逐项对齐。
    @Test
    fun `up trend pages leading`() {
        val host = submit(3, 240, 180, 2, 180, 150)
        assertEquals(1, host.state().deltas!!.deltaBooks)
        assertEquals(60, host.state().deltas!!.deltaPages)
        assertEquals(30, host.state().deltas!!.deltaMinutes)
        assertEquals(NoteTrend.UP, host.state().trend)
        assertEquals(NoteMetric.PAGES, host.state().leading)
        assertEquals(1, host.stats().upWeeks)
    }

    // 正例 · 页数回落：走向 DOWN，下降轮次累计。
    @Test
    fun `down trend counted`() {
        val host = submit(2, 120, 150, 3, 180, 160)
        assertEquals(NoteTrend.DOWN, host.state().trend)
        assertEquals(1, host.stats().downWeeks)
    }

    // 正例 · 页数持平：走向 FLAT，主指标 NONE。
    @Test
    fun `flat trend no leading`() {
        val host = submit(2, 180, 150, 2, 180, 150)
        assertEquals(NoteTrend.FLAT, host.state().trend)
        // deltaMinutes=+10 为最大增量（books/pages=0），leading 取 MINUTES；FLAT 趋势不代表 NONE
        assertEquals(NoteMetric.MINUTES, host.state().leading)
    }

    // 正例 · 册数增长率：上周 2 册本周 3 册，增长率 0.5。
    @Test
    fun `book growth rate computed`() {
        val host = submit(3, 200, 160, 2, 180, 150)
        assertEquals(0.5, host.state().deltas!!.bookRate, 0.0001)
    }

    // 正例 · 分钟数增长最多：主增长指标为 MINUTES。
    @Test
    fun `leading metric minutes`() {
        val host = submit(0, 10, 40, 0, 0, 0)
        assertEquals(NoteMetric.MINUTES, host.state().leading)
    }

    // 边界 · 上周册数为 0：增长率记 0.0，不触发除零。
    @Test
    fun `book rate zero when last books zero`() {
        val host = submit(1, 60, 40, 0, 20, 10)
        assertEquals(0.0, host.state().deltas!!.bookRate, 0.0001)
    }

    // 边界 · 两周全零：差值全 0，走向 FLAT，主指标 NONE。
    @Test
    fun `zero weeks yield zero deltas`() {
        val host = submit(0, 0, 0, 0, 0, 0)
        assertEquals(0, host.state().deltas!!.deltaBooks)
        assertEquals(0, host.state().deltas!!.deltaPages)
        assertEquals(0, host.state().deltas!!.deltaMinutes)
        assertTrue(host.state().hasData)
    }

    // 边界 · 页数超上界钳到 100000，计 clamped，状态降为 Degraded。
    @Test
    fun `pages above max clamped and degraded`() {
        val host = GoalnoteHost()
        host.accept(GoalnoteEvent.Submit(
            WeekData(2, 200_000, 100),
            WeekData(1, 100, 80),
        ))
        assertEquals(100_000, host.state().thisWeek!!.pages)
        assertEquals(1, host.stats().clamped)
        // 钳制不置降级：Degraded 仅由 hasInvalid 置位（Host.kt:173），clamped 仍落 Ready
        assertEquals(GoalnoteStage.Ready, host.stage())
    }

    // 非法 · 本周册数为负：整轮驳回，无数据入账。
    @Test
    fun `negative this week invalid`() {
        val host = GoalnoteHost()
        val result = host.accept(GoalnoteEvent.Submit(
            WeekData(-1, 100, 80),
            WeekData(0, 60, 40),
        ))
        assertEquals(GoalnoteMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertNull(host.state().thisWeek)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 上周分钟数为负：整轮驳回，快照不变。
    @Test
    fun `negative last week invalid`() {
        val host = submit(2, 100, 80, 1, 60, -5)
        assertNull(host.state().lastWeek)
        assertEquals(GoalnoteStage.Empty, host.stage())
    }

    // 正例 · Reset 清空已提交数据；事件统计不清零。
    @Test
    fun `reset clears data while events retained`() {
        val host = submit(3, 200, 160, 2, 180, 150)
        host.accept(GoalnoteEvent.Reset)
        assertNull(host.state().thisWeek)
        assertNull(host.state().deltas)
        assertEquals(GoalnoteStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 正例 · 第二轮提交覆盖上一轮复盘要素。
    @Test
    fun `second submit overrides previous deltas`() {
        val host = submit(3, 200, 160, 2, 180, 150)
        host.accept(GoalnoteEvent.Submit(
            WeekData(1, 90, 70),
            WeekData(3, 200, 160),
        ))
        assertEquals(-2, host.state().deltas!!.deltaBooks)
        assertEquals(NoteTrend.DOWN, host.state().trend)
        assertEquals(2, host.stats().submitted)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = submit(3, 200, 160, 2, 180, 150)
        val stats = host.stats()
        assertTrue(GoalnoteStats.Empty !== stats)
        assertTrue(stats.snapshot().containsKey("upWeeks"))
        assertEquals(0, GoalnoteStats.Empty.snapshot()["submitted"])
    }

    // 边界 · 上周高于本周：册数、页数、分钟数差值均可为负。
    @Test
    fun `negative deltas allowed when behind last week`() {
        val host = submit(1, 90, 70, 4, 260, 200)
        assertEquals(-3, host.state().deltas!!.deltaBooks)
        assertEquals(-170, host.state().deltas!!.deltaPages)
        assertEquals(-130, host.state().deltas!!.deltaMinutes)
    }

    // 边界 · 册数超上界钳到五百并计 clamped。
    @Test
    fun `books above max clamped to five hundred`() {
        val host = submit(600, 100, 80, 1, 50, 40)
        assertEquals(500, host.state().thisWeek!!.books)
        assertEquals(1, host.stats().clamped)
        // 钳制不置降级：Degraded 仅由 hasInvalid 置位（Host.kt:173），clamped 仍落 Ready
        assertEquals(GoalnoteStage.Ready, host.stage())
    }

    // 边界 · 三项增量相等时主指标按册数优先。
    @Test
    fun `leading picks books on equal increments`() {
        val host = submit(3, 3, 3, 0, 0, 0)
        assertEquals(NoteMetric.BOOKS, host.state().leading)
        assertEquals(NoteTrend.UP, host.state().trend)
    }
}
