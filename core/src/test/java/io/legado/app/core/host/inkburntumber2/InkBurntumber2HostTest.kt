package io.legado.app.core.host.inkburntumber2

import io.legado.app.core.host.inkburntumber2.Inkburntumber2Event
import io.legado.app.core.host.inkburntumber2.InkBurntumber2Host
import io.legado.app.core.host.inkburntumber2.Inkburntumber2Mark
import io.legado.app.core.host.inkburntumber2.Inkburntumber2Stage
import io.legado.app.core.host.inkburntumber2.InkBurntumber2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 熟赭土状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class InkBurntumber2HostTest {

    @Test
    fun `fresh host starts empty with zero toffee and not ashy`() {
        val h = InkBurntumber2Host()
        assertEquals(Inkburntumber2Stage.Empty, h.stage)
        assertEquals(0f, h.state.toffee, 1e-6f)
        assertFalse(h.state.ashy)
    }

    @Test
    fun `set roast lands ready with configured roast`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        assertEquals(Inkburntumber2Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.roast)
    }

    @Test
    fun `full roast and full manganese computes full toffee`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(20))
        h.dispatch(Inkburntumber2Event.SetManganese(1f))
        assertEquals(1f, h.state.toffee, 1e-6f)
        assertEquals(Inkburntumber2Stage.Ready, h.stage)
    }

    @Test
    fun `zero roast and zero manganese computes zero toffee`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(0))
        h.dispatch(Inkburntumber2Event.SetManganese(0f))
        assertEquals(0f, h.state.toffee, 1e-6f)
    }

    @Test
    fun `mid roast and half manganese computes half toffee`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(0.5f))
        // 判据③中值：10/20×0.65 + 0.5×0.35 = 0.325 + 0.175 = 0.5
        assertEquals(0.5f, h.state.toffee, 1e-6f)
    }

    @Test
    fun `roast below zero and above twenty both clamp`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(-1))
        assertEquals(0, h.state.spec.roast)
        h.dispatch(Inkburntumber2Event.SetRoast(21))
        assertEquals(20, h.state.spec.roast)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkburntumber2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `manganese below zero and above one both clamp`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(-0.2f))
        assertEquals(0f, h.state.spec.manganeseRatio, 1e-6f)
        h.dispatch(Inkburntumber2Event.SetManganese(1.2f))
        assertEquals(1f, h.state.spec.manganeseRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `manganese below two tenths marks ashy and counts`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(0.15f))
        assertTrue(h.state.ashy)
        assertEquals(1, h.stats.ashyCount)
        assertEquals(Inkburntumber2Stage.Degraded, h.stage)
        assertEquals(Inkburntumber2Mark.ASHY, h.lastMark)
    }

    @Test
    fun `manganese at two tenths stays not ashy`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(0.2f))
        assertFalse(h.state.ashy)
        assertEquals(0, h.stats.ashyCount)
    }

    @Test
    fun `nan manganese fails the host`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetManganese(Float.NaN))
        assertEquals(Inkburntumber2Stage.Failed, h.stage)
        assertEquals(Inkburntumber2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite manganese fails the host`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetManganese(Float.POSITIVE_INFINITY))
        assertEquals(Inkburntumber2Stage.Failed, h.stage)
        assertEquals(Inkburntumber2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetManganese(Float.NaN))
        h.dispatch(Inkburntumber2Event.SetRoast(5))
        assertEquals(Inkburntumber2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkburntumber2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `manganese before roast is rejected and stays empty`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetManganese(0.5f))
        assertEquals(Inkburntumber2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkburntumber2Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.manganeseRatio, 1e-6f)
    }

    @Test
    fun `repeated same roast is idempotent and state unchanged`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(0.5f))
        val before = h.state.toffee
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkburntumber2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.toffee, 1e-6f)
        assertEquals(10, h.state.spec.roast)
    }

    @Test
    fun `repeated same manganese is idempotent`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(0.5f))
        h.dispatch(Inkburntumber2Event.SetManganese(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.manganeseRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(-1))
        h.dispatch(Inkburntumber2Event.SetManganese(1.2f))
        h.dispatch(Inkburntumber2Event.Reset)
        assertEquals(Inkburntumber2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.roast)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkBurntumber2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names manganese field`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetManganese(Float.NaN))
        assertTrue(h.reason!!.contains("锰比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkBurntumber2Host()
        h.dispatch(Inkburntumber2Event.SetRoast(10))
        h.dispatch(Inkburntumber2Event.SetManganese(Float.POSITIVE_INFINITY))
        h.dispatch(Inkburntumber2Event.Reset)
        assertEquals(Inkburntumber2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkburntumber2Mark.PLAIN, h.lastMark)
    }
}
