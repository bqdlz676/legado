package io.legado.app.core.host.creasedepth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折痕深度纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CreasedepthHostTest {

    private fun host() = CreasedepthHost()

    private fun define(h: CreasedepthHost, strength: Int, thickness: Int) {
        h.dispatch(DepthEvent.Define(strength = strength, thickness = thickness))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.depth)
        assertEquals(0, h.state.shadeDiff)
        assertFalse(h.state.pressInk)
        assertEquals(0, h.state.pressure)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(DepthMark.PLAIN, h.lastMark)
    }

    @Test
    fun `define zero strength yields plain blank crease`() {
        val h = host()
        define(h, 0, 1)
        assertEquals(0, h.state.depth)
        assertEquals(0, h.state.shadeDiff)
        assertFalse(h.state.pressInk)
        assertEquals(0, h.state.pressure)
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(DepthMark.PLAIN, h.lastMark)
    }

    @Test
    fun `shallow strength one gives small shade diff`() {
        val h = host()
        define(h, 100, 1)
        assertEquals(100, h.state.depth)
        assertEquals(10, h.state.shadeDiff)
        assertFalse(h.state.pressInk)
        assertEquals(DepthMark.SHALLOW, h.lastMark)
        assertEquals(1, h.stats.shallowCount)
    }

    @Test
    fun `medium strength two thickness doubles shade diff`() {
        val h = host()
        define(h, 500, 2)
        assertEquals(500, h.state.depth)
        assertEquals(100, h.state.shadeDiff)
        assertEquals(DepthMark.MEDIUM, h.lastMark)
        assertEquals(1, h.stats.deepCount)
    }

    @Test
    fun `deep strength above threshold presses ink`() {
        val h = host()
        define(h, 800, 1)
        assertTrue(h.state.pressInk)
        assertEquals(100, h.state.pressure)
        assertEquals(DepthMark.PRESS, h.lastMark)
        assertEquals(1, h.stats.pressCount)
    }

    @Test
    fun `exact threshold seven hundred presses with zero margin`() {
        val h = host()
        define(h, 700, 5)
        assertTrue(h.state.pressInk)
        assertEquals(0, h.state.pressure)
        assertEquals(DepthMark.PRESS, h.lastMark)
    }

    @Test
    fun `just below threshold does not press ink`() {
        val h = host()
        define(h, 699, 5)
        assertFalse(h.state.pressInk)
        assertEquals(0, h.state.pressure)
        assertEquals(DepthMark.MEDIUM, h.lastMark)
    }

    @Test
    fun `full strength thickest clamps shade diff to full`() {
        val h = host()
        define(h, 1000, 10)
        assertEquals(1000, h.state.depth)
        assertEquals(1000, h.state.shadeDiff)
        assertTrue(h.state.pressInk)
        assertEquals(300, h.state.pressure)
    }

    @Test
    fun `over thick thickness clamps to max and degrades`() {
        val h = host()
        define(h, 500, 20)
        assertEquals(500, h.state.shadeDiff)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DepthMark.THICK_CLAMP, h.lastMark)
        assertEquals(DepthStage.Degraded, h.stage)
    }

    @Test
    fun `negative strength fails and counts invalid`() {
        val h = host()
        define(h, -1, 1)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(DepthMark.INVALID, h.lastMark)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `strength above thousand fails`() {
        val h = host()
        define(h, 1001, 1)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero thickness fails`() {
        val h = host()
        define(h, 500, 0)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(DepthMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        define(h, 500, -4)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        define(h, 800, 3)
        h.dispatch(DepthEvent.Reset)
        assertEquals(0, h.state.depth)
        assertEquals(0, h.state.shadeDiff)
        assertFalse(h.state.pressInk)
        assertEquals(DepthStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        define(h, 100, 1)
        define(h, 800, 1)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["shallowCount"])
        assertEquals(1, snap["pressCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `all results stay within integer bounds`() {
        val h = host()
        define(h, 1000, 10)
        assertTrue(h.state.depth in 0..1000)
        assertTrue(h.state.shadeDiff in 0..1000)
        assertTrue(h.state.pressure in 0..300)
    }
}
