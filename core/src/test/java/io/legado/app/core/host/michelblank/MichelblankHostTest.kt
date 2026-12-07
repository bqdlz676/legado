package io.legado.app.core.host.michelblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 含笑纹空态兜底纯 JVM 单测：三种空态文案键与建议逐条断言具体值——改坏行为即变红。
 */
class MichelblankHostTest {

    private fun host() = MichelblankHost()

    @Test
    fun `petal zero lands empty with advice`() {
        val state = host().render(petalCount = 0, flowerDiameter = 60, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Empty)
        val empty = state as MichelblankState.Empty
        assertEquals("michelblank-petal-zero", empty.reasonKey)
        assertEquals("先补瓣数再出纹", empty.suggestion)
    }

    @Test
    fun `diameter zero lands empty with advice`() {
        val state = host().render(petalCount = 6, flowerDiameter = 0, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Empty)
        val empty = state as MichelblankState.Empty
        assertEquals("michelblank-diameter-invalid", empty.reasonKey)
        assertEquals("花径须为正整数", empty.suggestion)
    }

    @Test
    fun `diameter negative lands empty invalid`() {
        val state = host().render(petalCount = 6, flowerDiameter = -3, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Empty)
        val empty = state as MichelblankState.Empty
        assertEquals("michelblank-diameter-invalid", empty.reasonKey)
    }

    @Test
    fun `flower zero lands empty with advice`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, flowerCount = 0, nowMs = 0L)
        assertTrue(state is MichelblankState.Empty)
        val empty = state as MichelblankState.Empty
        assertEquals("michelblank-flower-zero", empty.reasonKey)
        assertEquals("添注花数再排布", empty.suggestion)
    }

    @Test
    fun `all valid layout lands ready`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Ready)
        val ready = state as MichelblankState.Ready
        assertEquals(6, ready.layout.petalCount)
        assertEquals(60, ready.layout.flowerDiameter)
        assertEquals(4, ready.layout.flowerCount)
    }

    @Test
    fun `diameter thinner than petals lands degraded`() {
        val state = host().render(petalCount = 12, flowerDiameter = 8, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Degraded)
        val degraded = state as MichelblankState.Degraded
        assertEquals("michelblank-diameter-thin", degraded.reasonKey)
        assertEquals(12, degraded.layout.petalCount)
    }

    @Test
    fun `negative petal count lands failed`() {
        val state = host().render(petalCount = -1, flowerDiameter = 60, flowerCount = 4, nowMs = 0L)
        assertTrue(state is MichelblankState.Failed)
        val failed = state as MichelblankState.Failed
        assertEquals("michelblank-invalid-input", failed.reasonKey)
    }

    @Test
    fun `negative flower count lands failed`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, flowerCount = -2, nowMs = 0L)
        assertTrue(state is MichelblankState.Failed)
        val failed = state as MichelblankState.Failed
        assertEquals("michelblank-invalid-input", failed.reasonKey)
    }

    @Test
    fun `now ms passes through ready state`() {
        val state = host().render(petalCount = 6, flowerDiameter = 60, flowerCount = 4, nowMs = 1700000000055L)
        val ready = state as MichelblankState.Ready
        assertEquals(1700000000055L, ready.nowMs)
    }

    @Test
    fun `stats tally petal zero twice`() {
        val h = host()
        h.render(petalCount = 0, flowerDiameter = 60, flowerCount = 4, nowMs = 1L)
        h.render(petalCount = 0, flowerDiameter = 60, flowerCount = 4, nowMs = 2L)
        val snapshot = h.stats()
        assertEquals(2, snapshot.emptyCount)
        assertEquals(2, snapshot.petalZeroCount)
        assertEquals(0, snapshot.diameterInvalidCount)
        assertEquals(0, snapshot.flowerZeroCount)
    }

    @Test
    fun `stats tally diameter invalid twice`() {
        val h = host()
        h.render(petalCount = 6, flowerDiameter = 0, flowerCount = 4, nowMs = 1L)
        h.render(petalCount = 6, flowerDiameter = -3, flowerCount = 4, nowMs = 2L)
        val snapshot = h.stats()
        assertEquals(2, snapshot.emptyCount)
        assertEquals(2, snapshot.diameterInvalidCount)
        assertEquals(0, snapshot.petalZeroCount)
        assertEquals(0, snapshot.flowerZeroCount)
    }

    @Test
    fun `stats tally flower zero once`() {
        val h = host()
        h.render(petalCount = 6, flowerDiameter = 60, flowerCount = 0, nowMs = 1L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.flowerZeroCount)
    }

    @Test
    fun `stats tally four states one each`() {
        val h = host()
        h.render(petalCount = 6, flowerDiameter = 60, flowerCount = 4, nowMs = 1L)
        h.render(petalCount = 12, flowerDiameter = 8, flowerCount = 4, nowMs = 2L)
        h.render(petalCount = 0, flowerDiameter = 60, flowerCount = 4, nowMs = 3L)
        h.render(petalCount = -1, flowerDiameter = 60, flowerCount = 4, nowMs = 4L)
        val snapshot = h.stats()
        assertEquals(1, snapshot.readyCount)
        assertEquals(1, snapshot.degradedCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.failedCount)
        assertEquals(4, snapshot.totalCount)
        assertEquals(4L, snapshot.lastMs)
    }

    @Test
    fun `ready layout carries original integers`() {
        val state = host().render(petalCount = 9, flowerDiameter = 72, flowerCount = 3, nowMs = 9L)
        val ready = state as MichelblankState.Ready
        assertEquals(9, ready.layout.petalCount)
        assertEquals(72, ready.layout.flowerDiameter)
        assertEquals(3, ready.layout.flowerCount)
        assertEquals(9L, ready.nowMs)
    }

    @Test
    fun `fresh host stats are empty`() {
        val snapshot = host().stats()
        assertEquals(0, snapshot.readyCount)
        assertEquals(0, snapshot.degradedCount)
        assertEquals(0, snapshot.emptyCount)
        assertEquals(0, snapshot.failedCount)
        assertEquals(0, snapshot.petalZeroCount)
        assertEquals(0, snapshot.diameterInvalidCount)
        assertEquals(0, snapshot.flowerZeroCount)
        assertEquals(0, snapshot.totalCount)
        assertEquals(0L, snapshot.lastMs)
    }
}
