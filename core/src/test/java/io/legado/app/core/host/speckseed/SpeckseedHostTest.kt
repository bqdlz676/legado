package io.legado.app.core.host.speckseed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斑纹布点单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 坐标落在模版宽高内；同种子同模版可复现；重合重抽一次，仍重合则作废。
 */
class SpeckseedHostTest {

    private fun host() = SpeckseedHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.validCount)
        assertEquals(0, h.state.retryCount)
        assertEquals(0, h.state.rejectedCount)
        assertEquals(0, h.state.spots.size)
        assertEquals(SpeckseedStage.Empty, h.stage)
        assertEquals(SpeckseedMark.PLAIN, h.lastMark)
    }

    @Test
    fun `same seed reproduces identical spots`() {
        val a = host()
        val b = host()
        a.scatter(seed = 7L, count = 6, width = 8, height = 8, nowMs = 0L)
        b.scatter(seed = 7L, count = 6, width = 8, height = 8, nowMs = 0L)
        assertEquals(a.state.validCount, b.state.validCount)
        assertEquals(a.state.retryCount, b.state.retryCount)
        assertEquals(a.state.spots, b.state.spots)
    }

    @Test
    fun `different seeds produce different layouts`() {
        val a = host()
        val b = host()
        a.scatter(seed = 1L, count = 8, width = 10, height = 10, nowMs = 0L)
        b.scatter(seed = 2L, count = 8, width = 10, height = 10, nowMs = 0L)
        assertNotEquals(a.state.spots, b.state.spots)
    }

    @Test
    fun `every coordinate stays inside template`() {
        val h = host()
        h.scatter(seed = 11L, count = 12, width = 6, height = 7, nowMs = 0L)
        for (p in h.state.spots) {
            assertTrue(p.x >= 0 && p.x < 6)
            assertTrue(p.y >= 0 && p.y < 7)
        }
    }

    @Test
    fun `valid count never exceeds requested count`() {
        val h = host()
        h.scatter(seed = 21L, count = 9, width = 5, height = 5, nowMs = 0L)
        assertTrue(h.state.validCount <= 9)
        assertEquals(9, h.state.requestedCount)
    }

    @Test
    fun `placed spots have no duplicate coordinate`() {
        val h = host()
        h.scatter(seed = 33L, count = 10, width = 6, height = 6, nowMs = 0L)
        for (i in h.state.spots.indices) {
            for (j in i + 1 until h.state.spots.size) {
                val a = h.state.spots[i]
                val b = h.state.spots[j]
                assertTrue(a.x != b.x || a.y != b.y)
            }
        }
    }

    @Test
    fun `spot at out of range returns placeholder`() {
        val h = host()
        h.scatter(seed = 5L, count = 3, width = 4, height = 4, nowMs = 0L)
        val ph = h.spotAt(99)
        assertEquals(-1, ph.x)
        assertEquals(-1, ph.y)
        assertEquals(false, ph.retried)
    }

    @Test
    fun `spot at valid index matches face list`() {
        val h = host()
        h.scatter(seed = 9L, count = 4, width = 5, height = 5, nowMs = 0L)
        assertEquals(h.state.spots[0], h.spotAt(0))
    }

    @Test
    fun `zero count fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = 0, width = 4, height = 4, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SpeckseedMark.INVALID, h.lastMark)
        assertEquals(SpeckseedStage.Failed, h.stage)
        assertEquals("count-out-of-range", h.lastHint)
    }

    @Test
    fun `negative count fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = -3, width = 4, height = 4, nowMs = 0L)
        assertEquals(SpeckseedMark.INVALID, h.lastMark)
        assertEquals(SpeckseedStage.Failed, h.stage)
    }

    @Test
    fun `zero width fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = 4, width = 0, height = 4, nowMs = 0L)
        assertEquals(SpeckseedMark.INVALID, h.lastMark)
        assertEquals(SpeckseedStage.Failed, h.stage)
        assertEquals("dim-out-of-range", h.lastHint)
    }

    @Test
    fun `zero height fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = 4, width = 4, height = 0, nowMs = 0L)
        assertEquals(SpeckseedMark.INVALID, h.lastMark)
        assertEquals(SpeckseedStage.Failed, h.stage)
    }

    @Test
    fun `width above max dim fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = 4, width = 257, height = 4, nowMs = 0L)
        assertEquals(SpeckseedStage.Failed, h.stage)
    }

    // 边界值恰好等于上限：斑数/宽/高判定式为 `> 256` 才越界（Host:67-70），等于 256 不命中；
    // 手算：count=256、width=256、height=256、nowMs=0，非负非越界 → 不落 Failed，请求斑数与模版宽高原样留痕。
    @Test
    fun `边界等于上限 256 不判非法`() {
        val h = host()
        h.scatter(seed = 5L, count = 256, width = 256, height = 256, nowMs = 0L)
        assertTrue(h.stage != SpeckseedStage.Failed)
        assertEquals(256, h.state.requestedCount)
        assertEquals(256, h.state.width)
        assertEquals(256, h.state.height)
    }

    // 边界值恰好等于下限：斑数/宽/高判定式为 `<= 0` 才判非正（Host:67-70），等于 1 不命中；
    // 手算：count=1、width=1、height=1，唯一格 (0,0) 一次落位无重合 → Ready，有效 1 斑。
    @Test
    fun `边界等于下限 1 落 Ready`() {
        val h = host()
        h.scatter(seed = 5L, count = 1, width = 1, height = 1, nowMs = 0L)
        assertEquals(SpeckseedStage.Ready, h.stage)
        assertEquals(1, h.state.validCount)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.scatter(seed = 5L, count = 4, width = 4, height = 4, nowMs = -1L)
        assertEquals(SpeckseedMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(SpeckseedStage.Failed, h.stage)
    }

    @Test
    fun `negative seed is accepted`() {
        val h = host()
        h.scatter(seed = -7L, count = 3, width = 4, height = 4, nowMs = 0L)
        assertEquals(-7L, h.state.seed)
        assertTrue(h.stage != SpeckseedStage.Failed)
    }

    @Test
    fun `one by one template rejects second colliding spot`() {
        val h = host()
        h.scatter(seed = 13L, count = 2, width = 1, height = 1, nowMs = 0L)
        assertEquals(1, h.state.validCount)
        assertEquals(1, h.state.rejectedCount)
        assertEquals(SpeckseedStage.Degraded, h.stage)
        assertEquals("speckseed.sparse", h.state.copyKey)
    }

    @Test
    fun `retry flag matches rejected bookkeeping`() {
        val h = host()
        h.scatter(seed = 17L, count = 2, width = 1, height = 1, nowMs = 0L)
        val retriedPlaced = h.state.spots.count { it.retried }
        assertEquals(0, retriedPlaced)
        assertEquals(h.state.retryCount >= h.state.rejectedCount, true)
    }

    @Test
    fun `reset clears stored layout`() {
        val h = host()
        h.scatter(seed = 9L, count = 3, width = 3, height = 3, nowMs = 0L)
        h.dispatch(SpeckseedEvent.Reset)
        assertEquals(0, h.state.validCount)
        assertEquals(0, h.state.spots.size)
        assertEquals(SpeckseedStage.Empty, h.stage)
    }

    @Test
    fun `dispatch scatter increments event total`() {
        val h = host()
        h.dispatch(SpeckseedEvent.Scatter(seed = 4L, count = 2, width = 3, height = 3, nowMs = 0L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(2, h.state.requestedCount)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在事件入口 dispatch 打点（Host.kt:55），走 Scatter 事件而非直调 scatter。
        h.dispatch(SpeckseedEvent.Scatter(seed = 5L, count = 2, width = 1, height = 1, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["clampedCount"])
    }
}
