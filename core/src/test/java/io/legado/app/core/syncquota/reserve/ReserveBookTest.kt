package io.legado.app.core.syncquota.reserve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预占台账层单测（纯 JVM，只用 org.junit）。
 * 覆盖：预占登记、提交转正、重复提交幂等、主动释放、超时回收、按类型统计、未命中分支。
 */
class ReserveBookTest {

    // —— 预占 ——

    @Test
    fun `hold registers held token with derived expiry`() {
        val (book, result) = ReserveBook.empty().hold("t1", "bookmark", 3, 1000L, 5000L)

        assertTrue(result is ReserveResult.Held)
        val token = (result as ReserveResult.Held).token
        assertEquals(ReserveState.Held, token.state)
        assertEquals(6000L, token.expiresAtMs)
        assertEquals(3, token.count)
        assertEquals("bookmark", token.kind)
        assertEquals(3, book.heldCount())
    }

    // —— 提交 ——

    @Test
    fun `commit transitions held to committed`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 1000L, 5000L)
        val (book, result) = held.commit("t1", 1200L)

        assertTrue(result is ReserveResult.Committed)
        assertEquals(ReserveState.Committed, (result as ReserveResult.Committed).token.state)
        assertEquals(0, book.heldCount())
    }

    @Test
    fun `repeat commit is idempotent`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 1000L, 5000L)
        val (committed, first) = held.commit("t1", 1200L)
        assertTrue(first is ReserveResult.Committed)

        val (book, second) = committed.commit("t1", 1300L)
        assertTrue(second is ReserveResult.AlreadyCommitted)
        assertEquals(ReserveState.Committed, book.tokenOf("t1")!!.state)
    }

    // —— 释放 ——

    @Test
    fun `release returns held quota`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 1000L, 5000L)
        val (book, result) = held.release("t1", 1200L)

        assertTrue(result is ReserveResult.Released)
        assertEquals(ReserveState.Released, (result as ReserveResult.Released).token.state)
        assertEquals(0, book.heldCount())
    }

    @Test
    fun `release non held token rejected`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 1000L, 5000L)
        val (committed, _) = held.commit("t1", 1200L)

        val (_, result) = committed.release("t1", 1300L)
        assertTrue(result is ReserveResult.NotFound)
        assertTrue((result as ReserveResult.NotFound).reason.isNotEmpty())
    }

    // —— 冲突与未命中 ——

    @Test
    fun `duplicate hold id rejected`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 1000L, 5000L)
        val (_, result) = held.hold("t1", "note", 1, 1100L, 5000L)

        assertTrue(result is ReserveResult.NotFound)
    }

    @Test
    fun `unknown token commit and release are not found`() {
        val book = ReserveBook.empty()
        assertTrue(book.commit("nope", 1000L).second is ReserveResult.NotFound)
        assertTrue(book.release("nope", 1000L).second is ReserveResult.NotFound)
    }

    // —— 超时回收 ——

    @Test
    fun `sweep recycles expired held only`() {
        val (held, _) = ReserveBook.empty()
            .hold("t1", "note", 2, 0L, 1000L)
            .let { it.first.hold("t2", "note", 4, 0L, 10000L) }

        val (book, expired) = held.sweepExpired(5000L)
        assertEquals(1, expired.size)
        assertEquals(ReserveState.Expired, book.tokenOf("t1")!!.state)
        assertEquals(ReserveState.Held, book.tokenOf("t2")!!.state)
    }

    @Test
    fun `commit expired token is not promoted`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 0L, 1000L)
        val (book, result) = held.commit("t1", 5000L)

        assertTrue(result is ReserveResult.Expired)
        assertEquals(ReserveState.Expired, book.tokenOf("t1")!!.state)
    }

    @Test
    fun `release expired token recycles instead of releasing`() {
        val (held, _) = ReserveBook.empty().hold("t1", "note", 2, 0L, 1000L)
        val (book, result) = held.release("t1", 5000L)

        assertTrue(result is ReserveResult.Expired)
        assertEquals(ReserveState.Expired, book.tokenOf("t1")!!.state)
    }

    // —— 统计 ——

    @Test
    fun `held count filters by kind`() {
        val (held, _) = ReserveBook.empty().hold("a", "bookmark", 2, 0L, 5000L)
        val (book, _) = held.hold("b", "note", 4, 0L, 5000L)

        assertEquals(2, book.heldCount("bookmark"))
        assertEquals(4, book.heldCount("note"))
        assertEquals(6, book.heldCount())
    }

    @Test
    fun `empty book holds nothing`() {
        assertEquals(0, ReserveBook.empty().heldCount())
    }
}
