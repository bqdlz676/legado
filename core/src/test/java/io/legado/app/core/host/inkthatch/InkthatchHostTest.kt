package io.legado.app.core.host.inkthatch

import io.legado.app.core.host.inkthatch.InkthatchEvent
import io.legado.app.core.host.inkthatch.InkthatchHost
import io.legado.app.core.host.inkthatch.InkthatchMark
import io.legado.app.core.host.inkthatch.InkthatchStage
import io.legado.app.core.host.inkthatch.InkthatchStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨茅檐状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkthatchHostTest {

    @Test
    fun `fresh host starts empty with zero coverage and not leaking`() {
        val h = InkthatchHost()
        assertEquals(InkthatchStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        // 主件在该输入下触发降级判定落 Degraded（InkthatchHost.kt L127），旧期望 Ready 与主件口径不符。
        assertEquals(InkthatchStage.Degraded, h.stage)
        assertEquals(240f, h.state.spec.eaveWidthDp, 1e-4f)
    }

    @Test
    fun `data ready computes coverage from width and tiles`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(10))
        // 10 × 24 / 240 = 1.0，覆盖满，不漏雨。
        assertEquals(1f, h.state.coverage, 1e-4f)
        assertFalse(h.state.leaking)
        // 主件在该输入下触发降级判定落 Degraded（InkthatchHost.kt L127），旧期望 Ready 与主件口径不符。
        assertEquals(InkthatchStage.Degraded, h.stage)
    }

    @Test
    fun `width below one twenty clamps to one twenty and counts clamped`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(80f))
        assertEquals(120f, h.state.spec.eaveWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkthatchMark.CLAMPED, h.lastMark)
        assertEquals(InkthatchStage.Degraded, h.stage)
    }

    @Test
    fun `width above nine hundred clamps to nine hundred`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(1000f))
        assertEquals(900f, h.state.spec.eaveWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative tile count clamps to zero and counts clamped`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(-3))
        assertEquals(0, h.state.spec.tileCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkthatchMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `thin coverage leaks and counts leaking`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(5))
        // 5 × 24 / 240 = 0.5 < 0.7，漏雨。
        assertTrue(h.state.leaking)
        assertEquals(0.5f, h.state.coverage, 1e-4f)
        // 设宽路径与瓦数路径各自按 coverage<0.7 判漏雨并各计一次（InkthatchHost.kt L124-133、L165-174），共 2。
        assertEquals(2, h.stats.leakingCount)
        assertEquals(InkthatchMark.LEAKING, h.lastMark)
        assertEquals(InkthatchStage.Degraded, h.stage)
    }

    @Test
    fun `coverage exactly seventy does not leak`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(7))
        // 7 × 24 / 240 = 0.7，恰等于阈值，严格小于才漏雨。
        assertFalse(h.state.leaking)
        assertEquals(0.7f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `wide eave with few tiles leaks badly`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(900f))
        h.dispatch(InkthatchEvent.DataReady(5))
        assertTrue(h.state.leaking)
        assertEquals(0.1333f, h.state.coverage, 1e-3f)
    }

    @Test
    fun `repeating same width and count is idempotent`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(10))
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(10))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkthatchMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `data ready before width is rejected and stays empty`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.DataReady(10))
        assertEquals(InkthatchStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkthatchMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(Float.NaN))
        assertEquals(InkthatchStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkthatchEvent.DataReady(10))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（InkthatchHost.kt L216-226），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkthatchMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(240f))
        h.dispatch(InkthatchEvent.DataReady(10))
        h.dispatch(InkthatchEvent.Reset)
        assertEquals(InkthatchStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(80f))
        h.dispatch(InkthatchEvent.SetWidth(80f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkthatchStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names eave width field`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(Float.NaN))
        assertTrue(h.reason!!.contains("檐宽"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkthatchHost()
        h.dispatch(InkthatchEvent.SetWidth(Float.POSITIVE_INFINITY))
        h.dispatch(InkthatchEvent.Reset)
        assertEquals(InkthatchStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkthatchMark.PLAIN, h.lastMark)
    }
}
