package io.legado.app.core.host.shelfhoop

import io.legado.app.core.host.shelfhoop.ShelfhoopEvent
import io.legado.app.core.host.shelfhoop.ShelfhoopHost
import io.legado.app.core.host.shelfhoop.ShelfhoopMark
import io.legado.app.core.host.shelfhoop.ShelfhoopStage
import io.legado.app.core.host.shelfhoop.ShelfhoopStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架箍带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfhoopHostTest {

    private fun hostWithHoop(width: Float, tension: Float): ShelfhoopHost {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(width))
        h.dispatch(ShelfhoopEvent.SetTension(tension))
        return h
    }

    @Test
    fun `fresh host starts empty with zero binding and no over compression`() {
        val h = ShelfhoopHost()
        assertEquals(ShelfhoopStage.Empty, h.stage)
        assertEquals(0f, h.state.binding, 1e-4f)
        assertFalse(h.state.overCompressed)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(20f))
        assertTrue(h.stage != ShelfhoopStage.Empty)
        assertEquals(20f, h.state.spec.bandWidthMm, 1e-4f)
    }

    @Test
    fun `medium width and half tension compute point five binding without pressure`() {
        val h = hostWithHoop(20f, 40f)
        // 20/40×0.5 + 40/80×0.5 = 0.25 + 0.25 = 0.5，不判压伤。
        assertEquals(0.5f, h.state.binding, 1e-4f)
        assertFalse(h.state.overCompressed)
        assertEquals(ShelfhoopStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `high tension hoop over compresses and degrades`() {
        val h = hostWithHoop(20f, 70f)
        // 20/40×0.5 + 70/80×0.5 = 0.25 + 0.4375 = 0.6875，紧力 > 60 判压伤。
        assertTrue(h.state.overCompressed)
        assertEquals(1, h.stats.overCompressedCount)
        assertEquals(ShelfhoopMark.OVER_COMPRESSED, h.lastMark)
        assertEquals(ShelfhoopStage.Degraded, h.stage)
    }

    @Test
    fun `second width dispatch does not double count over compressed`() {
        val h = hostWithHoop(20f, 70f)
        assertEquals(1, h.stats.overCompressedCount)
        h.dispatch(ShelfhoopEvent.SetWidth(30f))
        assertEquals(1, h.stats.overCompressedCount)
    }

    @Test
    fun `tension exactly sixty does not over compress`() {
        val h = hostWithHoop(20f, 60f)
        // 紧力严格大于 60 才压伤，闸门等号不成立。
        assertFalse(h.state.overCompressed)
        assertEquals(ShelfhoopStage.Ready, h.stage)
    }

    @Test
    fun `width below five clamps to five and counts clamped`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(-10f))
        assertEquals(5f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfhoopMark.CLAMPED, h.lastMark)
        assertEquals(ShelfhoopStage.Degraded, h.stage)
    }

    @Test
    fun `width above forty clamps to forty`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(50f))
        assertEquals(40f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tension below zero clamps to zero`() {
        val h = hostWithHoop(20f, -5f)
        assertEquals(0f, h.state.spec.tensionN, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfhoopMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tension above eighty clamps to eighty`() {
        val h = hostWithHoop(20f, 90f)
        assertEquals(80f, h.state.spec.tensionN, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same width and tension is idempotent`() {
        val h = hostWithHoop(20f, 40f)
        h.dispatch(ShelfhoopEvent.SetWidth(20f))
        h.dispatch(ShelfhoopEvent.SetTension(40f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfhoopMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.binding, 1e-4f)
    }

    @Test
    fun `tension before width is rejected and stays empty`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetTension(40f))
        assertEquals(ShelfhoopStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhoopMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(Float.NaN))
        assertEquals(ShelfhoopStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfhoopEvent.SetTension(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhoopMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithHoop(20f, 40f)
        h.dispatch(ShelfhoopEvent.Reset)
        assertEquals(ShelfhoopStage.Empty, h.stage)
        assertEquals(0f, h.state.binding, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(-10f))
        h.dispatch(ShelfhoopEvent.SetWidth(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfhoopStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：带宽等于下限 5mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfhoopHost()
        h.dispatch(ShelfhoopEvent.SetWidth(5f))
        assertEquals(5f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(ShelfhoopMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：箍紧力等于上限 80N 不钳制，不计 clamped。
    @Test
    fun `tension equal upper bound clamps neither`() {
        val h = hostWithHoop(20f, 80f)
        assertEquals(80f, h.state.spec.tensionN, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
