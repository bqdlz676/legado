package io.legado.app.core.host.embosslight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 光照反光纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbosslightHostTest {

    private fun host() = EmbosslightHost()

    private fun define(h: EmbosslightHost, angle: Int, metalness: Int, nowMs: Long = 0L) {
        h.dispatch(LightEvent.Define(angleDeg = angle, metalness = metalness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.highlightX)
        assertEquals(0, h.state.highlightY)
        assertEquals(0, h.state.reflectIntensity)
        assertFalse(h.state.doubleReflect)
        assertEquals(LightStage.Empty, h.stage)
        assertEquals(LightMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero angle zero metalness gives plain origin highlight`() {
        val h = host()
        define(h, 0, 0)
        assertEquals(0, h.state.highlightX)
        assertEquals(250, h.state.highlightY)
        assertEquals(0, h.state.reflectIntensity)
        assertEquals(LightMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ninety degree band boosts intensity by factor twelve`() {
        val h = host()
        define(h, 90, 500)
        assertEquals(250, h.state.highlightX)
        assertEquals(500, h.state.highlightY)
        assertEquals(1, h.state.bandCode)
        assertEquals(600, h.state.reflectIntensity)
        assertEquals(LightMark.BAND, h.lastMark)
        assertEquals(1, h.stats.bandCount)
    }

    @Test
    fun `one hundred eighty degree outside band keeps plain intensity`() {
        val h = host()
        define(h, 180, 500)
        assertEquals(500, h.state.highlightX)
        assertEquals(750, h.state.highlightY)
        assertEquals(0, h.state.bandCode)
        assertEquals(500, h.state.reflectIntensity)
        assertEquals(LightMark.PLAIN, h.lastMark)
    }

    @Test
    fun `full metal in band triggers double reflection`() {
        val h = host()
        define(h, 90, 1000)
        assertEquals(1000, h.state.reflectIntensity)
        assertTrue(h.state.doubleReflect)
        assertEquals(100, h.state.reflectMargin)
        assertEquals(LightMark.DOUBLE, h.lastMark)
        assertEquals(1, h.stats.doubleCount)
    }

    @Test
    fun `high metal outside band reaches high mark without double`() {
        val h = host()
        define(h, 180, 850)
        assertEquals(850, h.state.reflectIntensity)
        assertFalse(h.state.doubleReflect)
        assertEquals(0, h.state.reflectMargin)
        assertEquals(LightMark.HIGH, h.lastMark)
    }

    @Test
    fun `metalness above thousand clamps and degrades`() {
        val h = host()
        define(h, 0, 1001)
        assertEquals(1000, h.state.reflectIntensity)
        assertEquals(LightMark.METAL_CLAMP, h.lastMark)
        assertEquals(LightStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative metalness fails`() {
        val h = host()
        define(h, 90, -1)
        assertEquals(LightStage.Failed, h.stage)
        assertEquals(LightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative angle fails`() {
        val h = host()
        define(h, -1, 500)
        assertEquals(LightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `angle above three fifty nine fails`() {
        val h = host()
        define(h, 360, 500)
        assertEquals(LightStage.Failed, h.stage)
        assertEquals(LightMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        define(h, 90, 1000)
        h.dispatch(LightEvent.Reset)
        assertEquals(0, h.state.highlightX)
        assertEquals(0, h.state.reflectIntensity)
        assertFalse(h.state.doubleReflect)
        assertEquals(LightStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        define(h, 90, 500)
        define(h, 90, 1000)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["bandCount"])
        assertEquals(1, snap["doubleCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `highlight ratios stay within zero to nine ninety nine`() {
        val h = host()
        define(h, 359, 300)
        assertTrue(h.state.highlightX in 0..999)
        assertTrue(h.state.highlightY in 0..999)
    }

    @Test
    fun `band boundary forty five in and forty four out`() {
        val h = host()
        define(h, 45, 500)
        assertEquals(1, h.state.bandCode)
        h.dispatch(LightEvent.Reset)
        define(h, 44, 500)
        assertEquals(0, h.state.bandCode)
    }

    @Test
    fun `band boundary three fifteen in and three sixteen out`() {
        val h = host()
        define(h, 315, 500)
        assertEquals(1, h.state.bandCode)
        h.dispatch(LightEvent.Reset)
        define(h, 316, 500)
        assertEquals(0, h.state.bandCode)
    }

    @Test
    fun `event timestamp recorded from input`() {
        val h = host()
        define(h, 120, 600, nowMs = 1700000000789L)
        assertEquals(1700000000789L, h.lastEventMs)
    }

    // 对账 · 复位只清装配面孔，事件总数与二次反光计数保留。
    @Test
    fun `reset keeps accumulated double stats`() {
        val h = host()
        define(h, 90, 1000)
        h.dispatch(LightEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.doubleCount)
    }

    // 对账 · 带外低反光计入常规无反光计数。
    @Test
    fun `plain outside band counts plain`() {
        val h = host()
        define(h, 180, 500)
        assertEquals(1, h.stats.plainCount)
    }
}
