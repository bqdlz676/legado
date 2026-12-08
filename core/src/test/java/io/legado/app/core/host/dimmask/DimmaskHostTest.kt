package io.legado.app.core.host.dimmask

import io.legado.app.core.host.dimmask.DimmaskEvent
import io.legado.app.core.host.dimmask.DimmaskHost
import io.legado.app.core.host.dimmask.DimmaskMark
import io.legado.app.core.host.dimmask.DimmaskStage
import io.legado.app.core.host.dimmask.DimmaskStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 遮罩合成单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言带 1e-4f 容差；下限可见度 0.12、叠加上限 0.85。
 */
class DimmaskHostTest {

    private val eps = 1e-4f

    private fun host() = DimmaskHost()

    private fun compose(h: DimmaskHost, sys: Float, mask: Float) {
        h.dispatch(DimmaskEvent.SetSystemBrightness(sys))
        h.dispatch(DimmaskEvent.SetMaskAlpha(mask))
    }

    @Test
    fun `initial state is empty sentinel with zero mask`() {
        val h = host()
        assertEquals(DimmaskStage.Empty, h.stage)
        assertEquals(1f, h.state.sysBrightness, eps)
        assertEquals(0f, h.state.maskAlpha, eps)
        assertEquals(0f, h.state.combinedAlpha, eps)
        assertFalse(h.state.floorKept)
        assertFalse(h.state.capped)
    }

    @Test
    fun `full bright with no mask composes zero`() {
        val h = host()
        compose(h, 1f, 0f)
        assertEquals(0f, h.state.combinedAlpha, eps)
        assertFalse(h.state.floorKept)
        assertFalse(h.state.capped)
        assertEquals(DimmaskMark.PLAIN, h.lastMark)
    }

    @Test
    fun `system half dark without mask keeps half`() {
        val h = host()
        compose(h, 0.50f, 0f)
        assertEquals(0.50f, h.state.combinedAlpha, eps)
        assertFalse(h.state.capped)
    }

    @Test
    fun `mask only on full bright passes through`() {
        val h = host()
        compose(h, 1f, 0.30f)
        assertEquals(0.30f, h.state.combinedAlpha, eps)
    }

    @Test
    fun `system dark and mask compose by union formula`() {
        val h = host()
        compose(h, 0.50f, 0.30f)
        assertEquals(0.65f, h.state.combinedAlpha, eps)
    }

    @Test
    fun `heavy mask hits upper cap`() {
        val h = host()
        compose(h, 1f, 0.95f)
        assertEquals(0.85f, h.state.combinedAlpha, eps)
        assertTrue(h.state.capped)
        assertEquals(DimmaskMark.FLOORHOLD, h.lastMark)
        assertEquals(1, h.stats.cappedCount)
    }

    @Test
    fun `mask just past cap is capped without floor hold`() {
        val h = host()
        compose(h, 1f, 0.86f)
        assertEquals(0.85f, h.state.combinedAlpha, eps)
        assertTrue(h.state.capped)
        assertFalse(h.state.floorKept)
        assertEquals(DimmaskMark.CAPPED, h.lastMark)
    }

    @Test
    fun `dim system with thick mask keeps visibility floor`() {
        val h = host()
        compose(h, 0.05f, 0.60f)
        assertEquals(0.85f, h.state.combinedAlpha, eps)
        assertTrue(h.state.floorKept)
        assertTrue(h.state.capped)
        assertEquals(1, h.stats.floorHoldCount)
        assertEquals(DimmaskStage.Degraded, h.stage)
    }

    @Test
    fun `system brightness above upper bound clamps to one`() {
        val h = host()
        compose(h, 1.50f, 0.20f)
        assertEquals(1f, h.state.sysBrightness, eps)
        assertEquals(1, h.stats.clampedCount)
        // lastMark 取最近一次事件口径：遮罩 0.20 合法未钳制，lastClamped 重置为 false，落 PLAIN（DimmaskHost:109、:166-171）
        assertEquals(DimmaskMark.PLAIN, h.lastMark)
    }

    @Test
    fun `mask below lower bound clamps to zero`() {
        val h = host()
        compose(h, 0.80f, -0.20f)
        assertEquals(0f, h.state.maskAlpha, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite system brightness fails with reason`() {
        val h = host()
        h.dispatch(DimmaskEvent.SetSystemBrightness(Float.NaN))
        assertEquals(DimmaskStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non finite mask alpha fails with reason`() {
        val h = host()
        h.dispatch(DimmaskEvent.SetMaskAlpha(Float.POSITIVE_INFINITY))
        assertEquals(DimmaskStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(DimmaskEvent.SetSystemBrightness(Float.NaN))
        h.dispatch(DimmaskEvent.SetMaskAlpha(0.3f))
        assertEquals(DimmaskStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        compose(h, 0.20f, 0.70f)
        h.dispatch(DimmaskEvent.Reset)
        assertEquals(DimmaskStage.Empty, h.stage)
        assertEquals(0f, h.state.combinedAlpha, eps)
        assertFalse(h.state.capped)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        compose(h, 0.05f, 0.95f)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["floorHoldCount"])
        assertEquals(1, snap["cappedCount"])
        val emptySnap = DimmaskStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted events increment success count`() {
        val h = host()
        compose(h, 0.50f, 0.30f)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `snapshot carries all seven stat keys`() {
        val h = host()
        compose(h, 0.50f, 0.30f)
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "invalidCount", "clampedCount", "floorHoldCount", "cappedCount", "successCount"),
            snap.keys,
        )
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        compose(h, 1.50f, 0.20f)
        h.dispatch(DimmaskEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
    }
}
