package io.legado.app.core.backup.verify.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * index 包单测：索引登记摘除、条件过滤（空条件 / 区间 / 阈值 / 颠倒区间）、稳定排序。
 *
 * 纯 JVM，只用 org.junit；时间一律由入参给死，不读系统时钟。
 */
class BackupIndexQuerySortTest {

    /** 夹具快捷构造可检索条目。 */
    private fun entry(
        bookId: String,
        title: String,
        chapterCount: Int = 10,
        createdAtMs: Long = 1000L,
        volumeIndex: Int = 0,
        sizeBytes: Long = 2048L,
    ) = BackupEntry(
        bookId = bookId,
        title = title,
        chapterCount = chapterCount,
        createdAtMs = createdAtMs,
        volumeIndex = volumeIndex,
        sizeBytes = sizeBytes,
    )

    // —— 索引登记与摘除 ——

    @Test
    fun `登记后按书 id 回查`() {
        val index = BackupIndex()
        val one = entry("b1", "史记", createdAtMs = 1000L)
        assertTrue(index.add(one))
        assertEquals(1, index.byBookId("b1").size)
        assertEquals("史记", index.byBookId("b1")[0].title)
    }

    @Test
    fun `all 汇总两书全部条目`() {
        val index = BackupIndex()
        index.add(entry("b1", "甲书"))
        index.add(entry("b2", "乙书"))
        assertEquals(2, index.all().size)
        assertEquals(2, index.size())
        assertFalse(index.isEmpty())
    }

    @Test
    fun `摘除已存在条目返回 true 且不再在册`() {
        val index = BackupIndex()
        val one = entry("b1", "甲书")
        index.add(one)
        assertTrue(index.remove(one))
        assertEquals(0, index.byBookId("b1").size)
        assertTrue(index.isEmpty())
    }

    @Test
    fun `摘除不存在条目返回 false`() {
        val index = BackupIndex()
        index.add(entry("b1", "甲书"))
        assertFalse(index.remove(entry("b2", "乙书")))
        assertEquals(1, index.size())
    }

    @Test
    fun `完全相同条目重复登记幂等`() {
        val index = BackupIndex()
        val one = entry("b1", "甲书", createdAtMs = 1000L, sizeBytes = 2048L)
        assertTrue(index.add(one))
        assertFalse(index.add(one))
        assertEquals(1, index.size())
    }

    @Test
    fun `按书 id 整桶摘除并返回被摘除条目`() {
        val index = BackupIndex()
        index.add(entry("b1", "甲书", createdAtMs = 1000L))
        index.add(entry("b1", "甲书", createdAtMs = 2000L))
        index.add(entry("b2", "乙书"))
        val removed = index.removeByBookId("b1")
        assertEquals(2, removed.size)
        assertEquals(1, index.size())
        assertTrue(index.byBookId("b1").isEmpty())
    }

    // —— 查询条件：空条件与各维度过滤 ——

    @Test
    fun `空条件匹配全部条目`() {
        val list = listOf(entry("b1", "甲书"), entry("b2", "乙书"))
        assertEquals(2, IndexQuery.ALL.filter(list).size)
        assertTrue(IndexQuery.ALL.matches(list[0]))
    }

    @Test
    fun `按书 id 过滤`() {
        val list = listOf(entry("b1", "甲书"), entry("b2", "乙书"))
        val query = IndexQuery(bookId = "b2")
        assertEquals(1, query.filter(list).size)
        assertEquals("乙书", query.filter(list)[0].title)
    }

    @Test
    fun `空白书 id 视为不限书`() {
        val list = listOf(entry("b1", "甲书"), entry("b2", "乙书"))
        val query = IndexQuery(bookId = "   ")
        assertEquals(2, query.filter(list).size)
    }

    @Test
    fun `时间段闭区间过滤含两端`() {
        val list = listOf(
            entry("b1", "早", createdAtMs = 1000L),
            entry("b2", "中", createdAtMs = 1500L),
            entry("b3", "晚", createdAtMs = 2000L),
        )
        val query = IndexQuery(fromMs = 1000L, toMs = 2000L)
        assertEquals(3, query.filter(list).size)
        val inner = IndexQuery(fromMs = 1200L, toMs = 1800L)
        assertEquals(1, inner.filter(list).size)
    }

    @Test
    fun `按体积阈值过滤`() {
        val list = listOf(
            entry("b1", "小", sizeBytes = 100L),
            entry("b2", "大", sizeBytes = 3000L),
        )
        val query = IndexQuery(minSizeBytes = 1000L)
        assertEquals(1, query.filter(list).size)
        assertEquals("大", query.filter(list)[0].title)
    }

    @Test
    fun `颠倒时间区间匹配为空`() {
        val list = listOf(entry("b1", "甲书", createdAtMs = 1500L))
        val query = IndexQuery(fromMs = 2000L, toMs = 1000L)
        assertTrue(query.filter(list).isEmpty())
    }

    // —— 稳定排序 ——

    @Test
    fun `时间倒序新的在前`() {
        val list = listOf(
            entry("b1", "甲书", createdAtMs = 1000L),
            entry("b2", "乙书", createdAtMs = 3000L),
            entry("b3", "丙书", createdAtMs = 2000L),
        )
        val sorted = IndexSort.byTimeDescending(list)
        assertEquals(3000L, sorted[0].createdAtMs)
        assertEquals(2000L, sorted[1].createdAtMs)
        assertEquals(1000L, sorted[2].createdAtMs)
    }

    @Test
    fun `同时间同名按书 id 升序兜底`() {
        // 先插 b 后插 a；排序键全等时稳定保留原顺序，但 id 兜底比较器应把 a 排前。
        val list = listOf(
            entry("b", "同书", createdAtMs = 1000L),
            entry("a", "同书", createdAtMs = 1000L),
        )
        val sorted = IndexSort.byTimeDescending(list)
        assertEquals("a", sorted[0].bookId)
        assertEquals("b", sorted[1].bookId)
    }

    @Test
    fun `空列表排序仍为空`() {
        assertTrue(IndexSort.byTimeDescending(emptyList()).isEmpty())
    }
}
