package io.legado.app.core.host.battlemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行军路径单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BattlemapHostTest {

    private fun host() = BattlemapHost()

    private fun point(id: String, x: Double, y: Double) = Waypoint(id, x, y)

    private fun road(from: String, to: String, coefficient: Double) = Road(from, to, coefficient)

    @Test
    fun `direct edge yields sequence and euclidean miles`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", 1.0)),
            "A",
            "B",
            1000L,
        )
        val ready = state as BattlemapState.Ready
        assertEquals(listOf("A", "B"), ready.route.sequence)
        assertEquals(5.0, ready.route.totalMiles, 1e-9)
        assertEquals(1, ready.route.hops)
    }

    @Test
    fun `two hop detour beats expensive direct edge`() {
        val h = host()
        val points = listOf(
            point("A", 0.0, 0.0),
            point("B", 3.0, 4.0),
            point("C", 0.0, 4.0),
        )
        val roads = listOf(
            road("A", "B", 10.0),
            road("A", "C", 1.0),
            road("C", "B", 1.0),
        )
        val state = h.plan(points, roads, "A", "B", 1000L)
        val ready = state as BattlemapState.Ready
        assertEquals(listOf("A", "C", "B"), ready.route.sequence)
        assertEquals(7.0, ready.route.totalMiles, 1e-9)
        assertEquals(2, ready.route.hops)
    }

    @Test
    fun `road coefficient scales mileage`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", 2.0)),
            "A",
            "B",
            1000L,
        )
        val ready = state as BattlemapState.Ready
        assertEquals(10.0, ready.route.totalMiles, 1e-9)
    }

    @Test
    fun `road declared reverse still traversable`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("B", "A", 1.0)),
            "A",
            "B",
            1000L,
        )
        assertTrue(state is BattlemapState.Ready)
    }

    @Test
    fun `origin equals destination yields zero mile loop`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", 1.0)),
            "A",
            "A",
            1000L,
        )
        val ready = state as BattlemapState.Ready
        assertEquals(listOf("A"), ready.route.sequence)
        assertEquals(0.0, ready.route.totalMiles, 1e-9)
        assertEquals(0, ready.route.hops)
    }

    @Test
    fun `disconnected endpoints degrade with empty sequence`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0), point("C", 0.0, 4.0)),
            listOf(road("A", "C", 1.0)),
            "A",
            "B",
            1000L,
        )
        val degraded = state as BattlemapState.Degraded
        assertTrue(degraded.reason.contains("B"))
        assertEquals(BattlemapStage.Degraded, h.stage())
    }

    @Test
    fun `empty point list yields empty state`() {
        val h = host()
        val state = h.plan(emptyList(), emptyList(), "A", "B", 1000L)
        assertTrue(state is BattlemapState.Empty)
        assertEquals(BattlemapStage.Empty, h.stage())
    }

    @Test
    fun `unknown origin fails`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0)),
            emptyList(),
            "Z",
            "A",
            1000L,
        )
        val failed = state as BattlemapState.Failed
        assertTrue(failed.reason.contains("origin"))
    }

    @Test
    fun `unknown destination fails`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0)),
            emptyList(),
            "A",
            "Z",
            1000L,
        )
        assertTrue(state is BattlemapState.Failed)
    }

    @Test
    fun `negative coefficient fails`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", -1.0)),
            "A",
            "B",
            1000L,
        )
        val failed = state as BattlemapState.Failed
        assertTrue(failed.reason.contains("coefficient"))
    }

    @Test
    fun `duplicate waypoint id fails`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("A", 1.0, 1.0)),
            emptyList(),
            "A",
            "A",
            1000L,
        )
        assertTrue(state is BattlemapState.Failed)
    }

    @Test
    fun `road endpoint unknown fails`() {
        val h = host()
        val state = h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "Z", 1.0)),
            "A",
            "B",
            1000L,
        )
        assertTrue(state is BattlemapState.Failed)
    }

    @Test
    fun `hit stats accumulate routed count and probe time`() {
        val h = host()
        h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", 1.0)),
            "A",
            "B",
            1000L,
        )
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(1, snap.routed)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = BattlemapStats.Empty.bumpProbe(1000L).bumpHit()
        val b = BattlemapStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(BattlemapSnapshot(probes = 2, routed = 1, misses = 1, lastProbeMs = 2000L), merged.snapshot())
    }

    @Test
    fun `disconnected and invalid inputs count as misses`() {
        val h = host()
        h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0), point("C", 0.0, 4.0)),
            listOf(road("A", "C", 1.0)),
            "A",
            "B",
            1000L,
        )
        h.plan(emptyList(), emptyList(), "A", "B", 2000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(0, snap.routed)
        assertEquals(2, snap.misses)
        assertEquals(2000L, snap.lastProbeMs)
    }

    @Test
    fun `state getter returns current state and ready stage`() {
        val h = host()
        h.plan(
            listOf(point("A", 0.0, 0.0), point("B", 3.0, 4.0)),
            listOf(road("A", "B", 1.0)),
            "A",
            "B",
            1000L,
        )
        assertTrue(h.state() is BattlemapState.Ready)
        assertEquals(BattlemapStage.Ready, h.stage())
        assertEquals(h.state(), h.state())
    }
}
