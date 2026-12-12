package io.legado.app.core.a2.badge2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * badge2 三件（BadgeState2 / BadgeStack2 / BadgeStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：进度三态判定；出版维度判定；叠加主角标与次级；
 * 同状态去重；优先级降序；越界进度夹取；空栈收口；统计计数对账。
 */
class Badge2Test {

    /** 正常：进度 0 判未读。 */
    @Test
    fun readingUnreadAtZero() {
        assertEquals(BookState2.UNREAD, BadgeResolver2.resolveReading(0.0))
    }

    /** 正常：进度过半判在读。 */
    @Test
    fun readingInProgress() {
        assertEquals(BookState2.READING, BadgeResolver2.resolveReading(0.5))
    }

    /** 正常：进度 1 判已读。 */
    @Test
    fun readingDoneAtFull() {
        assertEquals(BookState2.READ, BadgeResolver2.resolveReading(1.0))
    }

    /** 正常：连载标记判连载。 */
    @Test
    fun publishingSerializing() {
        assertEquals(BookState2.SERIALIZING, BadgeResolver2.resolvePublishing(true, false))
    }

    /** 正常：完结标记判完结。 */
    @Test
    fun publishingCompleted() {
        assertEquals(BookState2.COMPLETED, BadgeResolver2.resolvePublishing(false, true))
    }

    /** 边界：连载与完结同真时取连载。 */
    @Test
    fun publishingBothTruePrefersSerializing() {
        assertEquals(BookState2.SERIALIZING, BadgeResolver2.resolvePublishing(true, true))
    }

    /** 正常：叠加后阅读态居主角标，出版态入次级。 */
    @Test
    fun stackReadingPrimaryPublishingSecondary() {
        val stack = BadgeStacker2.stack(BookState2.READING, BookState2.SERIALIZING)
        assertEquals(BookState2.READING, stack.primary?.state)
        assertEquals(1, stack.secondary.size)
        assertEquals(BookState2.SERIALIZING, stack.secondary.first().state)
    }

    /** 正常：批量叠加最高优先级居主角标。 */
    @Test
    fun stackAllHighestPriorityPrimary() {
        val stack = BadgeStacker2.stackAll(listOf(BookState2.UNREAD, BookState2.COMPLETED))
        assertEquals(BookState2.COMPLETED, stack.primary?.state)
        assertEquals(BookState2.UNREAD, stack.secondary.first().state)
    }

    /** 边界：同状态在批量叠加中去重。 */
    @Test
    fun stackAllDeduplicatesSameState() {
        val stack = BadgeStacker2.stackAll(listOf(BookState2.READING, BookState2.READING))
        assertEquals(1, stack.all().size)
    }

    /** 正常：Recorder 按状态累计，快照对账一致。 */
    @Test
    fun recorderCountsByState() {
        val recorder = BadgeStatsRecorder()
        recorder.recordBadge(BookState2.UNREAD)
        recorder.recordBadge(BookState2.READING)
        recorder.recordBadge(BookState2.READING)
        recorder.recordStack(BadgeStacker2.stack(BookState2.READING, BookState2.SERIALIZING))
        val stats = recorder.snapshot()
        // byState 为 Long 计数表：缺桶按 0 对账；用 Long 字面量避免 Int/Long 装箱后对象不等。
        assertEquals(1L, stats.byState[BookState2.UNREAD] ?: 0L)
        assertEquals(2L, stats.byState[BookState2.READING] ?: 0L)
        assertEquals(1, stats.stackedCount)
    }

    /** 边界：负进度夹取到未读，不抛。 */
    @Test
    fun negativeProgressClampedToUnread() {
        assertEquals(BookState2.UNREAD, BadgeResolver2.resolveReading(-0.4))
    }

    /** 边界：超 1 进度夹取到已读，不抛。 */
    @Test
    fun overfullProgressClampedToRead() {
        assertEquals(BookState2.READ, BadgeResolver2.resolveReading(1.7))
    }

    /** 非法：无任何状态时返空栈，主角标为 null。 */
    @Test
    fun emptyStackPrimaryNull() {
        val stack = BadgeStacker2.stack(null, null)
        assertNull(stack.primary)
        assertTrue(stack.secondary.isEmpty())
    }

    /** 正常：次级按优先级降序排列。 */
    @Test
    fun secondarySortedByPriorityDesc() {
        val stack = BadgeStacker2.stackAll(
            listOf(BookState2.UNREAD, BookState2.COMPLETED, BookState2.SERIALIZING),
        )
        assertEquals(BookState2.COMPLETED, stack.primary?.state)
        assertEquals(BookState2.SERIALIZING, stack.secondary.first().state)
    }

    /** 非法：阅读态与出版态同真时，出版态不重复进次级。 */
    @Test
    fun sameStateNotDuplicatedInSecondary() {
        val stack = BadgeStacker2.stack(BookState2.COMPLETED, BookState2.COMPLETED)
        assertEquals(BookState2.COMPLETED, stack.primary?.state)
        assertTrue(stack.secondary.isEmpty())
    }
}
