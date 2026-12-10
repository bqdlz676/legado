package io.legado.app.core.host.flingblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滚动空态判定单测：逐条对照派单判据，断言均为具体值。
 * 文案键与建议为内置固定值，nowMs 由入参携带。
 */
class FlingblankHostTest {

    @Test
    fun `fresh host starts empty with baseline placeholder`() {
        val h = FlingblankHost()
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.TooShort, h.state.snapshot().kind)
        assertEquals("", h.state.snapshot().copyKey)
    }

    @Test
    fun `scrollable content with moving velocity is ready normal`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 61L))
        val s = h.state.snapshot()
        assertTrue(h.state is BlankHostState.Ready)
        assertEquals(BlankKind.Normal, s.kind)
        assertEquals("", s.copyKey)
        assertTrue(s.suggestions.isEmpty())
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `content shorter than viewport gives too short copy and suggestions`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 200L, viewportHeight = 300L, velocityPxS = 500, nowMs = 62L))
        val s = h.state.snapshot()
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.TooShort, s.kind)
        assertEquals("fling.blank.too_short", s.copyKey)
        assertEquals(2, s.suggestions.size)
    }

    @Test
    fun `zero velocity gives zero velocity copy and suggestions`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 0, nowMs = 63L))
        val s = h.state.snapshot()
        assertTrue(h.state is BlankHostState.Degraded)
        assertEquals(BlankKind.ZeroVelocity, s.kind)
        assertEquals("fling.blank.zero_velocity", s.copyKey)
        assertEquals(2, s.suggestions.size)
    }

    @Test
    fun `zero viewport height enters invalid failed`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 0L, velocityPxS = 0, nowMs = 64L))
        val s = h.state.snapshot()
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(BlankKind.Invalid, s.kind)
        assertEquals("fling.blank.invalid", s.copyKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative content height enters invalid failed`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = -5L, viewportHeight = 300L, velocityPxS = 0, nowMs = 65L))
        assertTrue(h.state is BlankHostState.Failed)
    }

    @Test
    fun `too short takes precedence over zero velocity`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 200L, viewportHeight = 300L, velocityPxS = 0, nowMs = 66L))
        val s = h.state.snapshot()
        assertEquals(BlankKind.TooShort, s.kind)
        assertTrue(h.state is BlankHostState.Empty)
    }

    @Test
    fun `invalid wins over too short`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 200L, viewportHeight = 0L, velocityPxS = 0, nowMs = 67L))
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(BlankKind.Invalid, h.state.snapshot().kind)
    }

    @Test
    fun `data missing enters failed with recorded reason`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.DataMissing("排版数据尚未加载"))
        val s = h.state.snapshot()
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals("排版数据尚未加载", s.reason)
        assertEquals(FlingBlankMark.INVALID, h.mark)
    }

    @Test
    fun `evaluate after failed is rejected and counted`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.DataMissing("缺数据"))
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 68L))
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `invalid state carries two built in suggestions`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = -1L, viewportHeight = 300L, velocityPxS = 0, nowMs = 69L))
        assertEquals(2, h.state.snapshot().suggestions.size)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 70L))
        h.dispatch(BlankEvent.Reset)
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.TooShort, h.state.snapshot().kind)
    }

    @Test
    fun `stats snapshot carries five stable keys`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 71L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["evaluateCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `超上限内容速度非法等长落短快照回带时刻`() {
        val overContent = FlingblankHost()
        overContent.dispatch(BlankEvent.Evaluate(contentHeight = 100_000_001L, viewportHeight = 300L, velocityPxS = 0, nowMs = 1L))
        assertTrue(overContent.state is BlankHostState.Failed)

        val overVelocity = FlingblankHost()
        overVelocity.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 1_000_001, nowMs = 1L))
        assertTrue(overVelocity.state is BlankHostState.Failed)
        val negVelocity = FlingblankHost()
        negVelocity.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = -1_000_001, nowMs = 1L))
        assertTrue(negVelocity.state is BlankHostState.Failed)

        val equal = FlingblankHost()
        equal.dispatch(BlankEvent.Evaluate(contentHeight = 300L, viewportHeight = 300L, velocityPxS = 500, nowMs = 2L))
        assertTrue(equal.state is BlankHostState.Empty)

        val ready = FlingblankHost()
        ready.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 61L))
        assertEquals(61L, ready.state.snapshot().nowMs)
        assertEquals("", ready.state.snapshot().reason)
    }

    @Test
    fun `综合批次各计数与复位保留统计`() {
        val h = FlingblankHost()
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 500, nowMs = 1L))
        h.dispatch(BlankEvent.Evaluate(contentHeight = 200L, viewportHeight = 300L, velocityPxS = 500, nowMs = 2L))
        h.dispatch(BlankEvent.Evaluate(contentHeight = 1000L, viewportHeight = 300L, velocityPxS = 0, nowMs = 3L))
        h.dispatch(BlankEvent.DataMissing("缺数据"))
        h.dispatch(BlankEvent.Evaluate(contentHeight = -5L, viewportHeight = 300L, velocityPxS = 0, nowMs = 4L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.blankCount)
        assertEquals(2, s.invalidCount)
        assertEquals(3, s.evaluateCount)

        h.dispatch(BlankEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertTrue(h.state is BlankHostState.Empty)
    }

    private fun BlankHostState.snapshot(): BlankSnapshot = when (this) {
        is BlankHostState.Ready -> snapshot
        is BlankHostState.Degraded -> snapshot
        is BlankHostState.Empty -> snapshot
        is BlankHostState.Failed -> snapshot
    }
}
