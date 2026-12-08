package io.legado.app.core.host.battlescan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战场态势扫描单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BattlescanHostTest {

    private fun host() = BattlescanHost()

    private fun left(id: String, x: Double, y: Double, range: Double) =
        ScanUnit(id, UnitSide.Left, x, y, range)

    private fun right(id: String, x: Double, y: Double, range: Double) =
        ScanUnit(id, UnitSide.Right, x, y, range)

    @Test
    fun `cross side pair within range yields engagement`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 5.0), right("R1", 3.0, 4.0, 0.0)),
            1000L,
        )
        val ready = state as BattlescanState.Ready
        assertEquals(1, ready.pairCount)
        assertEquals(1, ready.engagements.size)
        val e = ready.engagements.single()
        assertEquals("L1", e.leftId)
        assertEquals("R1", e.rightId)
        assertEquals(5.0, e.distance, 1e-9)
        assertEquals(5.0, e.reach, 1e-9)
    }

    @Test
    fun `same side pairs are excluded`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 10.0), left("L2", 1.0, 0.0, 10.0)),
            1000L,
        )
        assertTrue(state is BattlescanState.Empty)
    }

    @Test
    fun `engagements ordered by distance ascending`() {
        val h = host()
        val state = h.scan(
            listOf(
                left("L1", 0.0, 0.0, 10.0),
                right("R1", 3.0, 0.0, 10.0),
                right("R2", 4.0, 0.0, 10.0),
            ),
            1000L,
        )
        val ready = state as BattlescanState.Ready
        assertEquals(listOf(3.0, 4.0), ready.engagements.map { it.distance })
    }

    @Test
    fun `equal distance tie breaks by left id then right id`() {
        val h = host()
        val state = h.scan(
            listOf(
                left("L2", 0.0, 0.0, 10.0),
                left("L1", 0.0, 0.0, 10.0),
                right("R1", 3.0, 0.0, 10.0),
                right("R2", 3.0, 0.0, 10.0),
            ),
            1000L,
        )
        val ready = state as BattlescanState.Ready
        assertEquals("L1-R1", ready.engagements[0].leftId + "-" + ready.engagements[0].rightId)
        assertEquals("L1-R2", ready.engagements[1].leftId + "-" + ready.engagements[1].rightId)
        assertEquals("L2-R1", ready.engagements[2].leftId + "-" + ready.engagements[2].rightId)
        assertEquals("L2-R2", ready.engagements[3].leftId + "-" + ready.engagements[3].rightId)
    }

    @Test
    fun `pair engages when only one side range covers`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 2.0), right("R1", 2.0, 0.0, 10.0)),
            1000L,
        )
        val ready = state as BattlescanState.Ready
        assertEquals(1, ready.engagements.size)
        assertEquals(10.0, ready.engagements.single().reach, 1e-9)
    }

    @Test
    fun `beyond range yields no engagement`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 2.0), right("R1", 10.0, 0.0, 2.0)),
            1000L,
        )
        assertTrue(state is BattlescanState.Empty)
    }

    @Test
    fun `empty batch yields empty state`() {
        val h = host()
        val state = h.scan(emptyList(), 1000L)
        assertTrue(state is BattlescanState.Empty)
        assertEquals(BattlescanStage.Empty, h.stage())
    }

    @Test
    fun `single side yields empty state`() {
        val h = host()
        val state = h.scan(listOf(left("L1", 0.0, 0.0, 5.0)), 1000L)
        assertTrue(state is BattlescanState.Empty)
    }

    @Test
    fun `point blank zero range still engages`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 0.0), right("R1", 0.0, 0.0, 0.0)),
            1000L,
        )
        val ready = state as BattlescanState.Ready
        assertEquals(0.0, ready.engagements.single().distance, 1e-9)
    }

    @Test
    fun `pair count over cap degrades and counts clipped`() {
        val h = host()
        val units = mutableListOf<ScanUnit>()
        for (i in 0 until 34) {
            units.add(left("L$i", i.toDouble(), 0.0, 100.0))
        }
        units.add(right("R0", 0.0, 0.0, 100.0))
        val state = h.scan(units, 1000L)
        val degraded = state as BattlescanState.Degraded
        assertEquals(34, degraded.pairCount)
        assertEquals(2, degraded.clipped)
        assertEquals(32, degraded.engagements.size)
    }

    @Test
    fun `blank id fails with reason`() {
        val h = host()
        val state = h.scan(
            listOf(left("  ", 0.0, 0.0, 5.0), right("R1", 1.0, 0.0, 5.0)),
            1000L,
        )
        val failed = state as BattlescanState.Failed
        assertTrue(failed.reason.contains("blank"))
        assertEquals(BattlescanStage.Failed, h.stage())
    }

    @Test
    fun `duplicate id fails`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, 5.0), right("L1", 1.0, 0.0, 5.0)),
            1000L,
        )
        val failed = state as BattlescanState.Failed
        assertTrue(failed.reason.contains("duplicate"))
    }

    @Test
    fun `negative range fails`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", 0.0, 0.0, -1.0), right("R1", 1.0, 0.0, 5.0)),
            1000L,
        )
        assertTrue(state is BattlescanState.Failed)
    }

    @Test
    fun `non finite coordinate fails`() {
        val h = host()
        val state = h.scan(
            listOf(left("L1", Double.NaN, 0.0, 5.0), right("R1", 1.0, 0.0, 5.0)),
            1000L,
        )
        assertTrue(state is BattlescanState.Failed)
    }

    @Test
    fun `hit stats accumulate engagements and probe time`() {
        val h = host()
        h.scan(
            listOf(left("L1", 0.0, 0.0, 5.0), right("R1", 3.0, 4.0, 0.0)),
            1000L,
        )
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(1, snap.engagements)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = BattlescanStats.Empty.bumpProbe(1000L).bumpHit(2)
        val b = BattlescanStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(BattlescanSnapshot(probes = 2, engagements = 2, misses = 1, lastProbeMs = 2000L), merged.snapshot())
    }

    @Test
    fun `illegal and empty inputs count as misses`() {
        val h = host()
        h.scan(listOf(left("L1", 0.0, 0.0, -1.0), right("R1", 1.0, 0.0, 5.0)), 1000L)
        h.scan(emptyList(), 2000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(0, snap.engagements)
        assertEquals(2, snap.misses)
        assertEquals(2000L, snap.lastProbeMs)
    }

    @Test
    fun `state getter returns current state and ready stage`() {
        val h = host()
        h.scan(
            listOf(left("L1", 0.0, 0.0, 5.0), right("R1", 3.0, 4.0, 0.0)),
            1000L,
        )
        assertTrue(h.state() is BattlescanState.Ready)
        assertEquals(BattlescanStage.Ready, h.stage())
        assertEquals(h.state(), h.state())
    }
}
