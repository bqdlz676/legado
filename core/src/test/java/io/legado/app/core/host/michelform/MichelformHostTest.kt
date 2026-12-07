package io.legado.app.core.host.michelform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 含笑纹瓣位配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MichelformHostTest {

    private fun host() = MichelformHost()

    @Test
    fun `six petals diameter sixty lands ready`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, nowMs = 0L)
        assertTrue(state is MichelformState.Ready)
        val ready = state as MichelformState.Ready
        assertEquals(60, ready.petal.perAngle)
        assertEquals(5, ready.petal.edgeRise)
        assertFalse(ready.petal.reducePetals)
    }

    @Test
    fun `eight petals diameter eighty lands ready`() {
        val state = host().render(petalCount = 8, flowerDiameter = 80, nowMs = 0L)
        assertTrue(state is MichelformState.Ready)
        val ready = state as MichelformState.Ready
        assertEquals(45, ready.petal.perAngle)
        assertEquals(5, ready.petal.edgeRise)
        assertFalse(ready.petal.reducePetals)
    }

    @Test
    fun `ten petals angle thirty six is ready boundary`() {
        val state = host().render(petalCount = 10, flowerDiameter = 100, nowMs = 0L)
        assertTrue(state is MichelformState.Ready)
        val ready = state as MichelformState.Ready
        assertEquals(36, ready.petal.perAngle)
        assertEquals(5, ready.petal.edgeRise)
        assertFalse(ready.petal.reducePetals)
    }

    @Test
    fun `twelve petals angle thin lands degraded`() {
        val state = host().render(petalCount = 12, flowerDiameter = 60, nowMs = 0L)
        assertTrue(state is MichelformState.Degraded)
        val degraded = state as MichelformState.Degraded
        assertEquals(30, degraded.petal.perAngle)
        assertEquals(2, degraded.petal.edgeRise)
        assertTrue(degraded.petal.reducePetals)
        assertEquals("michelform-angle-thin", degraded.reasonKey)
    }

    @Test
    fun `eleven petals land degraded with single digit rise`() {
        val state = host().render(petalCount = 11, flowerDiameter = 44, nowMs = 0L)
        assertTrue(state is MichelformState.Degraded)
        val degraded = state as MichelformState.Degraded
        assertEquals(32, degraded.petal.perAngle)
        assertEquals(1, degraded.petal.edgeRise)
        assertTrue(degraded.petal.reducePetals)
    }

    @Test
    fun `petal zero lands empty with advice`() {
        val state = host().render(petalCount = 0, flowerDiameter = 60, nowMs = 0L)
        assertTrue(state is MichelformState.Empty)
        val empty = state as MichelformState.Empty
        assertEquals("michelform-petal-zero", empty.reasonKey)
        assertEquals("补足瓣数后再压印", empty.suggestion)
    }

    @Test
    fun `diameter zero lands empty with advice`() {
        val state = host().render(petalCount = 6, flowerDiameter = 0, nowMs = 0L)
        assertTrue(state is MichelformState.Empty)
        val empty = state as MichelformState.Empty
        assertEquals("michelform-diameter-zero", empty.reasonKey)
        assertEquals("订正花径为正整数", empty.suggestion)
    }

    @Test
    fun `negative petal count lands failed`() {
        val state = host().render(petalCount = -1, flowerDiameter = 60, nowMs = 0L)
        assertTrue(state is MichelformState.Failed)
        val failed = state as MichelformState.Failed
        assertEquals("michelform-invalid-input", failed.reasonKey)
    }

    @Test
    fun `negative diameter lands failed`() {
        val state = host().render(petalCount = 6, flowerDiameter = -4, nowMs = 0L)
        assertTrue(state is MichelformState.Failed)
        val failed = state as MichelformState.Failed
        assertEquals("michelform-invalid-input", failed.reasonKey)
    }

    @Test
    fun `now ms passes through ready state`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, nowMs = 1700000000000L)
        val ready = state as MichelformState.Ready
        assertEquals(1700000000000L, ready.nowMs)
    }

    @Test
    fun `stats count a single ready call`() {
        val h = host()
        h.render(petalCount = 6, flowerDiameter = 60, nowMs = 11L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.readyCount)
        assertEquals(0, snapshot.degradedCount)
        assertEquals(0, snapshot.emptyCount)
        assertEquals(0, snapshot.failedCount)
        assertEquals(1, snapshot.totalCount)
        assertEquals(11L, snapshot.lastMs)
    }

    @Test
    fun `stats tally four states one each`() {
        val h = host()
        h.render(petalCount = 6, flowerDiameter = 60, nowMs = 1L)
        h.render(petalCount = 12, flowerDiameter = 60, nowMs = 2L)
        h.render(petalCount = 0, flowerDiameter = 60, nowMs = 3L)
        h.render(petalCount = -1, flowerDiameter = 60, nowMs = 4L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.readyCount)
        assertEquals(1, snapshot.degradedCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.failedCount)
        assertEquals(4, snapshot.totalCount)
        assertEquals(4L, snapshot.lastMs)
    }

    @Test
    fun `single diameter yields zero edge rise`() {
        val state = host().render(petalCount = 6, flowerDiameter = 1, nowMs = 0L)
        assertTrue(state is MichelformState.Ready)
        val ready = state as MichelformState.Ready
        assertEquals(60, ready.petal.perAngle)
        assertEquals(0, ready.petal.edgeRise)
    }

    @Test
    fun `thirty petals land degraded`() {
        val state = host().render(petalCount = 30, flowerDiameter = 120, nowMs = 0L)
        assertTrue(state is MichelformState.Degraded)
        val degraded = state as MichelformState.Degraded
        assertEquals(12, degraded.petal.perAngle)
        assertEquals(2, degraded.petal.edgeRise)
        assertTrue(degraded.petal.reducePetals)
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
