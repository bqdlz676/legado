package io.legado.app.core.host.battlerank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战功排序单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BattlerankHostTest {

    private fun host() = BattlerankHost()

    private fun entry(id: String, kills: Int, assists: Int, survived: Int) =
        RankEntry(id, kills, assists, survived)

    @Test
    fun `score weights kills assists survived`() {
        val h = host()
        val state = h.rank(listOf(entry("A", 2, 1, 1)), 1000L)
        val ready = state as BattlerankState.Ready
        assertEquals(9.0, ready.rows.single().score, 1e-9)
    }

    @Test
    fun `rows ordered by score descending`() {
        val h = host()
        val state = h.rank(
            listOf(entry("B", 1, 2, 0), entry("A", 3, 0, 0)),
            1000L,
        )
        val ready = state as BattlerankState.Ready
        assertEquals(listOf("A", "B"), ready.rows.map { it.id })
        assertEquals(1, ready.rows[0].rank)
        assertEquals(2, ready.rows[1].rank)
    }

    @Test
    fun `tie score breaks by survived first`() {
        val h = host()
        val state = h.rank(
            listOf(entry("Y", 2, 0, 0), entry("X", 0, 0, 3)),
            1000L,
        )
        val ready = state as BattlerankState.Ready
        assertEquals("X", ready.rows[0].id)
        assertEquals("Y", ready.rows[1].id)
    }

    @Test
    fun `same survived tie breaks by kills descending`() {
        val h = host()
        val state = h.rank(
            listOf(entry("Q", 0, 4, 2), entry("P", 1, 1, 2)),
            1000L,
        )
        val ready = state as BattlerankState.Ready
        assertEquals("P", ready.rows[0].id)
        assertEquals("Q", ready.rows[1].id)
    }

    @Test
    fun `full tie breaks by id ascending`() {
        val h = host()
        val state = h.rank(
            listOf(entry("B", 1, 1, 1), entry("A", 1, 1, 1)),
            1000L,
        )
        val ready = state as BattlerankState.Ready
        assertEquals(listOf("A", "B"), ready.rows.map { it.id })
    }

    @Test
    fun `rank numbers run one through n`() {
        val h = host()
        val state = h.rank(
            listOf(entry("A", 0, 0, 0), entry("B", 1, 0, 0), entry("C", 0, 1, 0)),
            1000L,
        )
        val ready = state as BattlerankState.Ready
        assertEquals(listOf(1, 2, 3), ready.rows.map { it.rank })
    }

    @Test
    fun `empty batch yields empty state`() {
        val h = host()
        val state = h.rank(emptyList(), 1000L)
        assertTrue(state is BattlerankState.Empty)
        assertEquals(BattlerankStage.Empty, h.stage())
    }

    @Test
    fun `all zero entries ranked at score zero`() {
        val h = host()
        val state = h.rank(listOf(entry("B", 0, 0, 0), entry("A", 0, 0, 0)), 1000L)
        val ready = state as BattlerankState.Ready
        assertEquals(0.0, ready.rows[0].score, 1e-9)
        assertEquals(listOf("A", "B"), ready.rows.map { it.id })
    }

    @Test
    fun `row count over cap degrades and counts clipped`() {
        val h = host()
        val entries = (0 until 33).map { entry("E$it", it, 0, 0) }
        val state = h.rank(entries, 1000L)
        val degraded = state as BattlerankState.Degraded
        assertEquals(33, degraded.total)
        assertEquals(1, degraded.clipped)
        assertEquals(32, degraded.rows.size)
        assertEquals(32, degraded.rows.last().rank)
    }

    @Test
    fun `negative kills fails`() {
        val h = host()
        val state = h.rank(listOf(entry("A", -1, 0, 0)), 1000L)
        val failed = state as BattlerankState.Failed
        assertTrue(failed.reason.contains("kills"))
        assertEquals(BattlerankStage.Failed, h.stage())
    }

    @Test
    fun `blank id fails`() {
        val h = host()
        val state = h.rank(listOf(entry(" ", 0, 0, 0)), 1000L)
        assertTrue(state is BattlerankState.Failed)
    }

    @Test
    fun `negative assists and survived fail`() {
        val h = host()
        val assists = h.rank(listOf(entry("A", 0, -2, 0)), 1000L)
        assertTrue(assists is BattlerankState.Failed)
        val survived = h.rank(listOf(entry("B", 0, 0, -3)), 1000L)
        assertTrue(survived is BattlerankState.Failed)
    }

    @Test
    fun `hit stats accumulate ranked rows and probe time`() {
        val h = host()
        h.rank(listOf(entry("A", 1, 0, 0), entry("B", 0, 1, 0), entry("C", 0, 0, 1)), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(3, snap.ranked)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = BattlerankStats.Empty.bumpProbe(1000L).bumpHit(2)
        val b = BattlerankStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(BattlerankSnapshot(probes = 2, ranked = 2, misses = 1, lastProbeMs = 2000L), merged.snapshot())
    }

    @Test
    fun `illegal and empty inputs count as misses`() {
        val h = host()
        h.rank(listOf(entry("A", -1, 0, 0)), 1000L)
        h.rank(emptyList(), 2000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(0, snap.ranked)
        assertEquals(2, snap.misses)
        assertEquals(2000L, snap.lastProbeMs)
    }

    @Test
    fun `state getter returns current state and ready stage`() {
        val h = host()
        h.rank(listOf(entry("A", 1, 0, 0)), 1000L)
        assertTrue(h.state() is BattlerankState.Ready)
        assertEquals(BattlerankStage.Ready, h.stage())
        assertEquals(h.state(), h.state())
    }
}
