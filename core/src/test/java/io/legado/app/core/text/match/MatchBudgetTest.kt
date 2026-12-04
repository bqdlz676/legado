package io.legado.app.core.text.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MatchBudget] 预算单测：命中上限截断、软时限标记、计数器不抛异常、新建计数器幂等。
 */
class MatchBudgetTest {

    /** 命中数到上限即 shouldStop，未到不触发。 */
    @Test
    fun `hit cap stops after configured count`() {
        val budget = MatchBudget(maxHits = 3, softLimitMillis = Long.MAX_VALUE)
        val tracker = budget.newTracker()
        repeat(3) {
            assertFalse(tracker.shouldStop())
            tracker.noteHit()
        }
        assertTrue(tracker.shouldStop())
        tracker.markTruncated()
        assertTrue(tracker.truncated)
        assertEquals(3, tracker.hits)
    }

    /** 默认值：上限 2000、软时限 50ms，与规格口径一致。 */
    @Test
    fun `defaults match spec`() {
        assertEquals(2_000, MatchBudget.Default.maxHits)
        assertEquals(50L, MatchBudget.Default.softLimitMillis)
    }

    /** 软时限到点即停；极短时限下第一条命中前就可能收手，不卡死不抛。 */
    @Test
    fun `soft time limit stops without throwing`() {
        val budget = MatchBudget(maxHits = 10_000, softLimitMillis = 0)
        val tracker = budget.newTracker()
        assertTrue(tracker.shouldStop())
        tracker.markTruncated()
        assertTrue(tracker.truncated)
    }

    /** 每趟扫描新建计数器：两趟互不串味。 */
    @Test
    fun `trackers are per scan independent`() {
        val budget = MatchBudget(maxHits = 1, softLimitMillis = Long.MAX_VALUE)
        val first = budget.newTracker()
        first.noteHit()
        val second = budget.newTracker()
        assertFalse(second.shouldStop())
        assertEquals(0, second.hits)
    }

    /** 未超预算时 truncated 恒 false；重复 markTruncated 幂等。 */
    @Test
    fun `truncated flag stays false under budget`() {
        val tracker = MatchBudget(maxHits = 5, softLimitMillis = Long.MAX_VALUE).newTracker()
        tracker.noteHit()
        assertFalse(tracker.truncated)
        tracker.markTruncated()
        tracker.markTruncated()
        assertTrue(tracker.truncated)
    }
}
