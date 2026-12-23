package io.legado.app.core.host.loreatlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物志索引单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LoreatlasHostTest {

    private fun host() = LoreatlasHost()

    @Test
    fun `single person indexed under name and style`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "李白", listOf("太白"), "唐", "旧唐书"),
        ), 1000L)
        val ready = state as LoreatlasState.Ready
        assertEquals(2, ready.entries.size)
        assertEquals("李白", ready.entries.first().lookupTerm)
        assertEquals("太白", ready.entries.last().lookupTerm)
    }

    @Test
    fun `same name different dynasty collides with disambiguation`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("a1", "张华", emptyList(), "晋", "博物志"),
            AtlasPerson("a2", "张华", emptyList(), "明", "明史"),
        ), 2000L)
        val degraded = state as LoreatlasState.Degraded
        assertEquals(1, degraded.collisions)
        assertEquals(2, degraded.entries.size)
        assertEquals("晋@博物志", degraded.entries.first().disambiguation)
        assertEquals("明@明史", degraded.entries.last().disambiguation)
    }

    @Test
    fun `same dynasty and source duplicate treated as same person`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "李白", emptyList(), "唐", "旧唐书"),
            AtlasPerson("p2", "李白", emptyList(), "唐", "旧唐书"),
        ), 3000L)
        assertTrue(state is LoreatlasState.Ready)
        val ready = state as LoreatlasState.Ready
        assertEquals(2, ready.entries.size)
        assertTrue(ready.entries.all { it.disambiguation.isEmpty() })
    }

    @Test
    fun `style name hangs its own index entry`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "杜甫", listOf("子美", "少陵"), "唐", "新唐书"),
        ), 4000L)
        val ready = state as LoreatlasState.Ready
        val terms = ready.entries.map { it.lookupTerm }
        assertEquals(listOf("杜甫", "子美", "少陵"), terms)
    }

    @Test
    fun `blank style skipped from index`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "苏轼", listOf("  ", "子瞻"), "宋", "宋史"),
        ), 5000L)
        val ready = state as LoreatlasState.Ready
        val terms = ready.entries.map { it.lookupTerm }
        assertEquals(listOf("苏轼", "子瞻"), terms)
    }

    @Test
    fun `three people sharing one name count one collision term`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("a", "王肃", emptyList(), "魏", "三国志"),
            AtlasPerson("b", "王肃", emptyList(), "晋", "晋书"),
            AtlasPerson("c", "王肃", emptyList(), "唐", "唐书"),
        ), 6000L)
        val degraded = state as LoreatlasState.Degraded
        assertEquals(1, degraded.collisions)
        assertEquals(3, degraded.entries.size)
    }

    @Test
    fun `distinct names produce no collision`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "袁枚", emptyList(), "清", "清史稿"),
            AtlasPerson("p2", "郑燮", emptyList(), "清", "清史稿"),
        ), 7000L)
        val ready = state as LoreatlasState.Ready
        assertEquals(2, ready.entries.size)
    }

    @Test
    fun `empty person list yields Empty`() {
        val h = host()
        val state = h.index(emptyList(), 8000L)
        assertTrue(state is LoreatlasState.Empty)
    }

    @Test
    fun `blank id yields Failed`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("", "李白", emptyList(), "唐", "旧唐书"),
        ), 9000L)
        val failed = state as LoreatlasState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank name yields Failed`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "  ", emptyList(), "唐", "旧唐书"),
        ), 10000L)
        assertTrue(state is LoreatlasState.Failed)
    }

    @Test
    fun `blank dynasty yields Failed`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "李白", emptyList(), "", "旧唐书"),
        ), 11000L)
        assertTrue(state is LoreatlasState.Failed)
    }

    @Test
    fun `blank source yields Failed`() {
        val h = host()
        val state = h.index(listOf(
            AtlasPerson("p1", "李白", emptyList(), "唐", ""),
        ), 12000L)
        assertTrue(state is LoreatlasState.Failed)
    }

    @Test
    fun `stats snapshot accumulates probes emitted and misses`() {
        val h = host()
        h.index(listOf(AtlasPerson("p1", "李白", emptyList(), "唐", "旧唐书")), 13000L)
        h.index(emptyList(), 14000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.misses)
        assertEquals(14000L, snap.lastMs)
    }

    @Test
    fun `stage maps Degraded after collision`() {
        val h = host()
        h.index(listOf(
            AtlasPerson("a1", "张华", emptyList(), "晋", "博物志"),
            AtlasPerson("a2", "张华", emptyList(), "明", "明史"),
        ), 15000L)
        assertEquals(LoreatlasStage.Degraded, h.stage())
    }
}
