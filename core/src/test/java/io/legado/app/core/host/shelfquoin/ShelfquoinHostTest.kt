package io.legado.app.core.host.shelfquoin

import io.legado.app.core.host.shelfquoin.ShelfquoinEvent
import io.legado.app.core.host.shelfquoin.ShelfquoinHost
import io.legado.app.core.host.shelfquoin.ShelfquoinMark
import io.legado.app.core.host.shelfquoin.ShelfquoinStage
import io.legado.app.core.host.shelfquoin.ShelfquoinStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架隅石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfquoinHostTest {

    @Test
    fun `fresh host starts empty with zero stability and no loose`() {
        val h = ShelfquoinHost()
        assertEquals(ShelfquoinStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `set count seeds condition and leaves host non empty`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        assertTrue(h.stage != ShelfquoinStage.Empty)
        assertEquals(12, h.state.spec.quoinCount)
    }

    @Test
    fun `full count and full interlock reach max stability without loose`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(24))
        h.dispatch(ShelfquoinEvent.SetInterlock(1f))
        // 24/24×0.6 + 1×0.4 = 0.6 + 0.4 = 1.0，不判松动。
        assertEquals(1f, h.state.stability, 1e-3f)
        assertFalse(h.state.loose)
        assertEquals(ShelfquoinStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `count below one clamps to one and counts clamped`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(-5))
        assertEquals(1, h.state.spec.quoinCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfquoinMark.CLAMPED, h.lastMark)
        assertEquals(ShelfquoinStage.Degraded, h.stage)
    }

    @Test
    fun `count above twenty four clamps to twenty four`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(30))
        assertEquals(24, h.state.spec.quoinCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `interlock below zero clamps to zero`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(-0.3f))
        assertEquals(0f, h.state.spec.interlockRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfquoinMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `interlock above one clamps to one`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(1.5f))
        assertEquals(1f, h.state.spec.interlockRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low count and zero interlock loosen and count loose`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(11))
        h.dispatch(ShelfquoinEvent.SetInterlock(0f))
        // 11/24×0.6 ≈ 0.275 < 0.3，判松动。
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        assertEquals(ShelfquoinMark.LOOSE, h.lastMark)
        assertEquals(ShelfquoinStage.Degraded, h.stage)
    }

    @Test
    fun `stability exactly zero three does not loosen`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(0f))
        // 12/24×0.6 = 0.3，严格小于才松动，闸门等号不成立。
        assertEquals(0.3f, h.state.stability, 1e-3f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `repeating same count and interlock is idempotent`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelfquoinMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed count is not idempotent`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        h.dispatch(ShelfquoinEvent.SetCount(18))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `interlock before count is rejected and stays empty`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        assertEquals(ShelfquoinStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfquoinMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite interlock enters failed and later events are rejected`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(Float.NaN))
        assertEquals(ShelfquoinStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfquoinEvent.SetCount(15))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfquoinMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite interlock enters failed`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(12))
        h.dispatch(ShelfquoinEvent.SetInterlock(Float.POSITIVE_INFINITY))
        assertEquals(ShelfquoinStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(24))
        h.dispatch(ShelfquoinEvent.SetInterlock(1f))
        h.dispatch(ShelfquoinEvent.Reset)
        assertEquals(ShelfquoinStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(-5))
        h.dispatch(ShelfquoinEvent.SetCount(24))
        assertEquals(ShelfquoinStage.Degraded, h.stage)
    }

    @Test
    fun `count at both boundaries does not clamp`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(24))
        h.dispatch(ShelfquoinEvent.SetCount(1))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(1, h.state.spec.quoinCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(-5))
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        h.dispatch(ShelfquoinEvent.SetInterlock(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfquoinStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：隅石数等于下限 1 不钳制，回读石数，标记 PLAIN，不计 clamped。
    @Test
    fun `count equal lower bound clamps neither`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(1))
        assertEquals(1, h.state.spec.quoinCount)
        assertEquals(ShelfquoinMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：咬合度等于上限 1 不钳制，回读咬合度，不计 clamped。
    @Test
    fun `interlock equal upper bound clamps neither`() {
        val h = ShelfquoinHost()
        h.dispatch(ShelfquoinEvent.SetCount(24))
        h.dispatch(ShelfquoinEvent.SetInterlock(1f))
        assertEquals(1f, h.state.spec.interlockRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
