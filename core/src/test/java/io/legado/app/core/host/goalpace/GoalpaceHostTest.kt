package io.legado.app.core.host.goalpace

import io.legado.app.core.host.goalpace.GoalpaceEvent
import io.legado.app.core.host.goalpace.GoalpaceHost
import io.legado.app.core.host.goalpace.GoalpaceMark
import io.legado.app.core.host.goalpace.GoalpaceStage
import io.legado.app.core.host.goalpace.GoalpaceStats
import io.legado.app.core.host.goalpace.PaceTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * goalpace 目标配速状态机纯 JVM 单测。
 *
 * 判据回源 W711：缺口册数、每日应读页数向上取整、富余册数与在轨判定、
 * 负数非法、超上界钳制、零天缺口失败态、四态显式。断言按字段全等比对，改坏即红。
 */
class GoalpaceHostTest {

    private fun hostWith(
        goal: Int = 12,
        finished: Int = 3,
        days: Int = 90,
        pagesBook: Int = 300,
        baseline: Int = 20,
    ): GoalpaceHost {
        val host = GoalpaceHost()
        host.accept(GoalpaceEvent.SetTarget(PaceTarget(goal, finished, days, pagesBook, baseline)))
        return host
    }

    // 正例 · 缺口 9 册摊到 90 天，每日应读 30 页；日常投入不足，判不在轨。
    @Test
    fun `pace computes need books and daily pages off track`() {
        val host = hostWith()
        val state = host.state()
        assertEquals(9, state.needBooks)
        assertEquals(30, state.pagesPerDay)
        assertEquals(-3, state.slackBooks)
        assertFalse(state.onTrack)
    }

    // 正例 · 日常投入提高到每日 40 页，富余 3 册，判在轨。
    @Test
    fun `pace on track when baseline covers remaining books`() {
        val host = hostWith(baseline = 40)
        assertTrue(host.state().onTrack)
        assertEquals(3, host.state().slackBooks)
        assertEquals(1, host.stats().reached)
    }

    // 边界 · 已读超目标：缺口归 0，每日页数 0，富余非负。
    @Test
    fun `finished beyond goal clamps need books to zero`() {
        val host = hostWith(goal = 8, finished = 12)
        assertEquals(0, host.state().needBooks)
        assertEquals(0, host.state().pagesPerDay)
        assertTrue(host.state().onTrack)
    }

    // 边界 · 剩余天数为 0 且无缺口：不在失败态，在轨成立。
    @Test
    fun `zero days with no need stays ready`() {
        val host = hostWith(goal = 5, finished = 5, days = 0)
        assertEquals(GoalpaceStage.Ready, host.stage())
        assertTrue(host.state().onTrack)
        assertEquals(0, host.state().pagesPerDay)
    }

    // 边界 · 剩余天数为 0 仍有缺口：进入 Failed，每日页数记 0。
    @Test
    fun `zero days with need enters failed stage`() {
        val host = hostWith(goal = 12, finished = 3, days = 0)
        assertEquals(GoalpaceStage.Failed, host.stage())
        assertEquals(0, host.state().pagesPerDay)
        assertEquals(-9, host.state().slackBooks)
        assertEquals(1, host.stats().failed)
    }

    // 边界 · 页数向上取整：300 页 / 7 天 = 43 页每天，不向下抹零。
    @Test
    fun `daily pages rounded up not down`() {
        val host = hostWith(goal = 4, finished = 3, days = 7, pagesBook = 300, baseline = 0)
        assertEquals(43, host.state().pagesPerDay)
    }

    // 非法 · 目标册数为负：整次设定驳回，目标保持 null。
    @Test
    fun `negative goal rejected invalid`() {
        val host = GoalpaceHost()
        val result = host.accept(GoalpaceEvent.SetTarget(PaceTarget(-1, 0, 30, 300, 20)))
        assertEquals(GoalpaceMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertNull(host.state().target)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · Refresh 已读册数为负：快照不变，计 invalid。
    @Test
    fun `refresh negative finished rejected invalid`() {
        val host = hostWith()
        val result = host.accept(GoalpaceEvent.Refresh(-2, 80))
        assertEquals(GoalpaceMark.INVALID, result.mark)
        assertEquals(3, host.state().target!!.finishedBooks)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 未设目标即 Refresh：被驳回，计 rejected。
    @Test
    fun `refresh before target rejected`() {
        val host = GoalpaceHost()
        val result = host.accept(GoalpaceEvent.Refresh(2, 60))
        assertEquals(GoalpaceMark.REJECTED, result.mark)
        assertEquals(0, host.state().needBooks)
        assertEquals(1, host.stats().rejected)
    }

    // 边界 · 目标册数超上界钳到 500，计 clamped，状态降为 Degraded。
    @Test
    fun `goal above max clamped and degraded`() {
        val host = GoalpaceHost()
        host.accept(GoalpaceEvent.SetTarget(PaceTarget(600, 0, 90, 300, 20)))
        assertEquals(500, host.state().target!!.goalBooks)
        assertEquals(1, host.stats().clamped)
        assertEquals(GoalpaceStage.Degraded, host.stage())
    }

    // 边界 · 剩余天数超上界钳到 366。
    @Test
    fun `days above max clamped`() {
        val host = hostWith(days = 500)
        assertEquals(366, host.state().target!!.remainingDays)
        assertEquals(1, host.stats().clamped)
    }

    // 正例 · Refresh 合法更新已读与剩余天数，配速随之重算。
    @Test
    fun `refresh legal updates pace`() {
        val host = hostWith(goal = 12, finished = 3, days = 90)
        host.accept(GoalpaceEvent.Refresh(6, 60))
        assertEquals(6, host.state().target!!.finishedBooks)
        assertEquals(6, host.state().needBooks)
        assertEquals(30, host.state().pagesPerDay)
    }

    // 正例 · Reset 回到未设目标初始态；累计统计不清零。
    @Test
    fun `reset clears target while stats retained`() {
        val host = hostWith()
        host.accept(GoalpaceEvent.Reset)
        assertNull(host.state().target)
        assertEquals(GoalpaceStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith()
        val stats = host.stats()
        assertFalse(GoalpaceStats.Empty === stats)
        assertFalse(stats.snapshot().containsKey("slackBooks"))
        assertTrue(stats.snapshot().containsKey("reached"))
        assertEquals(0, GoalpaceStats.Empty.snapshot()["failed"])
    }

    // 边界 · 册均页数超上界钳到两千。
    @Test
    fun `pages per book above max clamped`() {
        val host = hostWith(pagesBook = 3000)
        assertEquals(2000, host.state().target!!.pagesPerBook)
        assertEquals(1, host.stats().clamped)
    }

    // 边界 · 每日页数整除时不额外进位。
    @Test
    fun `daily pages exact division rounds without extra`() {
        val host = hostWith(goal = 4, finished = 3, days = 100, pagesBook = 300, baseline = 0)
        assertEquals(3, host.state().pagesPerDay)
    }
}
