package io.legado.app.core.host.inklogwood2

import io.legado.app.core.host.inklogwood2.Inklogwood2Event
import io.legado.app.core.host.inklogwood2.InkLogwood2Host
import io.legado.app.core.host.inklogwood2.Inklogwood2Mark
import io.legado.app.core.host.inklogwood2.Inklogwood2Stage
import io.legado.app.core.host.inklogwood2.InkLogwood2Stats
import io.legado.app.core.host.inklogwood2.Logwood2Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 苏木状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class InkLogwood2HostTest {

    @Test
    fun `fresh host starts empty with zero maroon and not chalky`() {
        val h = InkLogwood2Host()
        assertEquals(Inklogwood2Stage.Empty, h.stage)
        assertEquals(0f, h.state.maroon, 1e-6f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `set chips lands ready with configured chips`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        assertEquals(Inklogwood2Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.chips)
    }

    @Test
    fun `full sixteen chips and full hematin computes full maroon`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(16))
        h.dispatch(Inklogwood2Event.SetHematin(1f))
        assertEquals(1f, h.state.maroon, 1e-6f)
        assertEquals(Inklogwood2Stage.Ready, h.stage)
    }

    @Test
    fun `zero chips and zero hematin computes zero maroon`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(0))
        h.dispatch(Inklogwood2Event.SetHematin(0f))
        assertEquals(0f, h.state.maroon, 1e-6f)
    }

    @Test
    fun `mid eight chips and half hematin computes half maroon`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(0.5f))
        // 判据③中值：8/16×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5
        assertEquals(0.5f, h.state.maroon, 1e-6f)
    }

    @Test
    fun `chips below zero and above sixteen both clamp`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(-1))
        assertEquals(0, h.state.spec.chips)
        h.dispatch(Inklogwood2Event.SetChips(17))
        assertEquals(16, h.state.spec.chips)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inklogwood2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `hematin below zero and above one both clamp`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(-0.2f))
        assertEquals(0f, h.state.spec.hematinRatio, 1e-6f)
        h.dispatch(Inklogwood2Event.SetHematin(1.2f))
        assertEquals(1f, h.state.spec.hematinRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `hematin below twenty four hundredths marks chalky and counts`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(0.2f))
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
        assertEquals(Inklogwood2Stage.Degraded, h.stage)
        assertEquals(Inklogwood2Mark.CHALKY, h.lastMark)
    }

    @Test
    fun `hematin at twenty four hundredths stays not chalky`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(0.24f))
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
    }

    @Test
    fun `hematin before chips is rejected and stays empty`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetHematin(0.5f))
        assertEquals(Inklogwood2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inklogwood2Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.hematinRatio, 1e-6f)
    }

    @Test
    fun `chips alone does not mark chalky`() {
        // 二阶守卫：首字段刚设、红比仍为默认值时，不得误判浮粉。
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
    }

    @Test
    fun `repeated same chips is idempotent and state unchanged`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(0.5f))
        val before = h.state.maroon
        h.dispatch(Inklogwood2Event.SetChips(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inklogwood2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.maroon, 1e-6f)
        assertEquals(8, h.state.spec.chips)
    }

    @Test
    fun `repeated same hematin is idempotent`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(0.5f))
        h.dispatch(Inklogwood2Event.SetHematin(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.hematinRatio, 1e-6f)
    }

    @Test
    fun `non finite NaN hematin fails the host`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetHematin(Float.NaN))
        assertEquals(Inklogwood2Stage.Failed, h.stage)
        assertEquals(Inklogwood2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite hematin fails the host`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetHematin(Float.POSITIVE_INFINITY))
        assertEquals(Inklogwood2Stage.Failed, h.stage)
        assertEquals(Inklogwood2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetHematin(Float.NaN))
        h.dispatch(Inklogwood2Event.SetChips(8))
        assertEquals(Inklogwood2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inklogwood2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(17))
        h.dispatch(Inklogwood2Event.SetHematin(1.2f))
        h.dispatch(Inklogwood2Event.Reset)
        assertEquals(Inklogwood2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.chips)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(17))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkLogwood2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(10))
        h.dispatch(Inklogwood2Event.SetHematin(0.7f))
        assertEquals(Logwood2Spec(chips = 10, hematinRatio = 0.7f), h.state.spec)
    }

    @Test
    fun `failed reason names hematin field`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetHematin(Float.NaN))
        assertTrue(h.reason!!.contains("红比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkLogwood2Host()
        h.dispatch(Inklogwood2Event.SetChips(8))
        h.dispatch(Inklogwood2Event.SetHematin(Float.POSITIVE_INFINITY))
        h.dispatch(Inklogwood2Event.Reset)
        assertEquals(Inklogwood2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inklogwood2Mark.PLAIN, h.lastMark)
    }
}
