package io.legado.app.core.host.meanderline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线排测算单测：正例（整步排满、余宽不足半、余宽达半）/ 边界（单单元超宽、
 * 恰为半单元、整除）/ 非法（边宽为零、边长为零、负值）三类齐，断言均为具体值。
 */
class MeanderLineHostTest {

    private fun host() = MeanderLineHost()

    private fun model(borderWidth: Long, unitSide: Int) =
        MeanderLineModel(borderWidth, unitSide, 1700000000000L)

    @Test
    fun `ready packs full units with zero remainder`() {
        val state = host().resolve(model(160L, 40))
        assertTrue(state is MeanderLineState.Ready)
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(4, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `ready leaves small remainder below half unit`() {
        val state = host().resolve(model(170L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(4, stats.unitCount)
        assertEquals(10L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `ready needs half unit when remainder reaches half`() {
        val state = host().resolve(model(185L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(4, stats.unitCount)
        assertEquals(25L, stats.lastRemainder)
        assertTrue(stats.needHalfUnit)
    }

    @Test
    fun `exact half remainder triggers half unit`() {
        val state = host().resolve(model(140L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(20L, stats.lastRemainder)
        assertTrue(stats.needHalfUnit)
    }

    @Test
    fun `single exact unit fills border`() {
        val state = host().resolve(model(40L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(1, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `degraded keeps zero count when side wider than border`() {
        val state = host().resolve(model(20L, 40))
        assertTrue(state is MeanderLineState.Degraded)
        val stats = (state as MeanderLineState.Degraded).stats
        assertEquals(0, stats.unitCount)
        assertEquals(20L, stats.lastRemainder)
        assertTrue(stats.needHalfUnit)
    }

    @Test
    fun `degraded below half keeps no half unit`() {
        val state = host().resolve(model(19L, 40))
        val stats = (state as MeanderLineState.Degraded).stats
        assertEquals(0, stats.unitCount)
        assertEquals(19L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `zero border width is empty`() {
        val state = host().resolve(model(0L, 40))
        assertTrue(state is MeanderLineState.Empty)
    }

    @Test
    fun `zero unit side is empty`() {
        val state = host().resolve(model(160L, 0))
        assertTrue(state is MeanderLineState.Empty)
    }

    @Test
    fun `negative border width is failed`() {
        val state = host().resolve(model(-1L, 40))
        assertTrue(state is MeanderLineState.Failed)
    }

    @Test
    fun `negative unit side is failed`() {
        val state = host().resolve(model(160L, -4))
        assertTrue(state is MeanderLineState.Failed)
    }

    @Test
    fun `remainder just under half needs no half unit`() {
        val state = host().resolve(model(139L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(19L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `even division packs large count`() {
        val state = host().resolve(model(400L, 25))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(16, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `tiny border degraded keeps one pixel remainder`() {
        val state = host().resolve(model(1L, 40))
        val stats = (state as MeanderLineState.Degraded).stats
        assertEquals(0, stats.unitCount)
        assertEquals(1L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `zero remainder never requests half unit`() {
        val state = host().resolve(model(80L, 40))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(2, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `odd leftover stays below half threshold`() {
        val state = host().resolve(model(960L, 25))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(38, stats.unitCount)
        assertEquals(10L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `120 by 30 packs four units zero leftover`() {
        val state = host().resolve(model(120L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(4, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `61 by 30 leaves one pixel below half`() {
        val state = host().resolve(model(61L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(2, stats.unitCount)
        assertEquals(1L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `91 by 30 leaves single pixel below half`() {
        val state = host().resolve(model(91L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(1L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `95 by 30 remainder five below half`() {
        val state = host().resolve(model(95L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(5L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `105 by 30 remainder half triggers half unit`() {
        val state = host().resolve(model(105L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(15L, stats.lastRemainder)
        assertTrue(stats.needHalfUnit)
    }

    @Test
    fun `degraded half border needs half unit`() {
        val state = host().resolve(model(15L, 30))
        val stats = (state as MeanderLineState.Degraded).stats
        assertEquals(0, stats.unitCount)
        assertEquals(15L, stats.lastRemainder)
        assertTrue(stats.needHalfUnit)
    }

    @Test
    fun `degraded just under half keeps no half unit`() {
        val state = host().resolve(model(14L, 30))
        val stats = (state as MeanderLineState.Degraded).stats
        assertEquals(0, stats.unitCount)
        assertEquals(14L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `wide unit single pixel leftover ready`() {
        val state = host().resolve(model(31L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(1, stats.unitCount)
        assertEquals(1L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `three units leave quarter side below half`() {
        val state = host().resolve(model(100L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(3, stats.unitCount)
        assertEquals(10L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }

    @Test
    fun `exact two units no half supplement`() {
        val state = host().resolve(model(60L, 30))
        val stats = (state as MeanderLineState.Ready).stats
        assertEquals(2, stats.unitCount)
        assertEquals(0L, stats.lastRemainder)
        assertFalse(stats.needHalfUnit)
    }
}
