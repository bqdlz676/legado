package io.legado.app.core.host.michelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 含笑纹花层排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MichelstepHostTest {

    private fun host() = MichelstepHost()

    @Test
    fun `four flowers stem forty lands ready`() {
        val state = host().render(flowerCount = 4, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Ready)
        val ready = state as MichelstepState.Ready
        assertEquals(10, ready.tier.tierHeight)
        assertEquals(0, ready.tier.remainder)
        assertFalse(ready.tier.reduceFlowers)
        assertEquals(8, ready.tier.leafGap)
    }

    @Test
    fun `five flowers tier thin lands degraded`() {
        val state = host().render(flowerCount = 5, leafGap = 8, stemLength = 40, flowerDiameter = 12, nowMs = 0L)
        assertTrue(state is MichelstepState.Degraded)
        val degraded = state as MichelstepState.Degraded
        assertEquals(8, degraded.tier.tierHeight)
        assertEquals(0, degraded.tier.remainder)
        assertTrue(degraded.tier.reduceFlowers)
        assertEquals("michelstep-tier-thin", degraded.reasonKey)
    }

    @Test
    fun `three flowers leave remainder one`() {
        val state = host().render(flowerCount = 3, leafGap = 7, stemLength = 31, flowerDiameter = 9, nowMs = 0L)
        assertTrue(state is MichelstepState.Ready)
        val ready = state as MichelstepState.Ready
        assertEquals(10, ready.tier.tierHeight)
        assertEquals(1, ready.tier.remainder)
        assertFalse(ready.tier.reduceFlowers)
    }

    @Test
    fun `two flowers leave remainder one`() {
        val state = host().render(flowerCount = 2, leafGap = 6, stemLength = 25, flowerDiameter = 11, nowMs = 0L)
        assertTrue(state is MichelstepState.Ready)
        val ready = state as MichelstepState.Ready
        assertEquals(12, ready.tier.tierHeight)
        assertEquals(1, ready.tier.remainder)
        assertFalse(ready.tier.reduceFlowers)
    }

    @Test
    fun `six flowers tier five lands degraded`() {
        val state = host().render(flowerCount = 6, leafGap = 4, stemLength = 30, flowerDiameter = 8, nowMs = 0L)
        assertTrue(state is MichelstepState.Degraded)
        val degraded = state as MichelstepState.Degraded
        assertEquals(5, degraded.tier.tierHeight)
        assertEquals(0, degraded.tier.remainder)
        assertTrue(degraded.tier.reduceFlowers)
    }

    @Test
    fun `tier equals diameter stays ready boundary`() {
        val state = host().render(flowerCount = 4, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Ready)
        val ready = state as MichelstepState.Ready
        assertEquals(10, ready.tier.tierHeight)
        assertFalse(ready.tier.reduceFlowers)
    }

    @Test
    fun `flower zero lands empty with advice`() {
        val state = host().render(flowerCount = 0, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Empty)
        val empty = state as MichelstepState.Empty
        assertEquals("michelstep-flower-zero", empty.reasonKey)
        assertEquals("添注花数再排布", empty.suggestion)
    }

    @Test
    fun `diameter zero lands empty with advice`() {
        val state = host().render(flowerCount = 4, leafGap = 8, stemLength = 40, flowerDiameter = 0, nowMs = 0L)
        assertTrue(state is MichelstepState.Empty)
        val empty = state as MichelstepState.Empty
        assertEquals("michelstep-diameter-zero", empty.reasonKey)
        assertEquals("订正花径为正整数", empty.suggestion)
    }

    @Test
    fun `negative flower count lands failed`() {
        val state = host().render(flowerCount = -1, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Failed)
        val failed = state as MichelstepState.Failed
        assertEquals("michelstep-invalid-input", failed.reasonKey)
    }

    @Test
    fun `negative leaf gap lands failed`() {
        val state = host().render(flowerCount = 4, leafGap = -2, stemLength = 40, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Failed)
        val failed = state as MichelstepState.Failed
        assertEquals("michelstep-invalid-input", failed.reasonKey)
    }

    @Test
    fun `negative stem length lands failed`() {
        val state = host().render(flowerCount = 4, leafGap = 8, stemLength = -5, flowerDiameter = 10, nowMs = 0L)
        assertTrue(state is MichelstepState.Failed)
        val failed = state as MichelstepState.Failed
        assertEquals("michelstep-invalid-input", failed.reasonKey)
    }

    @Test
    fun `now ms passes through ready state`() {
        val state = host().render(flowerCount = 4, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 1700000000012L)
        val ready = state as MichelstepState.Ready
        assertEquals(1700000000012L, ready.nowMs)
    }

    @Test
    fun `stats tally four states one each`() {
        val h = host()
        h.render(flowerCount = 4, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 1L)
        h.render(flowerCount = 5, leafGap = 8, stemLength = 40, flowerDiameter = 12, nowMs = 2L)
        h.render(flowerCount = 0, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 3L)
        h.render(flowerCount = -1, leafGap = 8, stemLength = 40, flowerDiameter = 10, nowMs = 4L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.readyCount)
        assertEquals(1, snapshot.degradedCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.failedCount)
        assertEquals(4, snapshot.totalCount)
        assertEquals(4L, snapshot.lastMs)
    }

    @Test
    fun `stem shorter than count yields zero tier and degraded`() {
        val state = host().render(flowerCount = 5, leafGap = 2, stemLength = 3, flowerDiameter = 1, nowMs = 0L)
        assertTrue(state is MichelstepState.Degraded)
        val degraded = state as MichelstepState.Degraded
        assertEquals(0, degraded.tier.tierHeight)
        assertEquals(3, degraded.tier.remainder)
        assertTrue(degraded.tier.reduceFlowers)
    }

    @Test
    fun `fresh host stats are empty`() {
        val snapshot = host().stats()
        assertEquals(0, snapshot.readyCount)
        assertEquals(0, snapshot.degradedCount)
        assertEquals(0, snapshot.emptyCount)
        assertEquals(0, snapshot.failedCount)
        assertEquals(0, snapshot.totalCount)
        assertEquals(0L, snapshot.lastMs)
    }
}
