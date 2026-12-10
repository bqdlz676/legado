package io.legado.app.core.host.inktrace

import io.legado.app.core.host.inktrace.InktraceEvent
import io.legado.app.core.host.inktrace.InktraceHost
import io.legado.app.core.host.inktrace.InktraceMark
import io.legado.app.core.host.inktrace.InktraceStage
import io.legado.app.core.host.inktrace.InktraceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨痕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InktraceHostTest {

    @Test
    fun `fresh host starts empty with zero afterglow and not broken`() {
        val h = InktraceHost()
        assertEquals(InktraceStage.Empty, h.stage)
        assertEquals(0f, h.state.afterglow, 1e-4f)
        assertFalse(h.state.broken)
    }

    @Test
    fun `set length seeds condition and leaves host non empty`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(100f))
        assertTrue(h.stage != InktraceStage.Empty)
        assertEquals(100f, h.state.spec.traceLengthMm, 1e-4f)
    }

    @Test
    fun `long rich trace reaches full afterglow without broken`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(200f))
        h.dispatch(InktraceEvent.SetPale(0f))
        // 200/200×0.5 + (1-0)×0.5 = 0.5 + 0.5 = 1.0，不判断续。
        assertEquals(1f, h.state.afterglow, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(InktraceStage.Ready, h.stage)
    }

    @Test
    fun `short pale trace yields low afterglow and breaks`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(5f))
        h.dispatch(InktraceEvent.SetPale(1f))
        // 5/200×0.5 + (1-1)×0.5 = 0.0125，低于 0.2 判断续。
        assertEquals(0.0125f, h.state.afterglow, 1e-4f)
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(InktraceMark.BROKEN, h.lastMark)
        assertEquals(InktraceStage.Degraded, h.stage)
    }

    @Test
    fun `afterglow exactly two tenths stays unbroken while below it breaks`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(80f))
        h.dispatch(InktraceEvent.SetPale(1f))
        // 80/200×0.5 = 0.2，严格小于才判断续，边界值不判。
        assertEquals(0.2f, h.state.afterglow, 1e-4f)
        assertFalse(h.state.broken)
        h.dispatch(InktraceEvent.SetLength(70f))
        // 70/200×0.5 = 0.175，低于 0.2 判断续。
        assertEquals(0.175f, h.state.afterglow, 1e-4f)
        assertTrue(h.state.broken)
    }

    @Test
    fun `length below five clamps to five and counts clamped`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(0f))
        assertEquals(5f, h.state.spec.traceLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InktraceMark.CLAMPED, h.lastMark)
        assertEquals(InktraceStage.Degraded, h.stage)
    }

    @Test
    fun `length above two hundred clamps to two hundred`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(300f))
        assertEquals(200f, h.state.spec.traceLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pale below zero clamps to zero`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(100f))
        h.dispatch(InktraceEvent.SetPale(-0.2f))
        assertEquals(0f, h.state.spec.inkPale, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InktraceMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `pale above one clamps to one`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(100f))
        h.dispatch(InktraceEvent.SetPale(1.5f))
        assertEquals(1f, h.state.spec.inkPale, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same length and pale is idempotent`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(200f))
        h.dispatch(InktraceEvent.SetPale(0f))
        h.dispatch(InktraceEvent.SetLength(200f))
        h.dispatch(InktraceEvent.SetPale(0f))
        // 主件幂等判定（InktraceHost.kt L125/L171）：首次 SetPale(0) 与初始墨淡 0 同值即判幂等，连同两次重复下发共计 3。
        assertEquals(3, h.stats.idempotentCount)
        assertEquals(InktraceMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.afterglow, 1e-4f)
    }

    @Test
    fun `pale before length is rejected and stays empty`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetPale(0.5f))
        assertEquals(InktraceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InktraceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite length enters failed and later events are rejected`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(Float.POSITIVE_INFINITY))
        assertEquals(InktraceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InktraceEvent.SetPale(0.5f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（InktraceHost.kt L236-246），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InktraceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pale enters failed and snapshot keeps finite afterglow`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(100f))
        h.dispatch(InktraceEvent.SetPale(Float.NaN))
        assertEquals(InktraceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        val reason = requireNotNull(h.reason) { "non finite pale 用例应产出 reason" }
        assertTrue(reason.contains("墨淡"))
        assertFalse(h.state.afterglow.isNaN())
        h.dispatch(InktraceEvent.Reset)
        h.dispatch(InktraceEvent.SetLength(100f))
        h.dispatch(InktraceEvent.SetPale(Float.POSITIVE_INFINITY))
        assertEquals(InktraceStage.Failed, h.stage)
        assertFalse(h.state.afterglow.isNaN())
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(200f))
        h.dispatch(InktraceEvent.SetPale(0f))
        h.dispatch(InktraceEvent.Reset)
        assertEquals(InktraceStage.Empty, h.stage)
        assertEquals(0f, h.state.afterglow, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(-5f))
        h.dispatch(InktraceEvent.SetLength(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InktraceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names trace length field`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(Float.NaN))
        assertTrue(h.reason!!.contains("痕长"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InktraceHost()
        h.dispatch(InktraceEvent.SetLength(Float.POSITIVE_INFINITY))
        h.dispatch(InktraceEvent.Reset)
        assertEquals(InktraceStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InktraceMark.PLAIN, h.lastMark)
    }
}
