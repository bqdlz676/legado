package io.legado.app.core.host.flingedge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边界判定单测：逐条对照派单判据，断言均为具体值。
 * 全程整数运算，nowMs 由入参携带，不读系统时钟。
 */
class FlingedgeHostTest {

    @Test
    fun `fresh host starts empty with zero baseline`() {
        val h = FlingedgeHost()
        assertTrue(h.state is EdgeHostState.Empty)
        assertEquals(0L, h.state.snapshot().scrollablePx)
    }

    @Test
    fun `middle offset keeps both margins and stays ready`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 500, nowMs = 41L))
        val s = h.state.snapshot()
        assertTrue(h.state is EdgeHostState.Ready)
        assertEquals(700L, s.scrollablePx)
        assertEquals(200L, s.remainingTop)
        assertEquals(500L, s.remainingBottom)
        assertFalse(s.atTop)
        assertFalse(s.atBottom)
        assertEquals(0L, s.reboundPx)
        assertEquals(1, s.direction)
        assertEquals(EdgeMark.PLAIN, h.mark)
    }

    @Test
    fun `zero offset touches top with no overshoot`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 500, nowMs = 42L))
        val s = h.state.snapshot()
        assertTrue(s.atTop)
        assertFalse(s.atBottom)
        assertEquals(0L, s.remainingTop)
        assertEquals(EdgeMark.EDGE_HIT, h.mark)
    }

    @Test
    fun `scrollable offset touches bottom with no overshoot`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 700L, velocityPxS = -300, nowMs = 43L))
        val s = h.state.snapshot()
        assertTrue(s.atBottom)
        assertEquals(0L, s.remainingBottom)
        assertEquals(-1, s.direction)
    }

    @Test
    fun `top overshoot counts rebound distance`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = -50L, velocityPxS = -300, nowMs = 44L))
        val s = h.state.snapshot()
        assertTrue(h.state is EdgeHostState.Degraded)
        assertEquals(50L, s.topOvershoot)
        assertEquals(0L, s.bottomOvershoot)
        assertEquals(50L, s.reboundPx)
        assertEquals(0L, s.remainingTop)
    }

    @Test
    fun `bottom overshoot counts rebound distance`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 760L, velocityPxS = 300, nowMs = 45L))
        val s = h.state.snapshot()
        assertTrue(h.state is EdgeHostState.Degraded)
        assertEquals(0L, s.topOvershoot)
        assertEquals(60L, s.bottomOvershoot)
        assertEquals(60L, s.reboundPx)
        assertEquals(0L, s.remainingBottom)
    }

    @Test
    fun `content shorter than viewport degrades to non scrollable`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 200L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 0, nowMs = 46L))
        val s = h.state.snapshot()
        assertTrue(h.state is EdgeHostState.Degraded)
        assertEquals(0L, s.scrollablePx)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `zero viewport height enters failed`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 0L, offsetPx = 0L, velocityPxS = 0, nowMs = 47L))
        assertTrue(h.state is EdgeHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `viewport beyond upper bound enters failed`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = EdgeSpec.MAX_VIEWPORT + 1L, offsetPx = 0L, velocityPxS = 0, nowMs = 47L))
        assertTrue(h.state is EdgeHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative content height enters failed`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = -10L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 0, nowMs = 48L))
        assertTrue(h.state is EdgeHostState.Failed)
    }

    @Test
    fun `offset beyond overflow guard enters failed`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = EdgeSpec.MAX_OFFSET + 1L, velocityPxS = 0, nowMs = 49L))
        assertTrue(h.state is EdgeHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero velocity direction stays neutral`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 0, nowMs = 50L))
        assertEquals(0, h.state.snapshot().direction)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 500, nowMs = 51L))
        h.dispatch(EdgeEvent.Reset)
        assertTrue(h.state is EdgeHostState.Empty)
        assertEquals(0L, h.state.snapshot().offsetPx)
    }

    @Test
    fun `stats snapshot carries five stable keys`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 500, nowMs = 52L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["assessCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `速度内容越界判失败偏移恰上限合法快照回带时刻`() {
        val overVelocity = FlingedgeHost()
        overVelocity.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 1_000_001, nowMs = 1L))
        assertTrue(overVelocity.state is EdgeHostState.Failed)

        val overContent = FlingedgeHost()
        overContent.dispatch(EdgeEvent.Assess(contentHeight = 100_000_001L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 0, nowMs = 1L))
        assertTrue(overContent.state is EdgeHostState.Failed)

        val atLimit = FlingedgeHost()
        atLimit.dispatch(EdgeEvent.Assess(contentHeight = 100_000_000L, viewportHeight = 300L, offsetPx = EdgeSpec.MAX_OFFSET, velocityPxS = 0, nowMs = 1L))
        assertTrue(atLimit.state !is EdgeHostState.Failed)

        val ready = FlingedgeHost()
        ready.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 500, nowMs = 41L))
        assertEquals(41L, ready.state.snapshot().nowMs)
    }

    @Test
    fun `综合批次各计数与复位保留统计`() {
        val h = FlingedgeHost()
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 200L, velocityPxS = 500, nowMs = 1L))
        h.dispatch(EdgeEvent.Assess(contentHeight = 200L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 0, nowMs = 2L))
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 0L, velocityPxS = 500, nowMs = 3L))
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 300L, offsetPx = 700L, velocityPxS = -300, nowMs = 4L))
        h.dispatch(EdgeEvent.Assess(contentHeight = 1000L, viewportHeight = 0L, offsetPx = 0L, velocityPxS = 0, nowMs = 5L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        // edgeHit 命中顶/底/回弹：#2 顶、#3 顶、#4 底（offset=700 达 scrollable=700），共 3 次
        assertEquals(3, s.edgeHitCount)
        assertEquals(1, s.degradedCount)
        assertEquals(4, s.assessCount)

        h.dispatch(EdgeEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        // Reset 不清累计统计，edgeHitCount 保留 3
        assertEquals(3, h.stats.edgeHitCount)
        assertTrue(h.state is EdgeHostState.Empty)
    }

    private fun EdgeHostState.snapshot(): EdgeSnapshot = when (this) {
        is EdgeHostState.Ready -> snapshot
        is EdgeHostState.Degraded -> snapshot
        is EdgeHostState.Empty -> snapshot
        is EdgeHostState.Failed -> snapshot
    }
}
