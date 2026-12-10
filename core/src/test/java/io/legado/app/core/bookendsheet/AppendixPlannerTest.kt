package io.legado.app.core.bookendsheet

import io.legado.app.core.bookendsheet.appendix.AppendixCapacity
import io.legado.app.core.bookendsheet.appendix.AppendixEntry
import io.legado.app.core.bookendsheet.appendix.AppendixMerge
import io.legado.app.core.bookendsheet.appendix.AppendixPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppendixPlannerTest {

    private fun entry(key: String, weight: Int, body: String) =
        AppendixEntry(key, key, weight, body)

    @Test
    fun `高权重优先贪心装填`() {
        val entries = listOf(
            entry("low", 1, "a\nb"),
            entry("high", 10, "c"),
            entry("mid", 5, "d\ne")
        )
        val result = AppendixPlanner.plan(entries, budgetPages = 2, pageCapacity = 2)
        assertEquals(listOf("high", "mid"), result.kept) // 权重降序：high/mid 先入
        assertEquals(listOf("low"), result.pushed) // 溢出条目推迟不丢弃
        assertEquals(2, result.usedPages)
    }

    @Test
    fun `pageCapacity 非法兜底为一`() {
        val entries = listOf(entry("a", 1, "x\ny\nz"))
        val result = AppendixPlanner.plan(entries, budgetPages = 5, pageCapacity = 0)
        assertEquals(1, result.kept.size)
        assertEquals(3, result.usedPages) // 容量兜底 1：三行占三页
    }

    @Test
    fun `空正文至少一页`() {
        assertEquals(1, AppendixCapacity.pagesFor("", 2))
        assertEquals(1, AppendixCapacity.pagesFor("   ", 0))
    }

    @Test
    fun `页数向上取整`() {
        assertEquals(2, AppendixCapacity.pagesFor("a\nb\nc", 2)) // 3 行 / 2 容量 → 2 页
        assertEquals(1, AppendixCapacity.pagesFor("a\nb", 2))
    }

    @Test
    fun `预算为负全部推迟`() {
        val entries = listOf(entry("a", 10, "x"))
        val result = AppendixPlanner.plan(entries, budgetPages = -1, pageCapacity = 1)
        assertTrue(result.kept.isEmpty())
        assertEquals(listOf("a"), result.pushed)
        assertEquals(0, result.usedPages)
    }

    @Test
    fun `merge 后者覆盖同 key 保首现顺序`() {
        val first = listOf(entry("a", 1, "甲"), entry("b", 2, "乙"))
        val second = listOf(entry("b", 9, "乙新"), entry("c", 3, "丙"))
        val merged = AppendixMerge.mergeByKey(first, second)
        assertEquals(listOf("a", "b", "c"), merged.map { it.key }) // 首现顺序保留
        assertEquals("乙新", merged.first { it.key == "b" }.body) // 后者覆盖同 key
        assertEquals(9, merged.first { it.key == "b" }.weight)
    }

    @Test
    fun `空输入规划为空`() {
        val result = AppendixPlanner.plan(emptyList(), 3, 2)
        assertTrue(result.kept.isEmpty())
        assertTrue(result.pushed.isEmpty())
        assertEquals(0, result.usedPages)
    }

    @Test
    fun `超预算条目不进 kept`() {
        val entries = listOf(entry("big", 100, "1\n2\n3\n4"))
        val result = AppendixPlanner.plan(entries, budgetPages = 1, pageCapacity = 2)
        assertTrue(result.kept.isEmpty())
        assertEquals(listOf("big"), result.pushed)
    }
}
