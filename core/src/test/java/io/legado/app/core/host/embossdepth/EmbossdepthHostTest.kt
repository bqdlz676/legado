package io.legado.app.core.host.embossdepth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压花深度纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbossdepthHostTest {

    private fun host() = EmbossdepthHost()

    private fun define(h: EmbossdepthHost, depth: Int, direction: Int, nowMs: Long = 0L) {
        h.dispatch(DepthEvent.Define(depth = depth, direction = direction, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.highlightTop)
        assertEquals(0, h.state.shadowBottom)
        assertFalse(h.state.paperHurt)
        assertEquals(0, h.state.hurtMargin)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(DepthMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero depth yields plain blank emboss`() {
        val h = host()
        define(h, 0, 0)
        assertEquals(0, h.state.highlightTop)
        assertEquals(0, h.state.shadowBottom)
        assertFalse(h.state.paperHurt)
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(DepthMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.plainCount)
    }

    @Test
    fun `shallow depth one top light gives wide highlight`() {
        val h = host()
        define(h, 1, 0)
        assertEquals(12, h.state.highlightTop)
        assertEquals(8, h.state.shadowBottom)
        assertEquals(0, h.state.sector)
        assertEquals(DepthMark.SHALLOW, h.lastMark)
        assertEquals(1, h.stats.shallowCount)
    }

    @Test
    fun `medium depth five side light balances widths`() {
        val h = host()
        define(h, 5, 2)
        assertEquals(50, h.state.highlightTop)
        assertEquals(50, h.state.shadowBottom)
        assertEquals(1, h.state.sector)
        assertEquals(DepthMark.MEDIUM, h.lastMark)
        assertEquals(1, h.stats.deepCount)
    }

    @Test
    fun `deep depth seven bottom light widens shadow`() {
        val h = host()
        define(h, 7, 4)
        assertEquals(56, h.state.highlightTop)
        assertEquals(84, h.state.shadowBottom)
        assertEquals(2, h.state.sector)
        assertEquals(DepthMark.DEEP, h.lastMark)
    }

    @Test
    fun `depth nine reaches hurt threshold with zero margin`() {
        val h = host()
        define(h, 9, 0)
        assertTrue(h.state.paperHurt)
        assertEquals(0, h.state.hurtMargin)
        assertEquals(DepthMark.HURT, h.lastMark)
        assertEquals(1, h.stats.hurtCount)
    }

    @Test
    fun `depth ten hurts with one margin`() {
        val h = host()
        define(h, 10, 4)
        assertTrue(h.state.paperHurt)
        assertEquals(1, h.state.hurtMargin)
    }

    @Test
    fun `depth eight does not hurt paper`() {
        val h = host()
        define(h, 8, 2)
        assertFalse(h.state.paperHurt)
        assertEquals(0, h.state.hurtMargin)
        assertEquals(DepthMark.DEEP, h.lastMark)
    }

    @Test
    fun `depth above ten clamps and degrades`() {
        val h = host()
        define(h, 11, 0)
        assertEquals(1, h.state.hurtMargin)
        assertTrue(h.state.paperHurt)
        assertEquals(DepthMark.DEPTH_CLAMP, h.lastMark)
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative depth fails and counts invalid`() {
        val h = host()
        define(h, -1, 1)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(DepthMark.INVALID, h.lastMark)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative direction fails`() {
        val h = host()
        define(h, 5, -1)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(DepthMark.INVALID, h.lastMark)
    }

    @Test
    fun `direction above seven fails`() {
        val h = host()
        define(h, 5, 8)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        define(h, 9, 3)
        h.dispatch(DepthEvent.Reset)
        assertEquals(0, h.state.highlightTop)
        assertEquals(0, h.state.shadowBottom)
        assertFalse(h.state.paperHurt)
        assertEquals(DepthStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        define(h, 1, 0)
        define(h, 9, 7)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["shallowCount"])
        assertEquals(1, snap["hurtCount"])
        assertEquals(2, snap["topSectorCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `all widths stay within integer bounds`() {
        val h = host()
        define(h, 10, 7)
        assertTrue(h.state.highlightTop in 0..100)
        assertTrue(h.state.shadowBottom in 0..100)
    }

    @Test
    fun `event timestamp recorded from input`() {
        val h = host()
        define(h, 4, 6, nowMs = 1700000000123L)
        assertEquals(1700000000123L, h.lastEventMs)
    }

    // 对账 · 复位只清装配面孔，事件总数与伤纸计数保留。
    @Test
    fun `reset keeps accumulated hurt stats`() {
        val h = host()
        define(h, 9, 3)
        h.dispatch(DepthEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.hurtCount)
    }

    // 对账 · 深度三与六分别落浅压、中压档。
    @Test
    fun `depth three shallow and six medium bands`() {
        val shallow = host()
        define(shallow, 3, 2)
        assertEquals(DepthMark.SHALLOW, shallow.lastMark)
        assertEquals(1, shallow.stats.shallowCount)
        val medium = host()
        define(medium, 6, 2)
        assertEquals(DepthMark.MEDIUM, medium.lastMark)
        assertEquals(1, medium.stats.deepCount)
    }
}
