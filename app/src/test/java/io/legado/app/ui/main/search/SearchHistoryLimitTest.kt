package io.legado.app.ui.main.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 搜索历史上限单测（U8，纯 JVM）。
 *
 * 锁三件事：不超过上限不删任何东西；超过按「最久未用」淘汰；同样输入永远同样输出。
 */
class SearchHistoryLimitTest {

    @Test
    fun `未超上限不删除任何词`() {
        val entries = (1..SearchHistoryLimit.MAX).map { SearchHistoryEntry("词$it", it.toLong()) }
        assertTrue(SearchHistoryLimit.overflow(entries).isEmpty())
        assertTrue(SearchHistoryLimit.overflow(emptyList()).isEmpty())
    }

    @Test
    fun `超出上限按最久未用淘汰，最旧先走`() {
        val entries = SearchHistoryLimit.MAX.plus(3).let { total ->
            (1..total).map { SearchHistoryEntry("词$it", it.toLong()) }
        }
        val doomed = SearchHistoryLimit.overflow(entries)
        assertEquals(3, doomed.size)
        assertEquals(listOf("词1", "词2", "词3"), doomed)
    }

    @Test
    fun `高频旧词不会因为一次新搜被挤掉`() {
        // 词A 用了一百次但很久没再搜；词B 刚刚搜过一次。淘汰看 lastUseTime：A 走，B 留。
        val entries = (1 until SearchHistoryLimit.MAX).map {
            SearchHistoryEntry("填充$it", 1_000L + it)
        } + SearchHistoryEntry("很久没用的高频词", 10L) + SearchHistoryEntry("刚搜过一次", 9_999L)
        val doomed = SearchHistoryLimit.overflow(entries)
        assertEquals(listOf("很久没用的高频词"), doomed)
    }

    @Test
    fun `同刻时间并列也能给出确定结果`() {
        val entries = (1..SearchHistoryLimit.MAX + 1).map { SearchHistoryEntry("并列$it", 500L) }
        val first = SearchHistoryLimit.overflow(entries)
        val second = SearchHistoryLimit.overflow(entries.reversed())
        assertEquals(first, second)
        assertEquals(1, first.size)
        // 并列时按词序保留靠前者、淘汰词序最大者，保证「同样输入同样输出」。
        assertEquals("并列9", first.first())
    }

    @Test
    fun `上限为零时全部淘汰，负上限不崩`() {
        val entries = listOf(SearchHistoryEntry("甲", 1L), SearchHistoryEntry("乙", 2L))
        assertEquals(2, SearchHistoryLimit.overflow(entries, max = 0).size)
        assertEquals(2, SearchHistoryLimit.overflow(entries, max = -5).size)
    }
}
