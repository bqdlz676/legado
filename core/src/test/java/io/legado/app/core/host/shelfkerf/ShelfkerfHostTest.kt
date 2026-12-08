package io.legado.app.core.host.shelfkerf

import io.legado.app.core.host.shelfkerf.ShelfkerfEvent
import io.legado.app.core.host.shelfkerf.ShelfkerfHost
import io.legado.app.core.host.shelfkerf.ShelfkerfMark
import io.legado.app.core.host.shelfkerf.ShelfkerfStage
import io.legado.app.core.host.shelfkerf.ShelfkerfStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架锯缝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfkerfHostTest {

    @Test
    fun `fresh host starts empty with zero fit`() {
        val h = ShelfkerfHost()
        assertEquals(ShelfkerfStage.Empty, h.stage)
        assertEquals(0f, h.state.fit, 0.0001f)
        assertFalse(h.state.pinching)
    }

    @Test
    fun `matching gap and delta lands ready with full fit`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(10f))
        assertEquals(ShelfkerfStage.Ready, h.stage)
        assertEquals(1f, h.state.fit, 0.0001f)
        assertFalse(h.state.pinching)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `gap above twenty clamps to max`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(25f))
        assertEquals(20f, h.state.spec.gapWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfkerfStage.Degraded, h.stage)
    }

    @Test
    fun `gap below zero clamps to zero`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(-3f))
        assertEquals(0f, h.state.spec.gapWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `delta above thirty clamps to max`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(40f))
        assertEquals(30f, h.state.spec.bookThicknessDeltaMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `delta below minus ten clamps to min`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(-15f))
        assertEquals(-10f, h.state.spec.bookThicknessDeltaMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `large mismatch marks pinching`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(0f))
        h.dispatch(ShelfkerfEvent.SetDelta(25f))
        assertTrue(h.state.pinching)
        assertEquals(1, h.stats.pinchingCount)
        assertEquals(ShelfkerfStage.Degraded, h.stage)
        assertEquals(0.1667f, h.state.fit, 0.0001f)
    }

    @Test
    fun `fit exactly point two does not pinch`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(0f))
        h.dispatch(ShelfkerfEvent.SetDelta(24f))
        assertFalse(h.state.pinching)
        assertEquals(0.2f, h.state.fit, 0.0001f)
        assertEquals(0, h.stats.pinchingCount)
    }

    @Test
    fun `full span mismatch floors fit at zero and pinches`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(20f))
        h.dispatch(ShelfkerfEvent.SetDelta(-10f))
        assertEquals(0f, h.state.fit, 0.0001f)
        assertTrue(h.state.pinching)
    }

    @Test
    fun `repeated gap event is idempotent`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(10f))
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfkerfMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated delta event is idempotent`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(10f))
        val before = h.stats.successCount
        h.dispatch(ShelfkerfEvent.SetDelta(10f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfkerfMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(10f))
        h.dispatch(ShelfkerfEvent.Reset)
        assertEquals(ShelfkerfStage.Empty, h.stage)
        assertEquals(0f, h.state.fit, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(25f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfkerfStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `delta event before gap is rejected`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetDelta(5f))
        assertEquals(ShelfkerfStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfkerfMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap lands failed and rejected`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(Float.NaN))
        assertEquals(ShelfkerfStage.Failed, h.stage)
        // 旧 was 为旧主件行为，当前实现已修正：fail() 自身记一次 rejected（主件 ShelfkerfHost.kt:226），再加后续 reject 共 2。
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        assertEquals(ShelfkerfStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    // 主路径：锯缝宽等于下限 0mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `gap equal lower bound clamps neither`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(0f))
        assertEquals(0f, h.state.spec.gapWidthMm, 0.0001f)
        assertEquals(ShelfkerfMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：书厚差等于上限 30mm 不钳制，不计 clamped。
    @Test
    fun `delta equal upper bound clamps neither`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(10f))
        h.dispatch(ShelfkerfEvent.SetDelta(30f))
        assertEquals(30f, h.state.spec.bookThicknessDeltaMm, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining pinching on delta event does not increment count again`() {
        val h = ShelfkerfHost()
        h.dispatch(ShelfkerfEvent.SetGap(0f))
        h.dispatch(ShelfkerfEvent.SetDelta(25f))
        assertEquals(1, h.stats.pinchingCount)
        h.dispatch(ShelfkerfEvent.SetDelta(26f))
        // 旧 was 为旧主件行为，当前实现已修正：夹书延续态不双计（主件 ShelfkerfHost.kt:174-176、185），pinchingCount 保持 1。
        assertEquals(1, h.stats.pinchingCount)
        assertTrue(h.state.pinching)
    }
}
