package io.legado.app.core.host.readingshadow

import io.legado.app.core.host.readingshadow.ReadingshadowEvent
import io.legado.app.core.host.readingshadow.ReadingshadowHost
import io.legado.app.core.host.readingshadow.ReadingshadowMark
import io.legado.app.core.host.readingshadow.ReadingshadowStage
import io.legado.app.core.host.readingshadow.ReadingshadowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读阴影状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingshadowHostTest {

    @Test
    fun `fresh host starts empty with zero shade and not too dark`() {
        val h = ReadingshadowHost()
        assertEquals(ReadingshadowStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeDepth, 1e-4f)
        assertFalse(h.state.tooDark)
    }

    @Test
    fun `set cast seeds condition and lands ready`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        assertEquals(ReadingshadowStage.Ready, h.stage)
        assertEquals(400f, h.state.spec.castLengthDp, 1e-4f)
        assertFalse(h.state.tooDark)
    }

    @Test
    fun `long cast and low elevation go too dark and count it`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(800f))
        h.dispatch(ReadingshadowEvent.SetElevation(10f))
        assertTrue(h.state.tooDark)
        assertEquals(0.9556f, h.state.shadeDepth, 1e-3f)
        assertEquals(1, h.stats.tooDarkCount)
        assertEquals(ReadingshadowMark.TOO_DARK, h.lastMark)
        assertEquals(ReadingshadowStage.Degraded, h.stage)
    }

    @Test
    fun `shade exactly zero point seven five is not too dark`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(800f))
        h.dispatch(ReadingshadowEvent.SetElevation(56.25f))
        assertEquals(0.75f, h.state.shadeDepth, 1e-3f)
        assertFalse(h.state.tooDark)
    }

    @Test
    fun `negative cast clamps to zero and counts clamped`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(-10f))
        assertEquals(0f, h.state.spec.castLengthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingshadowMark.CLAMPED, h.lastMark)
        assertEquals(ReadingshadowStage.Degraded, h.stage)
    }

    @Test
    fun `cast above eight hundred clamps to eight hundred`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(1200f))
        assertEquals(800f, h.state.spec.castLengthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `elevation below ten clamps to ten and counts clamped`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(5f))
        assertEquals(10f, h.state.spec.lightElevationDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingshadowMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `elevation above ninety clamps to ninety`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(120f))
        assertEquals(90f, h.state.spec.lightElevationDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same cast and elevation is idempotent`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingshadowMark.IDEMPOTENT, h.lastMark)
        assertEquals(400f, h.state.spec.castLengthDp, 1e-4f)
    }

    @Test
    fun `elevation before cast is rejected and stays empty`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        assertEquals(ReadingshadowStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingshadowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite cast enters failed and later events are rejected`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(Float.NaN))
        assertEquals(ReadingshadowStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        // 非有限值入 Failed 时 fail() 已计一次 rejectedCount；后续 Failed 态拒入事件再计一次，故共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingshadowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite elevation enters failed`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingshadowStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        h.dispatch(ReadingshadowEvent.Reset)
        assertEquals(ReadingshadowStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeDepth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(-10f))
        h.dispatch(ReadingshadowEvent.SetCast(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingshadowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设投影 + 设高角两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        h.dispatch(ReadingshadowEvent.SetElevation(60f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位投影 400、高角未设取 90，阴影 = 400/800×0.6 + (1−90/90)×0.4 = 0.3；未越 0.75 不判过暗。
    @Test
    fun `cast only blends top elevation part`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(400f))
        assertEquals(0.3f, h.state.shadeDepth, 1e-4f)
        assertFalse(h.state.tooDark)
    }

    // 过暗状态延续到投影事件时，投影事件只回读标记，不二次累计过暗计数。
    @Test
    fun `remaining too dark on cast event does not increment count again`() {
        val h = ReadingshadowHost()
        h.dispatch(ReadingshadowEvent.SetCast(800f))
        h.dispatch(ReadingshadowEvent.SetElevation(10f))
        assertTrue(h.state.tooDark)
        assertEquals(1, h.stats.tooDarkCount)
        h.dispatch(ReadingshadowEvent.SetCast(700f))
        assertTrue(h.state.tooDark)
        assertEquals(1, h.stats.tooDarkCount)
    }
}
