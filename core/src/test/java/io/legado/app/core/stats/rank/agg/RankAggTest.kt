package io.legado.app.core.stats.rank.agg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * agg 子包单测：同书合并、非法读数忽略、同日取最大、异常留痕、总量封顶与钳制口径。
 * 纯 JVM；只用 org.junit；时间一律用纪元毫秒常量构造，不读系统钟。编译与执行留待云端 CI。
 */
class RankAggTest {

    private companion object {
        /** 一日毫秒数。 */
        const val DAY: Long = 86_400_000L
    }

    private fun read(
        bookId: String,
        bookName: String,
        chars: Int,
        durationMs: Long,
        progress: Int,
        readMs: Long,
    ) = BookRead(bookId, bookName, chars, durationMs, progress, readMs)

    // ---- BookAgg 同书合并 ----

    @Test
    fun `同书两条读数累加`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b1", "甲", 50, 2_000L, 70, 2_000L))
        val stats = agg.stats()
        assertEquals(1, stats.size)
        assertEquals(150L, stats.first().totalChars)
    }

    @Test
    fun `同书两条时长累加`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b1", "甲", 50, 2_000L, 70, 2_000L))
        assertEquals(3_000L, agg.stats().first().totalMs)
    }

    @Test
    fun `同书最后阅读时刻取较晚者`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b1", "甲", 50, 2_000L, 70, 2_000L))
        assertEquals(2_000L, agg.stats().first().lastReadMs)
    }

    @Test
    fun `同书进度取最晚一条`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b1", "甲", 50, 2_000L, 70, 2_000L))
        assertEquals(70, agg.stats().first().progress)
    }

    @Test
    fun `未知书各自建条`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b2", "乙", 80, 1_000L, 20, 1_000L))
        assertEquals(2, agg.stats().size)
    }

    @Test
    fun `零读数整条忽略不建条`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 0, 1_000L, 30, 1_000L))
        assertTrue(agg.stats().isEmpty())
    }

    @Test
    fun `负读数整条忽略不建条`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", -5, 1_000L, 30, 1_000L))
        assertTrue(agg.stats().isEmpty())
    }

    @Test
    fun `书名快照只留首见名不被覆盖`() {
        val agg = BookAgg()
        agg.add(read("b1", "甲", 100, 1_000L, 30, 1_000L))
        agg.add(read("b1", "乙", 50, 2_000L, 70, 2_000L))
        assertEquals("甲", agg.stats().first().bookName)
    }

    // ---- AggFold 同日取最大 / 跨日累加 ----

    @Test
    fun `同日重复取最大不叠加`() {
        val stats = AggFold.fold(
            listOf(
                read("b1", "甲", 100, 1_000L, 30, 0L),
                read("b1", "甲", 200, 2_000L, 70, 3_600_000L),
            ),
        )
        assertEquals(1, stats.size)
        assertEquals(200L, stats.first().totalChars)
    }

    @Test
    fun `跨日日最大值再累加`() {
        val stats = AggFold.fold(
            listOf(
                read("b1", "甲", 100, 1_000L, 30, 0L),
                read("b1", "甲", 100, 1_000L, 60, DAY),
            ),
        )
        assertEquals(200L, stats.first().totalChars)
        assertEquals(2_000L, stats.first().totalMs)
    }

    @Test
    fun `空输入折叠返空列表`() {
        assertTrue(AggFold.fold(emptyList()).isEmpty())
    }

    // ---- AggGuard 异常留痕与封顶 ----

    @Test
    fun `单次字数超上限判异常留痕并拒绝`() {
        val guard = AggGuard(maxSingleChars = 100)
        val kept = guard.inspect(read("b1", "甲", 200, 1_000L, 30, 0L))
        assertNull(kept)
        assertEquals(1, guard.traces.size)
        assertEquals(AggGuard.REASON_OVERFLOW_CHARS, guard.traces.first().reason)
    }

    @Test
    fun `负读数留痕拒绝`() {
        val guard = AggGuard()
        assertNull(guard.inspect(read("b1", "甲", -3, 1_000L, 30, 0L)))
        assertEquals(AggGuard.REASON_NEGATIVE, guard.traces.first().reason)
    }

    @Test
    fun `总量封顶钳到单书上限`() {
        val guard = AggGuard(maxTotalChars = 500L, maxTotalMs = 5_000L)
        val stat = BookStat.create("b1", "甲", 9_999L, 99_999L, 1_000L, 80)
        val capped = guard.cap(stat)
        assertEquals(500L, capped.totalChars)
        assertEquals(5_000L, capped.totalMs)
    }

    // ---- BookStat 钳制 ----

    @Test
    fun `负值钳零进度钳到零百区间`() {
        val stat = BookStat.create("b1", "甲", -5L, -3L, 1_000L, 150)
        assertEquals(0L, stat.totalChars)
        assertEquals(0L, stat.totalMs)
        assertEquals(100, stat.progress)
        val low = BookStat.create("b1", "甲", 1L, 1L, 1_000L, -10)
        assertEquals(0, low.progress)
    }
}
