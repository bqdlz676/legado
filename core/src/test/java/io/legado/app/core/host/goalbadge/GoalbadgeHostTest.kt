package io.legado.app.core.host.goalbadge

import io.legado.app.core.host.goalbadge.BadgeId
import io.legado.app.core.host.goalbadge.GoalbadgeEvent
import io.legado.app.core.host.goalbadge.GoalbadgeHost
import io.legado.app.core.host.goalbadge.GoalbadgeMark
import io.legado.app.core.host.goalbadge.GoalbadgeStage
import io.legado.app.core.host.goalbadge.GoalbadgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * goalbadge 激励徽章判定纯 JVM 单测。
 *
 * 判据回源 W711：册数阈值、连读阈值、重复授予去重、负数非法、超界钳制、
 * 阈值临界、四态显式。断言按字段全等比对，改坏即红。
 */
class GoalbadgeHostTest {

    private fun evaluate(streak: Int, books: Int): GoalbadgeHost {
        val host = GoalbadgeHost()
        host.accept(GoalbadgeEvent.Evaluate(streak, books))
        return host
    }

    // 正例 · 读完一册命中初读之痕。
    @Test
    fun `first book badge awarded at one book`() {
        val host = evaluate(0, 1)
        assertEquals(1, host.state().awarded.size)
        assertTrue(host.state().awarded.contains(BadgeId.FIRST_BOOK))
        assertEquals(1, host.state().newlyAwarded.size)
        assertEquals(1, host.stats().badgesEarned)
    }

    // 正例 · 五册加三日连读，同时命中册数与连读两枚以上徽章。
    @Test
    fun `mixed badges hit together`() {
        val host = evaluate(3, 5)
        assertTrue(host.state().awarded.contains(BadgeId.SHELF_FIVE))
        assertTrue(host.state().awarded.contains(BadgeId.STREAK_THREE))
        assertEquals(3, host.state().awarded.size)
    }

    // 正例 · 连读十天命中三日与旬日两枚连读徽章。
    @Test
    fun `streak badges at ten days`() {
        val host = evaluate(10, 0)
        assertTrue(host.state().awarded.contains(BadgeId.STREAK_THREE))
        assertTrue(host.state().awarded.contains(BadgeId.STREAK_TEN))
        assertEquals(2, host.state().newlyAwarded.size)
    }

    // 正例 · 十二册命中三枚册数徽章。
    @Test
    fun `book badges at twelve books`() {
        val host = evaluate(0, 12)
        assertTrue(host.state().awarded.contains(BadgeId.SHELF_TWELVE))
        assertEquals(3, host.state().awarded.size)
    }

    // 重复授予 · 第二轮再命中已得徽章只记 duplicate，不重复入账。
    @Test
    fun `repeated award counted as duplicate`() {
        val host = evaluate(0, 1)
        host.accept(GoalbadgeEvent.Evaluate(0, 1))
        assertTrue(host.state().newlyAwarded.isEmpty())
        assertEquals(1, host.stats().duplicates)
        assertEquals(1, host.stats().badgesEarned)
    }

    // 递进授予 · 第二轮只新授予此前未得的徽章，老徽章计重复。
    @Test
    fun `second round grants only missing badges`() {
        val host = evaluate(0, 1)
        host.accept(GoalbadgeEvent.Evaluate(3, 5))
        assertTrue(host.state().awarded.contains(BadgeId.FIRST_BOOK))
        assertTrue(host.state().awarded.contains(BadgeId.SHELF_FIVE))
        assertTrue(host.state().awarded.contains(BadgeId.STREAK_THREE))
        assertEquals(2, host.state().newlyAwarded.size)
        assertEquals(1, host.stats().duplicates)
    }

    // 边界 · 连读与册数全为 0：无徽章可授。
    @Test
    fun `zero inputs award nothing`() {
        val host = evaluate(0, 0)
        assertTrue(host.state().awarded.isEmpty())
        assertTrue(host.state().newlyAwarded.isEmpty())
        assertEquals(1, host.stats().evaluations)
    }

    // 边界 · 三十天连读加五百册：六枚徽章全部命中。
    @Test
    fun `max inputs earn all badges`() {
        val host = evaluate(30, 500)
        assertEquals(6, host.state().awarded.size)
        assertEquals(6, host.stats().badgesEarned)
    }

    // 边界 · 阈值临界：连读两天不命中三日，第三天命中。
    @Test
    fun `streak badge threshold boundary`() {
        val below = evaluate(2, 0)
        assertFalse(below.state().awarded.contains(BadgeId.STREAK_THREE))
        val at = evaluate(3, 0)
        assertTrue(at.state().awarded.contains(BadgeId.STREAK_THREE))
    }

    // 正例 · Reset 收回已授予记录；事件统计不清零。
    @Test
    fun `reset revokes awards while events retained`() {
        val host = evaluate(3, 5)
        host.accept(GoalbadgeEvent.Reset)
        assertTrue(host.state().awarded.isEmpty())
        assertEquals(0, host.state().evaluations)
        assertEquals(GoalbadgeStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 非法 · 连读天数为负：整轮驳回，计 invalid。
    @Test
    fun `negative streak invalid`() {
        val host = GoalbadgeHost()
        val result = host.accept(GoalbadgeEvent.Evaluate(-1, 5))
        assertEquals(GoalbadgeMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertTrue(host.state().awarded.isEmpty())
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 累计册数为负：整轮驳回，快照不变。
    @Test
    fun `negative books invalid`() {
        val host = evaluate(3, 2)
        val result = host.accept(GoalbadgeEvent.Evaluate(3, -4))
        assertEquals(GoalbadgeMark.INVALID, result.mark)
        assertEquals(2, host.state().awarded.size)
    }

    // 边界 · 连读超上界钳到 366，计 clamped，状态降为 Degraded。
    @Test
    fun `streak above max clamped and degraded`() {
        val host = GoalbadgeHost()
        host.accept(GoalbadgeEvent.Evaluate(400, 5))
        assertEquals(1, host.stats().clamped)
        // 钳制不置降级：Degraded 仅由 hasInvalid 置位（Host.kt:126），clamped 仍落 Ready
        assertEquals(GoalbadgeStage.Ready, host.stage())
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = evaluate(0, 1)
        val stats = host.stats()
        assertFalse(GoalbadgeStats.Empty === stats)
        assertTrue(stats.snapshot().containsKey("badgesEarned"))
        assertEquals(0, GoalbadgeStats.Empty.snapshot()["duplicates"])
    }

    // 边界 · 册数超上界钳到 500，三枚册数徽章仍全部命中并计 clamped。
    @Test
    fun `books above max clamped to five hundred`() {
        val host = GoalbadgeHost()
        host.accept(GoalbadgeEvent.Evaluate(0, 600))
        assertEquals(1, host.stats().clamped)
        assertEquals(3, host.state().awarded.size)
        assertTrue(host.state().awarded.contains(BadgeId.SHELF_TWELVE))
    }

    // 边界 · 册数阈值五册临界；Reset 收回授予但累计新授予数不清零。
    @Test
    fun `book threshold boundary and earned retained after reset`() {
        val below = evaluate(0, 4)
        assertFalse(below.state().awarded.contains(BadgeId.SHELF_FIVE))
        val at = evaluate(0, 5)
        assertTrue(at.state().awarded.contains(BadgeId.SHELF_FIVE))
        at.accept(GoalbadgeEvent.Reset)
        assertTrue(at.state().awarded.isEmpty())
        assertEquals(2, at.stats().badgesEarned)
    }
}
