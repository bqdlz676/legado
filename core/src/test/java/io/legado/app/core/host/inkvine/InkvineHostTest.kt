package io.legado.app.core.host.inkvine

import io.legado.app.core.host.inkvine.InkvineEvent
import io.legado.app.core.host.inkvine.InkvineHost
import io.legado.app.core.host.inkvine.InkvineStats
import io.legado.app.core.host.inkvine.VineMark
import io.legado.app.core.host.inkvine.VineStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨藤状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkvineHostTest {

    @Test
    fun `fresh host starts empty with zero vitality and no brittle`() {
        val h = InkvineHost()
        assertEquals(VineStage.Empty, h.stage)
        assertEquals(0f, h.state.vitality, 1e-4f)
        assertFalse(h.state.brittle)
        assertEquals(2, h.state.spec.tendrilTurns)
        assertEquals(0f, h.state.spec.inkDryness, 1e-4f)
    }

    @Test
    fun `set turns seeds condition and lands ready`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        assertEquals(VineStage.Ready, h.stage)
        assertEquals(6, h.state.spec.tendrilTurns)
        assertEquals(0.8f, h.state.vitality, 1e-4f)
    }

    @Test
    fun `turns out of range clamps to bounds`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(0))
        assertEquals(2, h.state.spec.tendrilTurns)
        h.dispatch(InkvineEvent.SetTurns(20))
        assertEquals(10, h.state.spec.tendrilTurns)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(VineMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `dryness out of range clamps to bounds`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(-0.5f))
        assertEquals(0f, h.state.spec.inkDryness, 1e-4f)
        h.dispatch(InkvineEvent.SetDryness(1.5f))
        assertEquals(1f, h.state.spec.inkDryness, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `few turns with dry ink flags brittle and counts it`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(2))
        h.dispatch(InkvineEvent.SetDryness(1f))
        assertEquals(0.1f, h.state.vitality, 1e-4f)
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
        assertEquals(VineMark.BRITTLE, h.lastMark)
        assertEquals(VineStage.Degraded, h.stage)
    }

    @Test
    fun `set dryness before turns set is rejected and stays empty`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetDryness(0.5f))
        assertEquals(VineStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(VineMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.inkDryness, 1e-4f)
    }

    @Test
    fun `repeating same turns and dryness is idempotent and keeps state`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(0.4f))
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(VineMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.4f, h.state.spec.inkDryness, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(0))
        h.dispatch(InkvineEvent.SetTurns(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `vitality at exactly thirty percent does not brittle`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(2))
        h.dispatch(InkvineEvent.SetDryness(0.6f))
        assertEquals(0.3f, h.state.vitality, 1e-4f)
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `vitality blends turns and dryness terms`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(0.4f))
        assertEquals(0.6f, h.state.vitality, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(2))
        h.dispatch(InkvineEvent.SetDryness(1f))
        h.dispatch(InkvineEvent.Reset)
        assertEquals(VineStage.Empty, h.stage)
        assertFalse(h.state.brittle)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite dryness enters failed and later events are rejected`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(Float.NaN))
        assertEquals(VineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkvineEvent.SetTurns(8))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（InkvineHost.kt L194-204），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(VineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(0))
        h.dispatch(InkvineEvent.SetTurns(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkvineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names dryness field`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(Float.NaN))
        assertTrue(h.reason!!.contains("墨干度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(6))
        h.dispatch(InkvineEvent.SetDryness(Float.POSITIVE_INFINITY))
        h.dispatch(InkvineEvent.Reset)
        assertEquals(VineStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(VineMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second turns dispatch does not double count brittle`() {
        val h = InkvineHost()
        h.dispatch(InkvineEvent.SetTurns(2))
        h.dispatch(InkvineEvent.SetDryness(1f))
        assertEquals(1, h.stats.brittleCount)
        h.dispatch(InkvineEvent.SetTurns(3))
        // 第 3 轮 was=2 为旧主件行为；当前实现圈数事件不重复累计枯断计数（InkvineHost.kt L116 注释，计数只在干度 setter 收口），保留原期望。
        assertEquals(1, h.stats.brittleCount)
    }
}
