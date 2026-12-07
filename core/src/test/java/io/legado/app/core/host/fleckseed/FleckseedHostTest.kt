package io.legado.app.core.host.fleckseed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 金屑撒落单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 坐标恒在纸面内；回绕片数与去重片数由暴露的落点独立重算对照；同种子可复现。
 */
class FleckseedHostTest {

    private fun host() = FleckseedHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.total)
        assertEquals(0, h.state.placedCount)
        assertEquals(0, h.state.wrapCount)
        assertEquals(0, h.state.dedupCount)
        assertEquals(FleckseedStage.Empty, h.stage)
        assertEquals(FleckseedMark.PLAIN, h.lastMark)
    }

    @Test
    fun `one flake lands inside paper`() {
        val h = host()
        h.seed(seed = 7L, total = 1, width = 32, height = 32, nowMs = 0L)
        assertEquals(1, h.state.placedCount)
        val f = h.flakeAt(0)
        assertTrue(f.x in 0 until 32)
        assertTrue(f.y in 0 until 32)
    }

    @Test
    fun `same seed reproduces identical flakes`() {
        val a = host()
        val b = host()
        a.seed(seed = 7L, total = 8, width = 32, height = 32, nowMs = 0L)
        b.seed(seed = 7L, total = 8, width = 32, height = 32, nowMs = 0L)
        for (i in 0 until 8) {
            assertEquals(a.flakeAt(i), b.flakeAt(i))
        }
        assertEquals(a.state.wrapCount, b.state.wrapCount)
        assertEquals(a.state.dedupCount, b.state.dedupCount)
    }

    @Test
    fun `different seed yields different first flake`() {
        val a = host()
        val b = host()
        a.seed(seed = 1L, total = 8, width = 32, height = 32, nowMs = 0L)
        b.seed(seed = 2L, total = 8, width = 32, height = 32, nowMs = 0L)
        assertNotEquals(a.flakeAt(0), b.flakeAt(0))
    }

    @Test
    fun `wrap count matches recomputed flakes`() {
        val h = host()
        h.seed(seed = 21L, total = 16, width = 24, height = 24, nowMs = 0L)
        var wraps = 0
        for (i in 0 until 16) {
            if (h.flakeAt(i).wrapped) wraps++
        }
        assertEquals(wraps, h.state.wrapCount)
    }

    @Test
    fun `dedup count matches recomputed pairs`() {
        val h = host()
        h.seed(seed = 33L, total = 16, width = 12, height = 12, nowMs = 0L)
        val seen = HashSet<Long>()
        for (i in 0 until 16) {
            val f = h.flakeAt(i)
            seen.add(f.x.toLong() * 12 + f.y.toLong())
        }
        assertEquals(seen.size, h.state.dedupCount)
        assertTrue(h.state.dedupCount <= 16)
    }

    @Test
    fun `every coordinate stays inside paper`() {
        val h = host()
        h.seed(seed = 11L, total = 20, width = 16, height = 16, nowMs = 0L)
        for (i in 0 until 20) {
            val f = h.flakeAt(i)
            assertTrue(f.x in 0 until 16)
            assertTrue(f.y in 0 until 16)
        }
    }

    @Test
    fun `total zero lands empty stage`() {
        val h = host()
        h.seed(seed = 5L, total = 0, width = 16, height = 16, nowMs = 0L)
        assertEquals(0, h.state.placedCount)
        assertEquals(FleckseedStage.Empty, h.stage)
        assertEquals(FleckseedMark.EMPTY, h.lastMark)
        assertEquals("total-zero", h.lastHint)
        assertEquals(1, h.stats.placeholderCount)
    }

    @Test
    fun `negative total fails invalid`() {
        val h = host()
        h.seed(seed = 5L, total = -1, width = 16, height = 16, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FleckseedMark.INVALID, h.lastMark)
        assertEquals(FleckseedStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.seed(seed = 5L, total = 4, width = 16, height = 16, nowMs = -1L)
        assertEquals("negative-time", h.lastHint)
        assertEquals(FleckseedMark.INVALID, h.lastMark)
        assertEquals(FleckseedStage.Failed, h.stage)
    }

    @Test
    fun `zero width fails invalid`() {
        val h = host()
        h.seed(seed = 5L, total = 4, width = 0, height = 16, nowMs = 0L)
        assertEquals(FleckseedMark.INVALID, h.lastMark)
        assertEquals(FleckseedStage.Failed, h.stage)
    }

    @Test
    fun `width above max dim fails invalid`() {
        val h = host()
        h.seed(seed = 5L, total = 4, width = 1025, height = 16, nowMs = 0L)
        assertEquals("dim-out-of-range", h.lastHint)
        assertEquals(FleckseedStage.Failed, h.stage)
    }

    @Test
    fun `zero height fails invalid`() {
        val h = host()
        h.seed(seed = 5L, total = 4, width = 16, height = 0, nowMs = 0L)
        assertEquals(FleckseedMark.INVALID, h.lastMark)
        assertEquals(FleckseedStage.Failed, h.stage)
    }

    @Test
    fun `out of range flake returns blank record`() {
        val h = host()
        h.seed(seed = 9L, total = 3, width = 16, height = 16, nowMs = 0L)
        val f = h.flakeAt(9)
        assertEquals(0, f.x)
        assertEquals(0, f.y)
        assertEquals(false, f.wrapped)
    }

    @Test
    fun `reset clears stored flakes`() {
        val h = host()
        h.seed(seed = 9L, total = 5, width = 16, height = 16, nowMs = 0L)
        h.dispatch(FleckseedEvent.Reset)
        assertEquals(0, h.state.placedCount)
        assertEquals(FleckseedStage.Empty, h.stage)
        assertEquals(FleckseedMark.PLAIN, h.lastMark)
    }

    @Test
    fun `reorder flag follows integer rule`() {
        val h = host()
        h.seed(seed = 13L, total = 12, width = 20, height = 20, nowMs = 0L)
        val byWrap = h.state.wrapCount * 4 > h.state.total
        val byCollision = h.state.dedupCount * 4 < h.state.total
        assertEquals(byWrap || byCollision, h.state.copyKey == "fleckseed.reorder")
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.seed(seed = 5L, total = 6, width = 16, height = 16, nowMs = 0L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["placeholderCount"])
        assertTrue(snap["finishedCount"]!! + snap["clampedCount"]!! == 1)
    }
}
