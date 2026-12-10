package io.legado.app.core.host.progressguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读进度守卫单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 时钟由 Host 构造器注入，全部用固定 nowMs，不读系统钟；测试框架仅 org.junit。
 */
class ProgressGuardTest {

    private val nowMs: Long = 10_000L

    private fun host() = ProgressGuardHost(nowMs)

    private fun prog(bookId: String, chapter: Int, page: Int, atMs: Long, percent: Float = 0.5f) =
        ReadingProgress(bookId = bookId, chapter = chapter, pageInChapter = page, percent = percent, updatedAtMs = atMs)

    @Test
    fun `first submit for a book is accepted and recorded`() {
        val h = host()
        val d = h.submit(prog("b1", chapter = 0, page = 5, atMs = 100))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
        assertEquals(prog("b1", 0, 5, 100), h.current("b1"))
    }

    @Test
    fun `same spot resubmit is idempotent and refreshes timestamp`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 100))
        val d = h.submit(prog("b1", 0, 5, atMs = 200, percent = 0.6f))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
        val current = h.current("b1")
        assertEquals(200L, current!!.updatedAtMs)
        assertEquals(0.6f, current.percent, 1e-6f)
    }

    @Test
    fun `earlier timestamp than last record is rejected stale`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        val d = h.submit(prog("b1", 0, 6, atMs = 400))
        assertFalse(d.accept)
        assertEquals(GuardReason.Stale, d.reason)
        // 被拒后表内记录保持原样
        assertEquals(500L, h.current("b1")!!.updatedAtMs)
        assertEquals(5, h.current("b1")!!.pageInChapter)
    }

    @Test
    fun `one page back within tolerance is accepted`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        val d = h.submit(prog("b1", 0, 4, atMs = 600))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
        assertEquals(4, h.current("b1")!!.pageInChapter)
    }

    @Test
    fun `two pages back in same chapter is rejected regress`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        val d = h.submit(prog("b1", 0, 3, atMs = 600))
        assertFalse(d.accept)
        assertEquals(GuardReason.Regress, d.reason)
        assertEquals(5, h.current("b1")!!.pageInChapter)
    }

    @Test
    fun `future stamped beyond tolerance is rejected`() {
        val h = host()
        val future = nowMs + ProgressGuardHost.FUTURE_TOLERANCE_MS + 1L
        val d = h.submit(prog("b1", 0, 0, atMs = future))
        assertFalse(d.accept)
        assertEquals(GuardReason.FutureStamped, d.reason)
        assertNull(h.current("b1"))
    }

    @Test
    fun `timestamp exactly at tolerance boundary is accepted`() {
        val h = host()
        val boundary = nowMs + ProgressGuardHost.FUTURE_TOLERANCE_MS
        val d = h.submit(prog("b1", 0, 0, atMs = boundary))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
    }

    @Test
    fun `blank book id is rejected no book`() {
        val h = host()
        val empty = h.submit(prog("", 0, 0, atMs = 100))
        val blank = h.submit(prog("   ", 0, 0, atMs = 100))
        assertFalse(empty.accept)
        assertEquals(GuardReason.NoBook, empty.reason)
        assertFalse(blank.accept)
        assertEquals(GuardReason.NoBook, blank.reason)
        assertTrue(h.snapshot().isEmpty())
    }

    @Test
    fun `current hits recorded book`() {
        val h = host()
        h.submit(prog("b1", 2, 7, atMs = 300))
        assertEquals(prog("b1", 2, 7, 300), h.current("b1"))
    }

    @Test
    fun `current misses unknown book returns null`() {
        val h = host()
        h.submit(prog("b1", 0, 1, atMs = 100))
        assertNull(h.current("ghost"))
    }

    @Test
    fun `force overwrites record bypassing guard`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        h.force(prog("b1", 0, 2, atMs = 50))
        val current = h.current("b1")
        assertEquals(2, current!!.pageInChapter)
        assertEquals(50L, current.updatedAtMs)
    }

    @Test
    fun `force ignores blank book id`() {
        val h = host()
        h.force(prog("   ", 0, 0, atMs = 50))
        assertTrue(h.snapshot().isEmpty())
    }

    @Test
    fun `snapshot returns an immutable copy unaffected by later submits`() {
        val h = host()
        h.submit(prog("b1", 0, 1, atMs = 100))
        val snap = h.snapshot()
        assertEquals(1, snap.size)
        h.submit(prog("b2", 0, 2, atMs = 200))
        // 旧快照不随内部表增长
        assertEquals(1, snap.size)
        assertEquals(2, h.snapshot().size)
    }

    @Test
    fun `stats count four buckets`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 100)) // Ok
        h.submit(prog("b1", 0, 6, atMs = 90)) // Stale
        h.submit(prog("b1", 0, 3, atMs = 200)) // Regress
        h.submit(prog("b2", 0, 0, atMs = nowMs + ProgressGuardHost.FUTURE_TOLERANCE_MS + 1L)) // Future
        val s = h.stats.snapshot()
        assertEquals(1, s.accepted)
        assertEquals(1, s.stale)
        assertEquals(1, s.regress)
        assertEquals(1, s.future)
    }

    @Test
    fun `stats merge sums buckets and empty is identity`() {
        val a = ProgressGuardStats.Empty
            .bump(GuardDecision(true, GuardReason.Ok))
            .bump(GuardDecision(false, GuardReason.Stale))
        val b = ProgressGuardStats.Empty
            .bump(GuardDecision(false, GuardReason.Regress))
            .bump(GuardDecision(false, GuardReason.FutureStamped))
        val m = a.merge(b)
        assertEquals(GuardStatsSnapshot(1, 1, 1, 1), m.snapshot())
        // 单位元：Empty 两侧合并均还原原值
        assertEquals(a.snapshot(), ProgressGuardStats.Empty.merge(a).snapshot())
        assertEquals(a.snapshot(), a.merge(ProgressGuardStats.Empty).snapshot())
    }

    @Test
    fun `cross chapter back to earlier chapter is rejected regress`() {
        val h = host()
        h.submit(prog("b1", chapter = 2, page = 1, atMs = 500))
        val d = h.submit(prog("b1", chapter = 1, page = 0, atMs = 600))
        assertFalse(d.accept)
        assertEquals(GuardReason.Regress, d.reason)
        assertEquals(2, h.current("b1")!!.chapter)
    }

    @Test
    fun `forward move in same chapter is accepted`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        val d = h.submit(prog("b1", 0, 6, atMs = 600))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
    }

    @Test
    fun `no book submission does not enter the four buckets`() {
        val h = host()
        h.submit(prog("", 0, 0, atMs = 100))
        val s = h.stats.snapshot()
        assertEquals(0, s.accepted)
        assertEquals(0, s.stale)
        assertEquals(0, s.regress)
        assertEquals(0, s.future)
    }

    @Test
    fun `equal timestamp does not reject as stale`() {
        val h = host()
        h.submit(prog("b1", 0, 5, atMs = 500))
        val d = h.submit(prog("b1", 0, 6, atMs = 500))
        assertTrue(d.accept)
        assertEquals(GuardReason.Ok, d.reason)
    }
}
