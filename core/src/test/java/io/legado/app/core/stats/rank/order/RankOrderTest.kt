package io.legado.app.core.stats.rank.order

import io.legado.app.core.stats.rank.agg.BookStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * order 子包单测：三档排序、时刻 / 书 id 两层兜底、Top 截断、并列同名次口径与全序可复现。
 * 纯 JVM；只用 org.junit；时间用纪元毫秒常量，不读系统钟。编译与执行留待云端 CI。
 */
class RankOrderTest {

    private fun stat(
        bookId: String,
        chars: Long,
        ms: Long,
        progress: Int,
        readMs: Long,
        name: String = bookId,
    ) = BookStat.create(bookId, name, chars, ms, readMs, progress)

    // ---- 三档排序 ----

    @Test
    fun `读数档按累计字数降序`() {
        val low = stat("b1", 100, 1_000L, 30, 0L)
        val high = stat("b2", 200, 1_000L, 30, 0L)
        val sorted = RankOrder.sorted(listOf(low, high), RankKey.CHARS)
        assertEquals("b2", sorted.first().bookId)
        assertEquals(200L, sorted.first().totalChars)
    }

    @Test
    fun `时长档按累计毫秒降序`() {
        val low = stat("b1", 100, 1_000L, 30, 0L)
        val high = stat("b2", 100, 5_000L, 30, 0L)
        val sorted = RankOrder.sorted(listOf(low, high), RankKey.DURATION_MS)
        assertEquals("b2", sorted.first().bookId)
        assertEquals(5_000L, sorted.first().totalMs)
    }

    @Test
    fun `进度档按百分比降序`() {
        val low = stat("b1", 100, 1_000L, 30, 0L)
        val high = stat("b2", 100, 1_000L, 90, 0L)
        val sorted = RankOrder.sorted(listOf(low, high), RankKey.PROGRESS)
        assertEquals("b2", sorted.first().bookId)
        assertEquals(90, sorted.first().progress)
    }

    // ---- 两层兜底 ----

    @Test
    fun `主档并列最后阅读时刻新者靠前`() {
        val older = stat("b1", 100, 1_000L, 30, 1_000L)
        val newer = stat("b2", 100, 1_000L, 30, 2_000L)
        val sorted = RankOrder.sorted(listOf(older, newer), RankKey.CHARS)
        assertEquals("b2", sorted.first().bookId)
    }

    @Test
    fun `时刻仍并列按书 id 字典序兜底`() {
        val b = stat("b", 100, 1_000L, 30, 1_000L)
        val a = stat("a", 100, 1_000L, 30, 1_000L)
        val sorted = RankOrder.sorted(listOf(b, a), RankKey.CHARS)
        assertEquals("a", sorted.first().bookId)
    }

    // ---- RankTop ----

    @Test
    fun `Top 取 N 为零返空`() {
        val list = listOf(stat("b1", 100, 1_000L, 30, 0L))
        assertTrue(RankTop.top(list, 0).isEmpty())
    }

    @Test
    fun `Top 取负 N 返空`() {
        val list = listOf(stat("b1", 100, 1_000L, 30, 0L))
        assertTrue(RankTop.top(list, -3).isEmpty())
    }

    @Test
    fun `榜单不足 N 条全给不补空位`() {
        val list = listOf(stat("b1", 100, 1_000L, 30, 0L), stat("b2", 90, 1_000L, 20, 0L))
        assertEquals(2, RankTop.top(list, 5).size)
    }

    @Test
    fun `榜单多于 N 条截断到 N`() {
        val list = (1..5).map { stat("b$it", 100L - it, 1_000L, it, 0L) }
        assertEquals(3, RankTop.top(list, 3).size)
    }

    // ---- RankTie 并列口径 ----

    @Test
    fun `并列同名次两本并列第一其后第三`() {
        val tied1 = stat("b1", 200, 1_000L, 30, 0L)
        val tied2 = stat("b2", 200, 1_000L, 30, 0L)
        val third = stat("b3", 100, 1_000L, 30, 0L)
        val ranked = RankTie.assign(listOf(tied1, tied2, third), RankKey.CHARS)
        assertEquals(1, ranked[0].rank)
        assertEquals(1, ranked[1].rank)
        assertEquals(3, ranked[2].rank)
    }

    // ---- 全序可复现 ----

    @Test
    fun `同一输入两次排序结果一致`() {
        val list = listOf(
            stat("b3", 100, 1_000L, 30, 3_000L),
            stat("b1", 200, 1_000L, 30, 1_000L),
            stat("b2", 200, 1_000L, 30, 2_000L),
        )
        val first = RankOrder.sorted(list, RankKey.CHARS)
        val second = RankOrder.sorted(list, RankKey.CHARS)
        assertEquals(first.map { it.bookId }, second.map { it.bookId })
    }

    @Test
    fun `空列表排序返空`() {
        assertTrue(RankOrder.sorted(emptyList(), RankKey.CHARS).isEmpty())
    }
}
