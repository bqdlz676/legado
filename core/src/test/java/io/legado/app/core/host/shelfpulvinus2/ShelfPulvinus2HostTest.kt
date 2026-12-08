package io.legado.app.core.host.shelfpulvinus2

import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Event
import io.legado.app.core.host.shelfpulvinus2.ShelfPulvinus2Host
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Mark
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Stage
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 垫枕饰状态机单测：正例（垫数床宽齐备落 Ready、柔软感折算）/ 边界（压扁闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设垫数先报床宽、Failed 预留收口）三类齐，断言均为具体值。
 */
class ShelfPulvinus2HostTest {

    private fun host() = ShelfPulvinus2Host()

    @Test
    fun `fresh host starts empty with zero pillow and not flattened`() {
        val h = host()
        assertEquals(Shelfpulvinus2Stage.Empty, h.stage)
        assertEquals(0f, h.state.pillow, 1e-6f)
        assertFalse(h.state.flattened)
        assertNull(h.reason)
    }

    @Test
    fun `cushions then bed settles ready with configured spec`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        assertEquals(Shelfpulvinus2Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.cushions)
        assertEquals(190, h.state.spec.bedMm)
    }

    @Test
    fun `eight cushions and full bed cap pillow at one`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(8))
        h.dispatch(Shelfpulvinus2Event.SetBed(320))
        // 8/8×0.5 + 320/320×0.5 = 0.5 + 0.5 = 1.0。
        assertEquals(1f, h.state.pillow, 1e-6f)
        assertFalse(h.state.flattened)
        assertEquals(Shelfpulvinus2Stage.Ready, h.stage)
    }

    @Test
    fun `one cushion and narrow bed compute low pillow`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(1))
        h.dispatch(Shelfpulvinus2Event.SetBed(60))
        // 1/8×0.5 + 60/320×0.5 = 0.0625 + 0.0938 = 0.1563。
        assertEquals(0.1563f, h.state.pillow, 1e-3f)
    }

    @Test
    fun `four cushions and mid bed compute mid pillow`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        // 4/8×0.5 + 190/320×0.5 = 0.25 + 0.2969 = 0.5469。
        assertEquals(0.5469f, h.state.pillow, 1e-3f)
        assertFalse(h.state.flattened)
    }

    @Test
    fun `bed below one hundred marks flattened`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(90))
        assertTrue(h.state.flattened)
        assertEquals(1, h.stats.flattenedCount)
        assertEquals(Shelfpulvinus2Mark.FLATTENED, h.lastMark)
        assertEquals(Shelfpulvinus2Stage.Degraded, h.stage)
    }

    @Test
    fun `second cushions dispatch does not double count flattened`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(90))
        assertEquals(1, h.stats.flattenedCount)
        h.dispatch(Shelfpulvinus2Event.SetCushions(6))
        assertEquals(1, h.stats.flattenedCount)
    }

    @Test
    fun `bed at one hundred stays not flattened`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(100))
        assertFalse(h.state.flattened)
        assertEquals(0, h.stats.flattenedCount)
    }

    @Test
    fun `cushions below one clamps to minimum`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(0))
        assertEquals(1, h.state.spec.cushions)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Shelfpulvinus2Mark.CLAMPED, h.lastMark)
        assertEquals(Shelfpulvinus2Stage.Degraded, h.stage)
    }

    @Test
    fun `cushions above eight clamps to maximum`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(12))
        assertEquals(8, h.state.spec.cushions)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bed below sixty clamps to minimum`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(30))
        assertEquals(60, h.state.spec.bedMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bed above three twenty clamps to maximum`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(400))
        assertEquals(320, h.state.spec.bedMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bed before cushions is rejected and stays empty`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        assertEquals(Shelfpulvinus2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfpulvinus2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same cushions repeat is idempotent`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5469f, h.state.pillow, 1e-3f)
    }

    @Test
    fun `same bed repeat is idempotent`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(190, h.state.spec.bedMm)
    }

    @Test
    fun `first field set alone does not judge flattened`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(1))
        assertFalse(h.state.flattened)
        assertEquals(0f, h.state.pillow, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(0))
        h.dispatch(Shelfpulvinus2Event.SetBed(30))
        h.dispatch(Shelfpulvinus2Event.Reset)
        assertEquals(Shelfpulvinus2Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.cushions)
        assertEquals(60, h.state.spec.bedMm)
        assertEquals(0f, h.state.pillow, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(0))
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        assertEquals(Shelfpulvinus2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Shelfpulvinus2Event.SetCushions(4))
        h.dispatch(Shelfpulvinus2Event.SetBed(190))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("flattenedCount"))
        val emptySnap = Shelfpulvinus2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
