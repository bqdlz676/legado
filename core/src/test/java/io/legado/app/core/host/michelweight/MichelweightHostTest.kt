package io.legado.app.core.host.michelweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 含笑纹压深称量纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MichelweightHostTest {

    private fun host() = MichelweightHost()

    @Test
    fun `depth four thickness ten lands ready`() {
        val state = host().render(pressDepth = 4, paperThickness = 10, nowMs = 0L)
        assertTrue(state is MichelweightState.Ready)
        val ready = state as MichelweightState.Ready
        assertEquals(4, ready.impression.reliefHeight)
        assertEquals(6, ready.impression.safeThreshold)
        assertFalse(ready.impression.pierced)
        assertEquals(4, ready.impression.suggestedDepth)
    }

    @Test
    fun `depth seven pierced lands degraded`() {
        val state = host().render(pressDepth = 7, paperThickness = 10, nowMs = 0L)
        assertTrue(state is MichelweightState.Degraded)
        val degraded = state as MichelweightState.Degraded
        assertEquals(7, degraded.impression.reliefHeight)
        assertEquals(6, degraded.impression.safeThreshold)
        assertTrue(degraded.impression.pierced)
        assertEquals(4, degraded.impression.suggestedDepth)
        assertEquals("michelweight-pierced", degraded.reasonKey)
    }

    @Test
    fun `depth six equals threshold stays ready boundary`() {
        val state = host().render(pressDepth = 6, paperThickness = 10, nowMs = 0L)
        assertTrue(state is MichelweightState.Ready)
        val ready = state as MichelweightState.Ready
        assertFalse(ready.impression.pierced)
        assertEquals(6, ready.impression.suggestedDepth)
    }

    @Test
    fun `depth zero lands empty with advice`() {
        val state = host().render(pressDepth = 0, paperThickness = 10, nowMs = 0L)
        assertTrue(state is MichelweightState.Empty)
        val empty = state as MichelweightState.Empty
        assertEquals("michelweight-depth-zero", empty.reasonKey)
        assertEquals("下压压深至安全区间再成纹", empty.suggestion)
    }

    @Test
    fun `thickness zero lands failed`() {
        val state = host().render(pressDepth = 4, paperThickness = 0, nowMs = 0L)
        assertTrue(state is MichelweightState.Failed)
        val failed = state as MichelweightState.Failed
        assertEquals("michelweight-invalid-input", failed.reasonKey)
    }

    @Test
    fun `negative depth lands failed`() {
        val state = host().render(pressDepth = -2, paperThickness = 10, nowMs = 0L)
        assertTrue(state is MichelweightState.Failed)
        val failed = state as MichelweightState.Failed
        assertEquals("michelweight-invalid-input", failed.reasonKey)
    }

    @Test
    fun `thickness seven depth five pierced`() {
        val state = host().render(pressDepth = 5, paperThickness = 7, nowMs = 0L)
        assertTrue(state is MichelweightState.Degraded)
        val degraded = state as MichelweightState.Degraded
        assertEquals(4, degraded.impression.safeThreshold)
        assertTrue(degraded.impression.pierced)
        assertEquals(2, degraded.impression.suggestedDepth)
    }

    @Test
    fun `thickness seven depth three lands ready`() {
        val state = host().render(pressDepth = 3, paperThickness = 7, nowMs = 0L)
        assertTrue(state is MichelweightState.Ready)
        val ready = state as MichelweightState.Ready
        assertEquals(4, ready.impression.safeThreshold)
        assertFalse(ready.impression.pierced)
        assertEquals(3, ready.impression.suggestedDepth)
    }

    @Test
    fun `depth four thickness seven stays ready boundary`() {
        val state = host().render(pressDepth = 4, paperThickness = 7, nowMs = 0L)
        assertTrue(state is MichelweightState.Ready)
        val ready = state as MichelweightState.Ready
        assertFalse(ready.impression.pierced)
        assertEquals(4, ready.impression.suggestedDepth)
    }

    @Test
    fun `depth five thickness five pierced`() {
        val state = host().render(pressDepth = 5, paperThickness = 5, nowMs = 0L)
        assertTrue(state is MichelweightState.Degraded)
        val degraded = state as MichelweightState.Degraded
        assertEquals(3, degraded.impression.safeThreshold)
        assertTrue(degraded.impression.pierced)
        assertEquals(2, degraded.impression.suggestedDepth)
    }

    @Test
    fun `now ms passes through ready state`() {
        val state = host().render(pressDepth = 4, paperThickness = 10, nowMs = 1700000000033L)
        val ready = state as MichelweightState.Ready
        assertEquals(1700000000033L, ready.nowMs)
    }

    @Test
    fun `stats tally four states one each`() {
        val h = host()
        h.render(pressDepth = 4, paperThickness = 10, nowMs = 1L)
        h.render(pressDepth = 7, paperThickness = 10, nowMs = 2L)
        h.render(pressDepth = 0, paperThickness = 10, nowMs = 3L)
        h.render(pressDepth = 4, paperThickness = 0, nowMs = 4L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.readyCount)
        assertEquals(1, snapshot.degradedCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.failedCount)
        assertEquals(4, snapshot.totalCount)
        assertEquals(4L, snapshot.lastMs)
    }

    @Test
    fun `relief height equals press depth`() {
        val state = host().render(pressDepth = 9, paperThickness = 20, nowMs = 0L)
        val ready = state as MichelweightState.Ready
        assertEquals(9, ready.impression.reliefHeight)
    }

    @Test
    fun `pierced suggestion sits below safe threshold`() {
        val state = host().render(pressDepth = 9, paperThickness = 10, nowMs = 0L)
        val degraded = state as MichelweightState.Degraded
        assertTrue(degraded.impression.suggestedDepth < degraded.impression.safeThreshold)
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
