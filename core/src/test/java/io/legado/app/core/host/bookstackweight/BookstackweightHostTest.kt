// 文件：BookstackweightHostTest.kt
// 职责：双权重排序口径验收；覆盖两套方案切换、TopK、贡献分解、空态、截零与幂等。
package io.legado.app.core.host.bookstackweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排序 Host 验收集。
 * 为什么归一化断言给容差：段得分与贡献均为浮点折算，比较时留 1e-9 误差。
 */
class BookstackweightHostTest {

    private val host = BookstackweightHost()

    // 均衡方案下按总分降序排列
    @Test
    fun `均衡方案按总分降序`() {
        val entries = listOf(
            BookstackweightEntry("a", "紫阳书院", 100, 2000),
            BookstackweightEntry("b", "白鹿洞", 50, 5000),
            BookstackweightEntry("c", "岳麓", 80, 1000)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertTrue(result.valid)
        assertEquals(listOf("b", "a", "c"), result.scores.map { it.id })
    }

    // 藏书优先方案抬高藏书分量，次序相对均衡方案发生翻转
    @Test
    fun `藏书优先方案改变次序`() {
        val entries = listOf(
            BookstackweightEntry("x", "席多藏少", 100, 100),
            BookstackweightEntry("y", "席少藏多", 10, 1000)
        )
        val balanced = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        val bookFirst = host.rank(entries, BookstackweightScheme.BOOK_FIRST, 10)
        assertEquals("x", balanced.scores.first().id)
        assertEquals("y", bookFirst.scores.first().id)
    }

    // TopK 截取条数不超过条目数
    @Test
    fun `TopK按条数截取`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 10, 10),
            BookstackweightEntry("b", "乙", 20, 20),
            BookstackweightEntry("c", "丙", 30, 30)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 2)
        assertEquals(2, result.topK)
        assertEquals(2, result.scores.size)
    }

    // 逐条贡献分解：座席段占比与藏书段占比之和为 1
    @Test
    fun `两段占比之和归一`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 100, 2000),
            BookstackweightEntry("b", "乙", 50, 5000)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        result.scores.forEach { score ->
            assertEquals(1.0, score.seatShare + score.bookShare, 1e-9)
        }
    }

    // 空列表回空结果对象，不抛异常
    @Test
    fun `空列表回空结果`() {
        val result = host.rank(emptyList(), BookstackweightScheme.BALANCED, 10)
        assertEquals(BookstackweightIssue.EMPTY_ENTRIES, result.issueCode)
        assertTrue(result.scores.isEmpty())
    }

    // 负席数截零，不进入最大值统计
    @Test
    fun `负席数截零`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", -30, 100),
            BookstackweightEntry("b", "乙", 20, 100)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(0, result.scores.first { it.id == "a" }.seats)
    }

    // 负藏书截零
    @Test
    fun `负藏书截零`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 20, -50),
            BookstackweightEntry("b", "乙", 20, 100)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(0, result.scores.first { it.id == "a" }.books)
    }

    // 幂等：同一批条目两次排序，名次与总分一致
    @Test
    fun `重复排序结果一致`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 100, 2000),
            BookstackweightEntry("b", "乙", 50, 5000)
        )
        val first = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        val second = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(first.scores.map { it.id }, second.scores.map { it.id })
        assertEquals(first.scores.first().total, second.scores.first().total, 1e-9)
    }

    // 同分次序：席数多者在前
    @Test
    fun `同分按席数降序`() {
        val entries = listOf(
            BookstackweightEntry("p", "席多", 60, 600),
            BookstackweightEntry("q", "席少", 40, 900)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals("p", result.scores.first().id)
    }

    // 席数藏书皆同分时按名称升序
    @Test
    fun `同分同席按名称升序`() {
        val entries = listOf(
            BookstackweightEntry("b", "乙", 30, 300),
            BookstackweightEntry("a", "甲", 30, 300)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        // 同分同席按名称码点升序：乙 U+4E59 < 甲 U+7532，故“乙”(id b) 在前（Host:164-169 thenBy { it.name }）
        assertEquals("b", result.scores.first().id)
    }

    // 组内最大席数条目座席段得分为 1
    @Test
    fun `最大席数段得分归一`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 100, 100),
            BookstackweightEntry("b", "乙", 40, 200)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(1.0, result.scores.first { it.id == "a" }.seatScore, 1e-9)
    }

    // 单条目排序仍可回明细，名次为 1
    @Test
    fun `单条目排名次为一`() {
        val entries = listOf(BookstackweightEntry("a", "甲", 10, 10))
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(1, result.scores.first().rank)
    }

    // 结果记录所用方案名
    @Test
    fun `结果记录方案名`() {
        val entries = listOf(BookstackweightEntry("a", "甲", 10, 10))
        val result = host.rank(entries, BookstackweightScheme.BOOK_FIRST, 10)
        assertEquals("藏书优先", result.schemeLabel)
    }

    // TopK 非正时回默认条数口径
    @Test
    fun `TopK非正回默认`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 10, 10),
            BookstackweightEntry("b", "乙", 20, 20)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 0)
        assertTrue(result.topK >= BookstackweightEntry.MIN_TOP_K)
        assertEquals(2, result.scores.size)
    }

    // 整组皆零时总分为 0，两段占比记 0 不除零
    @Test
    fun `皆零条目占比记零`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 0, 0),
            BookstackweightEntry("b", "乙", 0, 0)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        result.scores.forEach { score ->
            assertEquals(0.0, score.total, 1e-9)
            assertEquals(0.0, score.seatShare, 1e-9)
            assertEquals(0.0, score.bookShare, 1e-9)
        }
    }

    // 藏书优先方案下座席段贡献为三成权重乘段得分
    @Test
    fun `藏书优先段加权正确`() {
        val entries = listOf(BookstackweightEntry("a", "甲", 100, 100))
        val result = host.rank(entries, BookstackweightScheme.BOOK_FIRST, 10)
        val score = result.scores.first()
        assertEquals(0.3 * 1.0, score.seatContrib, 1e-9)
        assertEquals(0.7 * 1.0, score.bookContrib, 1e-9)
    }

    // 超上限计数截断到录入上限
    @Test
    fun `超上限计数截断`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", Int.MAX_VALUE, Int.MAX_VALUE)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(BookstackweightEntry.MAX_COUNT, result.scores.first().seats)
    }

    @Test
    fun `topK larger than entries falls back to entry count`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", 10, 10),
            BookstackweightEntry("b", "乙", 20, 20),
            BookstackweightEntry("c", "丙", 30, 30)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(3, result.topK)
        assertEquals(3, result.scores.size)
        assertEquals(3, result.entryCount)
    }

    @Test
    fun `clamped count records truncated entry`() {
        val entries = listOf(
            BookstackweightEntry("a", "甲", -30, 100),
            BookstackweightEntry("b", "乙", 20, 100)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(1, result.clampedCount)
    }

    @Test
    fun `leader count covers both segment winners`() {
        val entries = listOf(
            BookstackweightEntry("a", "席首", 100, 10),
            BookstackweightEntry("b", "藏首", 10, 100)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals(2, result.leaderCount)
    }

    @Test
    fun `entry label classifies empty and seat-only`() {
        val entries = listOf(
            BookstackweightEntry("a", "空", 0, 0),
            BookstackweightEntry("b", "席", 10, 0)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals("席藏俱无", result.scores.first { it.id == "a" }.entryLabel)
        assertEquals("有席无藏", result.scores.first { it.id == "b" }.entryLabel)
    }

    @Test
    fun `grade high for full score and weak for empty`() {
        val full = host.rank(
            listOf(BookstackweightEntry("a", "甲", 100, 100)),
            BookstackweightScheme.BALANCED, 10
        )
        assertEquals("优", full.scores.first().grade)
        val empty = host.rank(
            listOf(BookstackweightEntry("b", "乙", 0, 0)),
            BookstackweightScheme.BALANCED, 10
        )
        assertEquals("弱", empty.scores.first().grade)
    }

    @Test
    fun `entry labels cover both equipped and book-only`() {
        val entries = listOf(
            BookstackweightEntry("a", "俱", 10, 20),
            BookstackweightEntry("b", "藏", 0, 30)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertEquals("席藏俱备", result.scores.first { it.id == "a" }.entryLabel)
        assertEquals("有藏无席", result.scores.first { it.id == "b" }.entryLabel)
    }

    @Test
    fun `balanced split lands middle grade`() {
        val entries = listOf(
            BookstackweightEntry("a", "席", 100, 0),
            BookstackweightEntry("b", "藏", 0, 100)
        )
        val result = host.rank(entries, BookstackweightScheme.BALANCED, 10)
        assertTrue(result.scores.all { it.grade == "中" })
    }
}
