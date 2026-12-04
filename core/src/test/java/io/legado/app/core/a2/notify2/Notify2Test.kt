package io.legado.app.core.a2.notify2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * notify2 三件（NotifyRule2 / NotifyDedup2 / NotifyStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：到期三态判定；窗口去重；静音时段；已投递抑制；
 * 宽限收口；跨零点静音；跨书不合并；统计计数对账。
 */
class Notify2Test {

    private fun item(id: String, book: String, kind: NotifyKind2, dueAt: Long) =
        NotifyItem2(id = id, book = book, kind = kind, dueAt = dueAt, title = "t")

    /** 正常：未到到期时刻判 PENDING。 */
    @Test
    fun pendingBeforeDue() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertEquals(NotifyDue2.PENDING, NotifyDueEvaluator2.evaluate(item, now = 500))
    }

    /** 正常：到达到期时刻判 DUE。 */
    @Test
    fun dueAtThreshold() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertEquals(NotifyDue2.DUE, NotifyDueEvaluator2.evaluate(item, now = 1000))
    }

    /** 正常：超出宽限判 OVERDUE。 */
    @Test
    fun overdueAfterGrace() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertEquals(NotifyDue2.OVERDUE, NotifyDueEvaluator2.evaluate(item, now = 2000, graceMillis = 100))
    }

    /** 正常：DUE 与 OVERDUE 都算可投递。 */
    @Test
    fun dueIsDeliverable() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertTrue(NotifyDueEvaluator2.isDue(item, now = 1000))
        assertFalse(NotifyDueEvaluator2.isDue(item, now = 500))
    }

    /** 正常：窗口内同书同类合并为一条。 */
    @Test
    fun dedupMergesWithinWindow() {
        val items = listOf(
            item("n1", "书A", NotifyKind2.UPDATE_AVAILABLE, 1000),
            item("n2", "书A", NotifyKind2.UPDATE_AVAILABLE, 1050),
        )
        val result = NotifyDedup2.dedupWindow(items, windowMillis = 200)
        assertEquals(1, result.kept.size)
        assertEquals(1, result.mergedCount)
    }

    /** 边界：窗口外不合并。 */
    @Test
    fun dedupKeepsOutsideWindow() {
        val items = listOf(
            item("n1", "书A", NotifyKind2.UPDATE_AVAILABLE, 1000),
            item("n2", "书A", NotifyKind2.UPDATE_AVAILABLE, 1500),
        )
        val result = NotifyDedup2.dedupWindow(items, windowMillis = 200)
        assertEquals(2, result.kept.size)
        assertEquals(0, result.mergedCount)
    }

    /** 正常：合并后保留最早到期的那条。 */
    @Test
    fun dedupKeepsEarliestDue() {
        val items = listOf(
            item("n1", "书A", NotifyKind2.UPDATE_AVAILABLE, 1200),
            item("n2", "书A", NotifyKind2.UPDATE_AVAILABLE, 1000),
        )
        val result = NotifyDedup2.dedupWindow(items, windowMillis = 200)
        assertEquals(1000, result.kept.first().dueAt)
    }

    /** 正常：落在静音时段内返回 true。 */
    @Test
    fun inMuteWindowWithinRange() {
        assertTrue(NotifyDedup2.inMuteWindow(23 * 60, 22 * 60, 24 * 60))
    }

    /** 正常：已投递条目被抑制。 */
    @Test
    fun alreadyDeliveredSuppressed() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertTrue(NotifyDedup2.alreadyDelivered(item, setOf("n1")))
        assertFalse(NotifyDedup2.alreadyDelivered(item, setOf("n2")))
    }

    /** 正常：Recorder 按到期态累计，快照对账一致。 */
    @Test
    fun recorderCountsDueAndOverdue() {
        val recorder = NotifyStatsRecorder()
        recorder.recordDue(NotifyDue2.DUE)
        recorder.recordDue(NotifyDue2.OVERDUE)
        recorder.recordDue(NotifyDue2.PENDING)
        recorder.recordMerged(2)
        recorder.recordSuppressed(1)
        val stats = recorder.snapshot()
        assertEquals(1, stats.dueCount)
        assertEquals(1, stats.overdueCount)
        assertEquals(2, stats.dedupMergedCount)
        assertEquals(1, stats.suppressedCount)
    }

    /** 边界：宽限内仍算 DUE，不记 OVERDUE。 */
    @Test
    fun withinGraceStillDue() {
        val item = item("n1", "书A", NotifyKind2.REMINDER, 1000)
        assertEquals(NotifyDue2.DUE, NotifyDueEvaluator2.evaluate(item, now = 1050, graceMillis = 100))
    }

    /** 边界：跨零点静音时段覆盖夜间两侧。 */
    @Test
    fun crossMidnightMuteWindow() {
        assertTrue(NotifyDedup2.inMuteWindow(1 * 60, 23 * 60, 2 * 60))
        assertFalse(NotifyDedup2.inMuteWindow(12 * 60, 23 * 60, 2 * 60))
    }

    /** 边界：不同书同类不进同一去重组。 */
    @Test
    fun differentBookNotMerged() {
        val items = listOf(
            item("n1", "书A", NotifyKind2.UPDATE_AVAILABLE, 1000),
            item("n2", "书B", NotifyKind2.UPDATE_AVAILABLE, 1010),
        )
        val result = NotifyDedup2.dedupWindow(items, windowMillis = 200)
        assertEquals(2, result.kept.size)
    }

    /** 非法：空清单去重返空表，合并数归零。 */
    @Test
    fun emptyItemsDedupEmpty() {
        val result = NotifyDedup2.dedupWindow(emptyList(), windowMillis = 200)
        assertTrue(result.kept.isEmpty())
        assertEquals(0, result.mergedCount)
    }

    /** 非法：静音起止相等视为不静音。 */
    @Test
    fun equalMuteBoundsNotMuted() {
        assertFalse(NotifyDedup2.inMuteWindow(12 * 60, 22 * 60, 22 * 60))
    }
}
