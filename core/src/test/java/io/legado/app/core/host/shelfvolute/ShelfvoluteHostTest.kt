package io.legado.app.core.host.shelfvolute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架涡卷状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvoluteHostTest {

    @Test
    fun `fresh host starts empty with zero tension and no collapse`() {
        val h = ShelfvoluteHost()
        assertEquals(ShelfvoluteStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertFalse(h.state.collapsed)
    }

    @Test
    fun `set eye seeds condition and lands ready`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        assertEquals(ShelfvoluteStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.eyeGapMm, 1e-4f)
    }

    @Test
    fun `standard eye and height compute half tension without collapse`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        // 20/40×0.4 + 80/160×0.6 = 0.2 + 0.3 = 0.5，不判塌陷。
        assertEquals(0.5f, h.state.tension, 1e-4f)
        assertFalse(h.state.collapsed)
        assertEquals(ShelfvoluteStage.Ready, h.stage)
    }

    @Test
    fun `eye below four clamps to four and counts clamped`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(1f))
        assertEquals(4f, h.state.spec.eyeGapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvoluteMark.CLAMPED, h.lastMark)
        assertEquals(ShelfvoluteStage.Degraded, h.stage)
    }

    @Test
    fun `eye above forty clamps to forty`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(60f))
        assertEquals(40f, h.state.spec.eyeGapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below twenty clamps to twenty and above one sixty clamps to one sixty`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(5f))
        assertEquals(20f, h.state.spec.scrollHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfvoluteEvent.SetHeight(200f))
        assertEquals(160f, h.state.spec.scrollHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low tension marks collapsed and degrades`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(4f))
        h.dispatch(ShelfvoluteEvent.SetHeight(20f))
        // 4/40×0.4 + 20/160×0.6 = 0.04 + 0.075 = 0.115，低于 0.2 判塌陷。
        assertTrue(h.state.collapsed)
        assertEquals(1, h.stats.collapsedCount)
        assertEquals(ShelfvoluteMark.COLLAPSED, h.lastMark)
        assertEquals(ShelfvoluteStage.Degraded, h.stage)
    }

    @Test
    fun `eye event keeps collapsed without double count`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(4f))
        h.dispatch(ShelfvoluteEvent.SetHeight(20f))
        assertTrue(h.state.collapsed)
        h.dispatch(ShelfvoluteEvent.SetEye(6f))
        assertTrue(h.state.collapsed)
        assertEquals(1, h.stats.collapsedCount)
    }

    @Test
    fun `collapsed clears then re-enters counts second time`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(4f))
        h.dispatch(ShelfvoluteEvent.SetHeight(20f))
        assertEquals(1, h.stats.collapsedCount)
        h.dispatch(ShelfvoluteEvent.SetHeight(160f))
        assertFalse(h.state.collapsed)
        h.dispatch(ShelfvoluteEvent.SetEye(4f))
        h.dispatch(ShelfvoluteEvent.SetHeight(20f))
        assertTrue(h.state.collapsed)
        assertEquals(2, h.stats.collapsedCount)
    }

    @Test
    fun `high tension does not collapse`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(40f))
        h.dispatch(ShelfvoluteEvent.SetHeight(20f))
        // 40/40×0.4 + 20/160×0.6 = 0.4 + 0.075 = 0.475，不判塌陷。
        assertFalse(h.state.collapsed)
        assertEquals(ShelfvoluteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max eye and height yield full tension`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(40f))
        h.dispatch(ShelfvoluteEvent.SetHeight(160f))
        assertEquals(1f, h.state.tension, 1e-4f)
        assertFalse(h.state.collapsed)
    }

    @Test
    fun `repeating same eye and height is idempotent`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfvoluteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.tension, 1e-4f)
    }

    @Test
    fun `set height before eye is rejected and stays empty`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        assertEquals(ShelfvoluteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvoluteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite eye enters failed and later events are rejected`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(Float.POSITIVE_INFINITY))
        assertEquals(ShelfvoluteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvoluteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(Float.NaN))
        assertEquals(ShelfvoluteStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        h.dispatch(ShelfvoluteEvent.Reset)
        assertEquals(ShelfvoluteStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(1f))
        h.dispatch(ShelfvoluteEvent.SetEye(30f))
        assertEquals(ShelfvoluteStage.Degraded, h.stage)
        assertTrue(h.state.spec.eyeGapMm == 30f)
    }

    @Test
    fun `clamped eye alone does not flag collapse while tension stays high`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(60f))
        h.dispatch(ShelfvoluteEvent.SetHeight(160f))
        assertTrue(h.state.spec.eyeGapMm == 40f)
        assertFalse(h.state.collapsed)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(1f))
        h.dispatch(ShelfvoluteEvent.SetEye(1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfvoluteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：眼距等于下限 4mm 不钳制，回读 4，clampedCount=0。
    @Test
    fun `eye at lower bound stays four without clamp`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(4f))
        h.dispatch(ShelfvoluteEvent.SetHeight(80f))
        assertEquals(4f, h.state.spec.eyeGapMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：高度等于上限 160mm 不钳制，回读 160，clampedCount=0。
    @Test
    fun `height at upper bound stays one sixty without clamp`() {
        val h = ShelfvoluteHost()
        h.dispatch(ShelfvoluteEvent.SetEye(20f))
        h.dispatch(ShelfvoluteEvent.SetHeight(160f))
        assertEquals(160f, h.state.spec.scrollHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
