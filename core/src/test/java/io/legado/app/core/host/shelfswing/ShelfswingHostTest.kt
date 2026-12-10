package io.legado.app.core.host.shelfswing

import io.legado.app.core.host.shelfswing.ShelfswingEvent
import io.legado.app.core.host.shelfswing.ShelfswingHost
import io.legado.app.core.host.shelfswing.ShelfswingMark
import io.legado.app.core.host.shelfswing.ShelfswingStage
import io.legado.app.core.host.shelfswing.ShelfswingStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架翻板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfswingHostTest {

    @Test
    fun `fresh host starts empty with zero resistance and not latched`() {
        val h = ShelfswingHost()
        assertEquals(ShelfswingStage.Empty, h.stage)
        assertEquals(0f, h.state.resistance, 1e-4f)
        assertFalse(h.state.latch)
    }

    @Test
    fun `set flip seeds condition and lands ready`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        assertEquals(ShelfswingStage.Ready, h.stage)
        assertEquals(0f, h.state.resistance, 1e-4f)
        assertFalse(h.state.latch)
    }

    @Test
    fun `flip below zero clamps to zero and counts clamped`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(-10f))
        assertEquals(0f, h.state.spec.flipDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfswingMark.CLAMPED, h.lastMark)
        assertEquals(ShelfswingStage.Degraded, h.stage)
    }

    @Test
    fun `flip above ninety clamps to ninety`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(120f))
        assertEquals(90f, h.state.spec.flipDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `weight above twenty clamps to twenty`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        h.dispatch(ShelfswingEvent.SetWeight(30f))
        assertEquals(20f, h.state.spec.bookKg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative weight clamps to zero and counts clamped`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        h.dispatch(ShelfswingEvent.SetWeight(-3f))
        assertEquals(0f, h.state.spec.bookKg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfswingMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `re-issuing weight after latch does not double count`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(90f))
        h.dispatch(ShelfswingEvent.SetWeight(15f))
        assertEquals(1, h.stats.latchCount)
        // 同态再发书重：锁止仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfswingEvent.SetWeight(12f))
        assertTrue(h.state.latch)
        assertEquals(1, h.stats.latchCount)
    }

    @Test
    fun `heavy load on steep flip latches and counts latch`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(90f))
        h.dispatch(ShelfswingEvent.SetWeight(15f))
        assertTrue(h.state.latch)
        assertEquals(1f, h.state.resistance, 1e-4f)
        assertEquals(1, h.stats.latchCount)
        assertEquals(ShelfswingMark.LATCH, h.lastMark)
        assertEquals(ShelfswingStage.Degraded, h.stage)
    }

    @Test
    fun `light load keeps low resistance`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(30f))
        h.dispatch(ShelfswingEvent.SetWeight(3f))
        assertFalse(h.state.latch)
        assertEquals(0.0667f, h.state.resistance, 1e-3f)
    }

    @Test
    fun `resistance exactly seventy does not latch`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(90f))
        // 10.5 / 15 × 90 / 90 = 0.7，恰等于阈值，严格大于才锁止。
        h.dispatch(ShelfswingEvent.SetWeight(10.5f))
        assertFalse(h.state.latch)
        assertEquals(0.7f, h.state.resistance, 1e-4f)
    }

    @Test
    fun `repeating same flip and weight is idempotent`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        h.dispatch(ShelfswingEvent.SetWeight(10f))
        h.dispatch(ShelfswingEvent.SetWeight(10f))
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfswingMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set weight before flip is rejected and stays empty`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetWeight(10f))
        assertEquals(ShelfswingStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfswingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite flip enters failed and later events are rejected`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(Float.NaN))
        assertEquals(ShelfswingStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfswingEvent.SetWeight(10f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfswingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(45f))
        h.dispatch(ShelfswingEvent.SetWeight(10f))
        h.dispatch(ShelfswingEvent.Reset)
        assertEquals(ShelfswingStage.Empty, h.stage)
        assertEquals(0f, h.state.resistance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfswingHost()
        h.dispatch(ShelfswingEvent.SetFlip(120f))
        h.dispatch(ShelfswingEvent.SetFlip(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 两次 Flip120 均 >90 越界，各计 clamped 一次，共 2。
        assertEquals(2, snap["clampedCount"])
        // 幂等需 rawKg 已设（判据⑤）；未喂 weight，第二次不成立幂等，idempotent=0。
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = ShelfswingStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
