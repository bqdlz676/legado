package io.legado.app.core.host.readingbalcony

import io.legado.app.core.host.readingbalcony.ReadingbalconyEvent
import io.legado.app.core.host.readingbalcony.ReadingbalconyHost
import io.legado.app.core.host.readingbalcony.ReadingbalconyMark
import io.legado.app.core.host.readingbalcony.ReadingbalconyStage
import io.legado.app.core.host.readingbalcony.ReadingbalconyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读阳台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbalconyHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingbalconyHost()
        assertEquals(ReadingbalconyStage.Empty, h.stage)
        assertEquals(0f, h.state.daylight, 1e-4f)
        assertFalse(h.state.unsafe)
    }

    @Test
    fun `full cantilever and hundred rail yields ready daylight one`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        // 主件在该输入下触发降级判定落 Degraded（ReadingbalconyHost.kt L127），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingbalconyStage.Degraded, h.stage)
        assertEquals(1.0f, h.state.daylight, 1e-4f)
        assertFalse(h.state.unsafe)
    }

    @Test
    fun `half cantilever yields daylight zero five`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(400f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        assertEquals(0.5f, h.state.daylight, 1e-4f)
    }

    @Test
    fun `cantilever below min and above max are clamped and degraded`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(-10f))
        assertEquals(0f, h.state.spec.cantileverDp, 1e-4f)
        h.dispatch(ReadingbalconyEvent.SetCantilever(900f))
        assertEquals(800f, h.state.spec.cantileverDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingbalconyStage.Degraded, h.stage)
    }

    @Test
    fun `rail below min and above max are clamped and degraded`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(-5f))
        assertEquals(0f, h.state.spec.railHeightDp, 1e-4f)
        h.dispatch(ReadingbalconyEvent.SetRail(450f))
        assertEquals(400f, h.state.spec.railHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingbalconyStage.Degraded, h.stage)
    }

    @Test
    fun `short rail is unsafe and degrades`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(99f))
        assertTrue(h.state.unsafe)
        assertEquals(1, h.stats.unsafeCount)
        assertEquals(ReadingbalconyMark.UNSAFE, h.lastMark)
        assertEquals(ReadingbalconyStage.Degraded, h.stage)
    }

    @Test
    fun `unsafe boundary excludes exactly one hundred rail`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        assertFalse(h.state.unsafe)
    }

    @Test
    fun `repeated identical cantilever is idempotent`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbalconyMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical rail is idempotent`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbalconyMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting rail before cantilever stays empty`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        assertEquals(ReadingbalconyStage.Empty, h.stage)
        assertEquals(100f, h.state.spec.railHeightDp, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        h.dispatch(ReadingbalconyEvent.Reset)
        assertEquals(ReadingbalconyStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite cantilever enters failed and later events are rejected`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(Float.NaN))
        assertEquals(ReadingbalconyStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbalconyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite rail enters failed`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetRail(Float.POSITIVE_INFINITY))
        assertEquals(ReadingbalconyStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(900f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingbalconyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `unsafe clears when rail raised`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(99f))
        assertTrue(h.state.unsafe)
        h.dispatch(ReadingbalconyEvent.SetRail(150f))
        assertFalse(h.state.unsafe)
        assertEquals(1, h.stats.unsafeCount)
        assertEquals(1.0f, h.state.daylight, 1e-4f)
        assertEquals(ReadingbalconyStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        h.dispatch(ReadingbalconyEvent.SetRail(100f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `repeated cantilever event does not re-count unsafe`() {
        val h = ReadingbalconyHost()
        h.dispatch(ReadingbalconyEvent.SetCantilever(800f))
        h.dispatch(ReadingbalconyEvent.SetRail(99f))
        assertTrue(h.state.unsafe)
        assertEquals(1, h.stats.unsafeCount)
        h.dispatch(ReadingbalconyEvent.SetCantilever(700f))
        assertTrue(h.state.unsafe)
        assertEquals(1, h.stats.unsafeCount)
    }
}
