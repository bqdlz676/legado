package io.legado.app.core.host.scrollblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴空态判定单测：逐条对照派单判据，断言均为具体值。
 * 文案键与建议为内置固定值，nowMs 由入参携带。
 */
class ScrollblankHostTest {

    @Test
    fun `fresh host starts empty with baseline placeholder`() {
        val h = ScrollblankHost()
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.ZeroTotal, h.state.snap().kind)
        assertEquals("", h.state.snap().copyKey)
    }

    @Test
    fun `zero total length gives zero total empty`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 0L, unrolledLen = 0L, axleDiameter = 10, nowMs = 61L))
        val s = h.state.snap()
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.ZeroTotal, s.kind)
        assertEquals("scroll.blank.zero_total", s.copyKey)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero axle diameter gives axle invalid failed`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 100L, axleDiameter = 0, nowMs = 62L))
        val s = h.state.snap()
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(BlankKind.AxleInvalid, s.kind)
        assertEquals("scroll.blank.axle_invalid", s.copyKey)
    }

    @Test
    fun `negative axle diameter gives axle invalid failed`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 100L, axleDiameter = -5, nowMs = 63L))
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(BlankKind.AxleInvalid, h.state.snap().kind)
    }

    @Test
    fun `unrolled beyond total gives over unrolled degraded`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 1200L, axleDiameter = 10, nowMs = 64L))
        val s = h.state.snap()
        assertTrue(h.state is BlankHostState.Degraded)
        assertEquals(BlankKind.OverUnrolled, s.kind)
        assertEquals("scroll.blank.over_unrolled", s.copyKey)
    }

    @Test
    fun `self consistent inputs give normal ready`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 500L, axleDiameter = 10, nowMs = 65L))
        val s = h.state.snap()
        assertTrue(h.state is BlankHostState.Ready)
        assertEquals(BlankKind.Normal, s.kind)
        assertEquals("", s.copyKey)
        assertTrue(s.suggestions.isEmpty())
    }

    @Test
    fun `axle invalid wins over zero total`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 0L, unrolledLen = 0L, axleDiameter = 0, nowMs = 66L))
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(BlankKind.AxleInvalid, h.state.snap().kind)
    }

    @Test
    fun `zero total wins over over unrolled`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 0L, unrolledLen = 50L, axleDiameter = 10, nowMs = 67L))
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.ZeroTotal, h.state.snap().kind)
    }

    @Test
    fun `data missing enters failed with recorded reason`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.DataMissing("卷轴数据尚未加载"))
        val s = h.state.snap()
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals("卷轴数据尚未加载", s.reason)
        assertEquals(BlankMark.INVALID, h.mark)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 500L, axleDiameter = 10, nowMs = 68L))
        h.dispatch(BlankEvent.Reset)
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.ZeroTotal, h.state.snap().kind)
    }

    @Test
    fun `stats snapshot carries six stable keys`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 500L, axleDiameter = 10, nowMs = 69L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["inspectCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `zero total carries two built in suggestions`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 0L, unrolledLen = 0L, axleDiameter = 10, nowMs = 70L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    @Test
    fun `axle invalid carries two built in suggestions`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 100L, axleDiameter = 0, nowMs = 71L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    @Test
    fun `over unrolled carries two built in suggestions`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 1200L, axleDiameter = 10, nowMs = 72L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    @Test
    fun `normal state suggestions are empty`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 500L, axleDiameter = 10, nowMs = 73L))
        assertTrue(h.state.snap().suggestions.isEmpty())
    }

    @Test
    fun `negative total length falls into zero total`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = -10L, unrolledLen = 0L, axleDiameter = 10, nowMs = 74L))
        assertTrue(h.state is BlankHostState.Empty)
        assertEquals(BlankKind.ZeroTotal, h.state.snap().kind)
    }

    @Test
    fun `negative unrolled length falls into over unrolled`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = -1L, axleDiameter = 10, nowMs = 75L))
        assertTrue(h.state is BlankHostState.Degraded)
        assertEquals(BlankKind.OverUnrolled, h.state.snap().kind)
    }

    @Test
    fun `inspect after failed is rejected and counted`() {
        val h = ScrollblankHost()
        h.dispatch(BlankEvent.DataMissing("缺数据"))
        h.dispatch(BlankEvent.Inspect(totalLen = 1000L, unrolledLen = 100L, axleDiameter = 10, nowMs = 76L))
        assertTrue(h.state is BlankHostState.Failed)
        assertEquals(2, h.stats.invalidCount)
    }

    private fun BlankHostState.snap(): BlankSnapshot = when (this) {
        is BlankHostState.Ready -> snapshot
        is BlankHostState.Degraded -> snapshot
        is BlankHostState.Empty -> snapshot
        is BlankHostState.Failed -> snapshot
    }
}
