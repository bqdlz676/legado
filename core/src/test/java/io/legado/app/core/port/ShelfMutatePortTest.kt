package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfMutatePort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住软删 / 撤销 / 提交口径、5s 窗口常量与字段单位；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class ShelfMutatePortTest {

    /** 内存桩：bookId → 删除态；ticketId → 票据；可注入当前毫秒以验证窗口超时。 */
    private class FakeShelfMutate : ShelfMutatePort {
        val states = LinkedHashMap<String, DeleteState>()
        val tickets = LinkedHashMap<String, DeletionTicket>()
        var nowMs: Long = 0L
        private var seq = 0

        override fun softDelete(bookId: String): DeletionTicket {
            seq += 1
            val ticket = DeletionTicket(
                ticketId = "t-$seq",
                bookId = bookId,
                deletedAtMs = nowMs,
                undoDeadlineMs = nowMs + ShelfMutatePolicy.UNDO_WINDOW_MS,
            )
            tickets[ticket.ticketId] = ticket
            states[bookId] = DeleteState.SOFT_DELETED
            return ticket
        }

        override fun undoDelete(ticketId: String): Boolean {
            val ticket = tickets[ticketId] ?: return false
            if (nowMs > ticket.undoDeadlineMs) return false
            states[ticket.bookId] = DeleteState.ACTIVE
            tickets.remove(ticketId)
            return true
        }

        override fun commitDelete(bookId: String) {
            states[bookId] = DeleteState.COMMITTED
        }

        override fun stateOf(bookId: String): DeleteState =
            states[bookId] ?: DeleteState.ACTIVE
    }

    // ---- 正常口径 ----

    @Test
    fun `softDelete marks entry soft deleted`() {
        val port = FakeShelfMutate()
        port.softDelete("book-1")
        assertEquals(DeleteState.SOFT_DELETED, port.stateOf("book-1"))
    }

    @Test
    fun `ticket bookId roundtrips through softDelete`() {
        val port = FakeShelfMutate()
        val ticket = port.softDelete("book-2")
        assertEquals("book-2", ticket.bookId)
    }

    @Test
    fun `undo within window restores active state`() {
        val port = FakeShelfMutate()
        port.nowMs = 1_700_000_000_000L
        val ticket = port.softDelete("book-3")
        port.nowMs = 1_700_000_002_000L
        assertTrue(port.undoDelete(ticket.ticketId))
        assertEquals(DeleteState.ACTIVE, port.stateOf("book-3"))
    }

    @Test
    fun `commitDelete marks entry committed`() {
        val port = FakeShelfMutate()
        port.softDelete("book-4")
        port.commitDelete("book-4")
        assertEquals(DeleteState.COMMITTED, port.stateOf("book-4"))
    }

    @Test
    fun `deletion states are isolated per bookId`() {
        val port = FakeShelfMutate()
        port.softDelete("book-A")
        port.commitDelete("book-B")
        assertEquals(DeleteState.SOFT_DELETED, port.stateOf("book-A"))
        assertEquals(DeleteState.COMMITTED, port.stateOf("book-B"))
    }

    // ---- 边界口径 ----

    @Test
    fun `undo unknown ticket returns false`() {
        val port = FakeShelfMutate()
        assertFalse(port.undoDelete("ghost-ticket"))
    }

    @Test
    fun `undo after deadline returns false`() {
        val port = FakeShelfMutate()
        port.nowMs = 1_700_000_000_000L
        val ticket = port.softDelete("book-5")
        port.nowMs = 1_700_000_005_001L
        assertFalse(port.undoDelete(ticket.ticketId))
        assertEquals(DeleteState.SOFT_DELETED, port.stateOf("book-5"))
    }

    @Test
    fun `softDelete again keeps the latest ticket`() {
        val port = FakeShelfMutate()
        port.softDelete("book-6")
        val second = port.softDelete("book-6")
        assertEquals(2, port.tickets.size)
        assertEquals("book-6", second.bookId)
    }

    @Test
    fun `stateOf unknown book returns active fallback`() {
        val port = FakeShelfMutate()
        assertEquals(DeleteState.ACTIVE, port.stateOf("ghost-book"))
    }

    @Test
    fun `commit unknown book marks committed without throwing`() {
        val port = FakeShelfMutate()
        port.commitDelete("ghost-book")
        assertEquals(DeleteState.COMMITTED, port.stateOf("ghost-book"))
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `undo window constant is five thousand millis`() {
        assertEquals(5_000L, ShelfMutatePolicy.UNDO_WINDOW_MS)
    }

    @Test
    fun `undo deadline equals deletedAt plus window`() {
        val port = FakeShelfMutate()
        port.nowMs = 1_700_000_000_123L
        val ticket = port.softDelete("book-7")
        assertEquals(1_700_000_005_123L, ticket.undoDeadlineMs)
    }

    @Test
    fun `ticket positional order is ticketId bookId deletedAtMs undoDeadlineMs`() {
        val ticket = DeletionTicket("t-1", "p", 7_000L, 12_000L)
        assertEquals("t-1", ticket.ticketId)
        assertEquals("p", ticket.bookId)
        assertEquals(7_000L, ticket.deletedAtMs)
        assertEquals(12_000L, ticket.undoDeadlineMs)
    }

    @Test
    fun `timestamps keep epoch millis not seconds`() {
        val port = FakeShelfMutate()
        port.nowMs = 1_700_000_000_123L
        val ticket = port.softDelete("book-8")
        assertTrue(ticket.deletedAtMs > 1_700_000_000_000L)
        assertTrue(ticket.undoDeadlineMs > 1_700_000_000_000L)
    }

    @Test
    fun `softDelete takes single bookId argument and echoes it back`() {
        val port = FakeShelfMutate()
        val ticket = port.softDelete("book-9")
        assertEquals("book-9", ticket.bookId)
    }
}
