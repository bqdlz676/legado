package io.legado.app.core.host.tablerank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 判别单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TablerankHostTest {

    private fun host() = TablerankHost()

    private fun frame(headers: List<String>, rows: List<List<String>>) = TableFrame(headers, rows)

    @Test
    fun `numeric id column picked primary and sort`() {
        val h = host()
        val state = h.probe(
            frame(listOf("id", "名", "年"), listOf(listOf("101", "甲", "12"), listOf("102", "乙", "13"))),
            1000L,
        )
        val ready = state as TablerankState.Ready
        assertEquals(0, ready.primaryKey)
        assertEquals(0, ready.sortKey)
    }

    @Test
    fun `date column picked as sort key`() {
        val h = host()
        val state = h.probe(
            frame(listOf("日", "名"), listOf(listOf("2024-01-05", "甲"), listOf("2024-02-09", "乙"))),
            1000L,
        )
        val ready = state as TablerankState.Ready
        assertEquals(0, ready.sortKey)
        assertEquals(1.0, ready.columns[0].dateRate, 1e-9)
    }

    @Test
    fun `duplicate column loses unique rate`() {
        val h = host()
        val state = h.probe(
            frame(listOf("号", "郡"), listOf(listOf("1", "蜀"), listOf("2", "蜀"), listOf("3", "蜀"))),
            1000L,
        )
        val ready = state as TablerankState.Ready
        assertEquals(0, ready.primaryKey)
        assertEquals(1.0, ready.columns[0].uniqueRate, 1e-9)
        assertEquals(1.0 / 3.0, ready.columns[1].uniqueRate, 1e-9)
    }

    @Test
    fun `score weights numeric date unique`() {
        val h = host()
        val state = h.probe(
            frame(listOf("数"), listOf(listOf("12"), listOf("13"))),
            1000L,
        )
        val ready = state as TablerankState.Ready
        assertEquals(0.7, ready.columns[0].score, 1e-9)
    }

    @Test
    fun `single row unique rate is full`() {
        val h = host()
        val state = h.probe(frame(listOf("a", "b"), listOf(listOf("甲", "一"))), 1000L)
        // 单行：numeric/date 率均 0，score=0.2×uniqueRate=0.2<WEAK_SCORE=0.34，weak=true 落 Degraded（Host.kt:76-78,123,148-151）；uniqueRate 仍为 1.0。
        val degraded = state as TablerankState.Degraded
        assertEquals(true, degraded.weak)
        assertEquals(1.0, degraded.columns[0].uniqueRate, 1e-9)
        assertEquals(1.0, degraded.columns[1].uniqueRate, 1e-9)
    }

    @Test
    fun `empty rows yields empty state`() {
        val h = host()
        val state = h.probe(frame(listOf("a", "b"), emptyList()), 1000L)
        assertTrue(state is TablerankState.Empty)
        assertEquals(TablerankStage.Empty, h.stage())
    }

    @Test
    fun `empty headers fails`() {
        val h = host()
        val state = h.probe(frame(emptyList(), listOf(listOf("x"))), 1000L)
        val failed = state as TablerankState.Failed
        assertTrue(failed.reason.contains("headers"))
        assertEquals(TablerankStage.Failed, h.stage())
    }

    @Test
    fun `ragged row width fails`() {
        val h = host()
        val state = h.probe(frame(listOf("a", "b"), listOf(listOf("x", "y", "z"))), 1000L)
        assertTrue(state is TablerankState.Failed)
    }

    @Test
    fun `weak signal degrades with fallback keys`() {
        val h = host()
        val state = h.probe(
            frame(listOf("字", "注"), listOf(listOf("山", "注"), listOf("山", "注"))),
            1000L,
        )
        val degraded = state as TablerankState.Degraded
        assertTrue(degraded.weak)
        assertEquals(0, degraded.primaryKey)
        assertEquals(0, degraded.sortKey)
    }

    @Test
    fun `tie rate breaks by lower index`() {
        val h = host()
        val state = h.probe(
            frame(listOf("x", "y"), listOf(listOf("甲", "乙"), listOf("丙", "丁"))),
            1000L,
        )
        val degraded = state as TablerankState.Degraded
        assertEquals(0, degraded.primaryKey)
        assertEquals(0, degraded.sortKey)
    }

    @Test
    fun `hit stats accumulate scored columns and probe time`() {
        val h = host()
        h.probe(frame(listOf("a", "b", "c"), listOf(listOf("1", "甲", "2024-01-01"))), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(3, snap.scoredColumns)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = TablerankStats.Empty.bumpProbe(1000L).bumpHit(2)
        val b = TablerankStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(
            TablerankSnapshot(probes = 2, scoredColumns = 2, misses = 1, lastProbeMs = 2000L),
            merged.snapshot(),
        )
    }

    @Test
    fun `failed host recovers on next valid frame`() {
        val h = host()
        h.probe(frame(listOf("a", "b"), listOf(listOf("x", "y", "z"))), 1000L)
        h.probe(frame(listOf("a", "b"), listOf(listOf("1", "甲"), listOf("2", "乙"))), 2000L)
        assertEquals(TablerankStage.Ready, h.stage())
        assertEquals(1, h.stats().misses)
        assertEquals(2, h.stats().probes)
    }

    @Test
    fun `consecutive empty rows tally misses`() {
        val h = host()
        h.probe(frame(listOf("a", "b"), emptyList()), 1000L)
        h.probe(frame(listOf("a", "b"), emptyList()), 2000L)
        assertEquals(TablerankStage.Empty, h.stage())
        assertEquals(2, h.stats().probes)
        assertEquals(2, h.stats().misses)
    }

    @Test
    fun `degraded weak signal counts as hit not miss`() {
        val h = host()
        h.probe(frame(listOf("字", "注"), listOf(listOf("山", "注"), listOf("山", "注"))), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(0, snap.misses)
        assertTrue((h.state() as TablerankState.Degraded).weak)
    }

    @Test
    fun `mixed batch tally matches probes hits misses`() {
        val h = host()
        h.probe(frame(listOf("a", "b"), listOf(listOf("1", "甲"), listOf("2", "乙"))), 1000L)
        h.probe(frame(listOf("a", "b"), listOf(listOf("x", "y", "z"))), 2000L)
        h.probe(frame(listOf("a", "b"), emptyList()), 3000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.probes)
        assertEquals(2, snap.misses)
        assertEquals(2, snap.scoredColumns)
    }
}
