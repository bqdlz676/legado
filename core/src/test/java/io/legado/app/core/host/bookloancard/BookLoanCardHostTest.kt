package io.legado.app.core.host.bookloancard

import io.legado.app.core.host.bookloancard.BookLoanCardEvent
import io.legado.app.core.host.bookloancard.BookLoanCardHost
import io.legado.app.core.host.bookloancard.BookLoanCardMark
import io.legado.app.core.host.bookloancard.BookLoanCardStage
import io.legado.app.core.host.bookloancard.BookLoanCardStats
import io.legado.app.core.host.bookloancard.LoanRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bookloancard 借书卡片状态机纯 JVM 单测。
 *
 * 判据回源派单 W-419 §A：脏数据丢弃、逾期降序、归还驳回、同键取新、
 * 借阅人兜底、四态显式。断言按字段全等比对，改坏即红。
 */
class BookLoanCardHostTest {

    private fun record(
        bookKey: String,
        borrower: String = "张三",
        outMs: Long = 1000L,
        dueMs: Long = 2000L,
        returnedMs: Long? = null,
    ): LoanRecord = LoanRecord(bookKey, borrower, outMs, dueMs, returnedMs)

    // §A 判据①：dueMs 早于 outMs 的脏数据丢弃，计 dropped，不进快照。
    @Test
    fun `dirty record due before out is dropped`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"), record("k2", outMs = 3000L, dueMs = 2000L))))
        assertEquals(1, host.state().records.size)
        assertEquals("k1", host.state().records.first().bookKey)
        assertEquals(1, host.stats().dropped)
    }

    // §A 判据②：未归还且 nowMs > dueMs 计入逾期列表。
    @Test
    fun `overdue record appears in overdue sorted`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", dueMs = 2000L))))
        host.accept(BookLoanCardEvent.SetNow(3000L))
        assertEquals(1, host.overdueSorted().size)
        assertEquals("k1", host.overdueSorted().first().bookKey)
        assertEquals(1, host.stats().overdue)
    }

    // §A 判据②：已归还记录不计逾期。
    @Test
    fun `returned record is not overdue`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", returnedMs = 1500L))))
        host.accept(BookLoanCardEvent.SetNow(3000L))
        assertTrue(host.overdueSorted().isEmpty())
        assertEquals(0, host.stats().overdue)
    }

    // §A 判据②：逾期列表按 (nowMs - dueMs) 降序，逾期更久者在前。
    @Test
    fun `overdue sorted by overdue duration descending`() {
        val host = BookLoanCardHost()
        host.accept(
            BookLoanCardEvent.DataReady(
                listOf(
                    record("fresh", dueMs = 2900L),
                    record("stale", dueMs = 1000L),
                ),
            ),
        )
        host.accept(BookLoanCardEvent.SetNow(3000L))
        val sorted = host.overdueSorted()
        assertEquals(2, sorted.size)
        assertEquals("stale", sorted.first().bookKey)
        assertEquals("fresh", sorted.last().bookKey)
    }

    // §A 判据③：MarkReturned 对不存在的 bookKey 被拒，计 rejected。
    @Test
    fun `mark returned unknown key rejected`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        val result = host.accept(BookLoanCardEvent.MarkReturned("missing", 4000L))
        assertEquals(BookLoanCardMark.REJECTED, result.mark)
        assertEquals(1, host.stats().rejected)
    }

    // §A 判据③：对已归还记录再次归还被拒，计 rejected。
    @Test
    fun `mark returned already returned rejected`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", returnedMs = 1500L))))
        val result = host.accept(BookLoanCardEvent.MarkReturned("k1", 4000L))
        assertEquals(BookLoanCardMark.REJECTED, result.mark)
        assertEquals(1, host.stats().rejected)
    }

    // §A 判据③：存在且未归还的键归还成功，写入 returnedMs。
    @Test
    fun `mark returned active record succeeds`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        val result = host.accept(BookLoanCardEvent.MarkReturned("k1", 4000L))
        assertEquals(BookLoanCardMark.OK, result.mark)
        assertEquals(4000L, host.state().records.first().returnedMs)
    }

    // §A 判据④：同 bookKey 多条记录保留借出时间最新者，计 overwrite。
    @Test
    fun `duplicate key keeps latest out time`() {
        val host = BookLoanCardHost()
        host.accept(
            BookLoanCardEvent.DataReady(
                listOf(
                    record("k1", outMs = 1000L, dueMs = 2000L),
                    record("k1", outMs = 1800L, dueMs = 2600L),
                ),
            ),
        )
        assertEquals(1, host.state().records.size)
        assertEquals(1800L, host.state().records.first().outMs)
        assertEquals(2600L, host.state().records.first().dueMs)
        assertEquals(1, host.stats().overwrite)
    }

    // §A 判据⑤：borrower 空白兜底为「未登记」，计 filled。
    @Test
    fun `blank borrower filled with fallback`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", borrower = "   "))))
        assertEquals("未登记", host.state().records.first().borrower)
        assertEquals(1, host.stats().filled)
    }

    // §A 判据⑥：无记录为 Empty；脏数据 / 归一 / 兜底任一发生进 Degraded。
    @Test
    fun `stage empty ready and degraded`() {
        val fresh = BookLoanCardHost()
        assertEquals(BookLoanCardStage.Empty, fresh.stage())
        val ready = BookLoanCardHost()
        ready.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        assertEquals(BookLoanCardStage.Ready, ready.stage())
        val degraded = BookLoanCardHost()
        degraded.accept(BookLoanCardEvent.DataReady(listOf(record("k1", borrower = ""))))
        assertEquals(BookLoanCardStage.Degraded, degraded.stage())
    }

    // §A 判据⑥：SetNow 推进参照时刻，逾期口径随之重算。
    @Test
    fun `set now recomputes overdue`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", dueMs = 2000L))))
        host.accept(BookLoanCardEvent.SetNow(1500L))
        assertTrue(host.overdueSorted().isEmpty())
        host.accept(BookLoanCardEvent.SetNow(2500L))
        assertEquals(1, host.overdueSorted().size)
    }

    // §A 判据⑥：Reset 回到空快照；累计统计不清零。
    @Test
    fun `reset clears records while stats retained`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        host.accept(BookLoanCardEvent.MarkReturned("k1", 4000L))
        host.accept(BookLoanCardEvent.Reset)
        assertTrue(host.state().records.isEmpty())
        assertEquals(0, host.state().nowMs)
        assertTrue(host.stats().events >= 3)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        val stats = host.stats()
        assertFalse(BookLoanCardStats.Empty === stats)
        assertEquals(0, BookLoanCardStats.Empty.snapshot()["dropped"])
        assertTrue(stats.snapshot().containsKey("overwrite"))
        assertTrue(stats.snapshot().containsKey("filled"))
        assertNull(BookLoanCardStats.Empty.snapshot()["nope"])
    }

    @Test
    fun `clean ready run counters all zero except events`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"))))
        val stats = host.stats()
        assertEquals(1, stats.events)
        assertEquals(0, stats.dropped)
        assertEquals(0, stats.overwrite)
        assertEquals(0, stats.filled)
        assertEquals(0, stats.overdue)
        assertEquals(BookLoanCardStage.Ready, host.stage())
    }

    @Test
    fun `nowMs equal dueMs is not overdue by strict boundary`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1", dueMs = 2000L))))
        host.accept(BookLoanCardEvent.SetNow(2000L))
        assertTrue(host.overdueSorted().isEmpty())
        assertEquals(0, host.stats().overdue)
    }

    @Test
    fun `mixed batch drops duplicates and fills borrower`() {
        val host = BookLoanCardHost()
        host.accept(
            BookLoanCardEvent.DataReady(
                listOf(
                    record("dirty", outMs = 2000L, dueMs = 1000L),
                    record("k1", outMs = 1000L, dueMs = 2000L),
                    record("k1", outMs = 1500L, dueMs = 2500L),
                    record("k2", borrower = "   "),
                ),
            ),
        )
        val stats = host.stats()
        assertEquals(1, stats.dropped)
        assertEquals(1, stats.overwrite)
        assertEquals(1, stats.filled)
        assertEquals(2, host.state().records.size)
        assertEquals(BookLoanCardStage.Degraded, host.stage())
        assertEquals(1, stats.snapshot()["events"])
    }

    @Test
    fun `reset retains accumulated counters`() {
        val host = BookLoanCardHost()
        host.accept(BookLoanCardEvent.DataReady(listOf(record("k1"), record("d", outMs = 2000L, dueMs = 1000L))))
        host.accept(BookLoanCardEvent.MarkReturned("missing", 4000L))
        host.accept(BookLoanCardEvent.Reset)
        assertTrue(host.state().records.isEmpty())
        assertEquals(0, host.state().nowMs)
        assertEquals(3, host.stats().events)
        assertEquals(1, host.stats().rejected)
        assertEquals(1, host.stats().dropped)
    }
}
