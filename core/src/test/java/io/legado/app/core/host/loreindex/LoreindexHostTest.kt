package io.legado.app.core.host.loreindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 条目索引树单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LoreindexHostTest {

    private fun host() = LoreindexHost()

    @Test
    fun `single three level path builds one chain`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "篇一", "条一"),
        ), 1000L)
        val ready = state as LoreindexState.Ready
        assertEquals(1, ready.roots.size)
        val root = ready.roots.single()
        assertEquals(1, root.ordinal)
        assertEquals(1, root.total)
        val chapter = root.children.single()
        assertEquals(1, chapter.ordinal)
        assertEquals(1, chapter.total)
        val clause = chapter.children.single()
        assertEquals("条一", clause.label)
        assertEquals(1, clause.ordinal)
        assertEquals(1, clause.total)
    }

    @Test
    fun `two volumes number roots one and two with total two`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "甲卷", "篇一", "条一"),
            IndexRecord("r2", "乙卷", "篇一", "条一"),
        ), 2000L)
        val ready = state as LoreindexState.Ready
        assertEquals(2, ready.roots.size)
        assertEquals(1, ready.roots[0].ordinal)
        assertEquals(2, ready.roots[0].total)
        assertEquals(2, ready.roots[1].ordinal)
        assertEquals(2, ready.roots[1].total)
    }

    @Test
    fun `two chapters under one volume share chapter total`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "上篇", "条一"),
            IndexRecord("r2", "卷一", "下篇", "条一"),
        ), 3000L)
        val ready = state as LoreindexState.Ready
        val chapters = ready.roots.single().children
        assertEquals(2, chapters.size)
        assertEquals(1, chapters[0].ordinal)
        assertEquals(2, chapters[0].total)
        assertEquals(2, chapters[1].ordinal)
        assertEquals(2, chapters[1].total)
    }

    @Test
    fun `two clauses under one chapter carry clause total`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "篇一", "甲条"),
            IndexRecord("r2", "卷一", "篇一", "乙条"),
        ), 4000L)
        val clauses = readyClauses(state)
        assertEquals(2, clauses.size)
        assertEquals(1, clauses[0].ordinal)
        assertEquals(2, clauses[0].total)
        assertEquals(2, clauses[1].ordinal)
        assertEquals(2, clauses[1].total)
    }

    @Test
    fun `blank volume fills slot root and marks degraded`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "", "篇一", "条一"),
        ), 5000L)
        val degraded = state as LoreindexState.Degraded
        assertEquals(1, degraded.slotted)
        assertEquals("", degraded.roots.single().label)
    }

    @Test
    fun `blank chapter fills slot chapter under volume`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "", "条一"),
        ), 6000L)
        val degraded = state as LoreindexState.Degraded
        val chapter = degraded.roots.single().children.single()
        assertEquals("", chapter.label)
        assertEquals(1, degraded.slotted)
    }

    @Test
    fun `blank clause fills slot leaf`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "篇一", ""),
        ), 7000L)
        val degraded = state as LoreindexState.Degraded
        val clause = degraded.roots.single().children.single().children.single()
        assertEquals("", clause.label)
        assertEquals(1, degraded.slotted)
    }

    @Test
    fun `empty record list yields Empty`() {
        val h = host()
        val state = h.build(emptyList(), 8000L)
        assertTrue(state is LoreindexState.Empty)
    }

    @Test
    fun `blank record id yields Failed`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("", "卷一", "篇一", "条一"),
        ), 9000L)
        val failed = state as LoreindexState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `duplicate same path collapses to one clause node`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "卷一", "篇一", "条一"),
            IndexRecord("r2", "卷一", "篇一", "条一"),
        ), 10000L)
        val clauses = readyClauses(state)
        assertEquals(1, clauses.size)
    }

    @Test
    fun `slotted count sums every missing level record`() {
        val h = host()
        val state = h.build(listOf(
            IndexRecord("r1", "", "篇一", "条一"),
            IndexRecord("r2", "卷一", "", "条一"),
            IndexRecord("r3", "卷一", "篇一", ""),
        ), 11000L)
        val degraded = state as LoreindexState.Degraded
        assertEquals(3, degraded.slotted)
    }

    @Test
    fun `stats snapshot accumulates probes emitted misses and slots`() {
        val h = host()
        h.build(listOf(IndexRecord("r1", "卷一", "篇一", "条一")), 12000L)
        h.build(listOf(IndexRecord("r2", "", "篇一", "条一")), 13000L)
        h.build(emptyList(), 14000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.probes)
        assertEquals(1, snap.misses)
        assertEquals(1, snap.slotted)
        assertEquals(14000L, snap.lastMs)
    }

    @Test
    fun `stage maps Degraded after slot`() {
        val h = host()
        h.build(listOf(IndexRecord("r1", "", "篇一", "条一")), 15000L)
        assertEquals(LoreindexStage.Degraded, h.stage())
    }

    private fun readyClauses(state: LoreindexState): List<IndexNode> {
        val ready = state as LoreindexState.Ready
        return ready.roots.single().children.single().children
    }
}
