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
    fun `尺寸下限闭端一边格合法落屑`() {
        // 纸面 [1,1024] 闭端：宽高恰为下限 1 不越界，金屑落点恒在唯一格内，装配成功。
        val h = host()
        h.seed(seed = 5L, total = 4, width = 1, height = 1, nowMs = 0L)
        assertEquals(4, h.state.placedCount)
        assertEquals(0, h.flakeAt(0).x)
        assertEquals(0, h.flakeAt(0).y)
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
        // eventTotal 只在 dispatch 入口累计；直接调 seed 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["placeholderCount"])
        assertTrue(snap["finishedCount"]!! + snap["clampedCount"]!! == 1)
    }

    @Test
    fun `综合批次分项计数快照键与提示带取值`() {
        val h = host()
        h.seed(seed = 5L, total = 6, width = 16, height = 16, nowMs = 0L)
        h.seed(seed = 5L, total = 0, width = 16, height = 16, nowMs = 0L)
        h.seed(seed = 5L, total = -1, width = 16, height = 16, nowMs = 0L)
        val s = h.stats
        // 直接调 seed 未走 dispatch，eventTotal=0
        assertEquals(0, s.eventTotal)
        assertEquals(1, s.placeholderCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertTrue(s.finishedCount + s.clampedCount == 1)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("placeholderCount"))
        val seeded = host().seed(seed = 5L, total = 6, width = 16, height = 16, nowMs = 0L)
        assertTrue(seeded.prompt.contains("6"))
    }

    @Test
    fun `满尺边界合法负索引空白复位不清零失败后面孔保留前态`() {
        val edge = host().seed(seed = 1L, total = 4, width = 1024, height = 1024, nowMs = 0L)
        assertTrue(edge.placedCount == 4)
        val blank = host().flakeAt(-1)
        assertEquals(0, blank.x)
        assertEquals(false, blank.wrapped)

        val h = host()
        h.seed(seed = 9L, total = 5, width = 16, height = 16, nowMs = 0L)
        h.dispatch(FleckseedEvent.Reset)
        h.seed(seed = 9L, total = 5, width = 16, height = 16, nowMs = 0L)
        assertTrue(h.stats.finishedCount + h.stats.clampedCount == 2)

        val h2 = host()
        h2.seed(seed = 5L, total = 6, width = 16, height = 16, nowMs = 0L)
        val before = h2.state.copyKey
        h2.seed(seed = 5L, total = -1, width = 16, height = 16, nowMs = 0L)
        assertEquals(before, h2.state.copyKey)
        assertEquals(1, h2.stats.invalidCount)
    }
}
