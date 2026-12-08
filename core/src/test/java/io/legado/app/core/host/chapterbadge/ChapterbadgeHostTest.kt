package io.legado.app.core.host.chapterbadge

import io.legado.app.core.host.chapterbadge.BadgeStateBadge
import io.legado.app.core.host.chapterbadge.ChapterbadgeEvent
import io.legado.app.core.host.chapterbadge.ChapterbadgeHost
import io.legado.app.core.host.chapterbadge.ChapterbadgeMark
import io.legado.app.core.host.chapterbadge.ChapterbadgeStage
import io.legado.app.core.host.chapterbadge.ChapterbadgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节徽标状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapterbadgeHostTest {

    private fun hostWithBadges(vararg badges: BadgeStateBadge): ChapterbadgeHost {
        val h = ChapterbadgeHost()
        h.dispatch(ChapterbadgeEvent.DataReady(badges.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with empty summary`() {
        val h = ChapterbadgeHost()
        assertEquals(ChapterbadgeStage.Empty, h.stage)
        assertEquals("", h.state.summary)
        assertTrue(h.state.badges.isEmpty())
    }

    @Test
    fun `clean majority summary picks leading status`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "已读", false),
            BadgeStateBadge(1, "已读", false),
            BadgeStateBadge(2, "已读", false),
            BadgeStateBadge(3, "在读", false),
        )
        assertEquals(ChapterbadgeStage.Ready, h.stage)
        assertEquals("已读", h.state.summary)
    }

    @Test
    fun `unknown status falls back to unread and counts invalid`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "看不懂", false),
            BadgeStateBadge(1, "未读", false),
        )
        assertEquals("未读", h.state.badges[0].status)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ChapterbadgeStage.Degraded, h.stage)
        assertEquals(ChapterbadgeMark.INVALID, h.lastMark)
    }

    @Test
    fun `annotated badge is counted and marked annotated`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "在读", true),
            BadgeStateBadge(1, "已读", false),
        )
        assertEquals(1, h.stats.annotatedCount)
        assertTrue(h.state.badges[0].annotated)
        assertEquals(ChapterbadgeMark.ANNOTATED, h.lastMark)
    }

    @Test
    fun `tie between reading and read resolves to reading`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "在读", false),
            BadgeStateBadge(1, "在读", false),
            BadgeStateBadge(2, "已读", false),
            BadgeStateBadge(3, "已读", false),
        )
        assertEquals("在读", h.state.summary)
        assertEquals(1, h.stats.tieCount)
        assertEquals(ChapterbadgeMark.TIE, h.lastMark)
    }

    @Test
    fun `tie between read and unread resolves to read`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "已读", false),
            BadgeStateBadge(1, "已读", false),
            BadgeStateBadge(2, "未读", false),
            BadgeStateBadge(3, "未读", false),
        )
        assertEquals("已读", h.state.summary)
        assertEquals(1, h.stats.tieCount)
    }

    @Test
    fun `negative index badge is dropped and counted`() {
        val h = hostWithBadges(
            BadgeStateBadge(-1, "已读", false),
            BadgeStateBadge(0, "未读", false),
        )
        assertEquals(1, h.state.badges.size)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(ChapterbadgeMark.DROPPED, h.lastMark)
    }

    @Test
    fun `over three hundred badges keep first three hundred and count trimmed`() {
        val h = ChapterbadgeHost()
        val list = List(301) { BadgeStateBadge(it, "已读", false) }
        h.dispatch(ChapterbadgeEvent.DataReady(list))
        assertEquals(300, h.state.badges.size)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(0, h.state.badges[0].index)
        assertEquals(299, h.state.badges[299].index)
        assertEquals(ChapterbadgeMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `empty chapter list is rejected`() {
        val h = ChapterbadgeHost()
        h.dispatch(ChapterbadgeEvent.DataReady(emptyList()))
        assertEquals(ChapterbadgeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ChapterbadgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `all negative badges land empty`() {
        val h = hostWithBadges(
            BadgeStateBadge(-2, "已读", false),
            BadgeStateBadge(-1, "未读", false),
        )
        assertTrue(h.state.badges.isEmpty())
        assertEquals(2, h.stats.droppedCount)
        assertEquals(ChapterbadgeStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "已读", false),
            BadgeStateBadge(1, "在读", false),
        )
        h.dispatch(ChapterbadgeEvent.Reset)
        assertEquals(ChapterbadgeStage.Empty, h.stage)
        assertTrue(h.state.badges.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithBadges(
            BadgeStateBadge(-1, "已读", false),
            BadgeStateBadge(0, "瞎写", true),
        )
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["droppedCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["annotatedCount"])
        val emptySnap = ChapterbadgeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `second data ready replaces prior badges and summary`() {
        val h = hostWithBadges(
            BadgeStateBadge(0, "在读", false),
            BadgeStateBadge(1, "在读", false),
        )
        assertEquals("在读", h.state.summary)
        h.dispatch(ChapterbadgeEvent.DataReady(listOf(BadgeStateBadge(2, "未读", false))))
        assertEquals(1, h.state.badges.size)
        assertEquals("未读", h.state.summary)
    }

    @Test
    fun `annotated flag survives normalization`() {
        val h = hostWithBadges(BadgeStateBadge(0, "乱码", true))
        assertEquals("未读", h.state.badges[0].status)
        assertTrue(h.state.badges[0].annotated)
        assertEquals(1, h.stats.annotatedCount)
    }

    @Test
    fun `mixed invalid dropped and annotated all count`() {
        val h = hostWithBadges(
            BadgeStateBadge(-1, "已读", false),
            BadgeStateBadge(0, "乱码", true),
            BadgeStateBadge(1, "未读", false),
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(1, h.stats.annotatedCount)
        assertEquals(2, h.state.badges.size)
    }

    @Test
    fun `reset keeps success count but clears badges and summary`() {
        val h = hostWithBadges(BadgeStateBadge(0, "已读", false))
        h.dispatch(ChapterbadgeEvent.Reset)
        assertEquals(1, h.stats.successCount)
        assertTrue(h.state.badges.isEmpty())
        assertEquals("", h.state.summary)
    }

    @Test
    fun `clean batch snapshot marks success and zero rejected`() {
        val h = hostWithBadges(BadgeStateBadge(0, "已读", false))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `degraded latch survives later clean batch`() {
        val h = hostWithBadges(BadgeStateBadge(0, "乱码", false))
        h.dispatch(ChapterbadgeEvent.DataReady(listOf(BadgeStateBadge(1, "已读", false))))
        assertEquals(ChapterbadgeStage.Degraded, h.stage)
    }

    @Test
    fun `empty ready after ready increments rejected and empties badges`() {
        val h = hostWithBadges(BadgeStateBadge(0, "已读", false))
        h.dispatch(ChapterbadgeEvent.DataReady(emptyList()))
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.badges.isEmpty())
        assertEquals("", h.state.summary)
    }
}
