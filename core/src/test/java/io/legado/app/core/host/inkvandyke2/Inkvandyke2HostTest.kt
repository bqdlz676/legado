package io.legado.app.core.host.inkvandyke2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凡戴克褐单测：正例（土份油量齐备落 Ready、透明感折算）/ 边界（发浊闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设土份先报油量、非有限值进 Failed、Failed 拒入）三类齐，断言均为具体值。
 */
class Inkvandyke2HostTest {

    private fun host() = Inkvandyke2Host()

    @Test
    fun `earth and oil settle ready with translucency`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        assertEquals(Inkvandyke2Stage.Ready, h.stage)
        assertEquals(16, h.state.spec.earthParts)
        assertEquals(0.5f, h.state.spec.oilRatio, 1e-5f)
        assertEquals(0.775f, h.state.translucency, 1e-5f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `full earth and oil cap translucency at one`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        h.dispatch(Inkvandyke2Event.SetOil(1f))
        assertEquals(1f, h.state.translucency, 1e-5f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `oil above gate settles muddy degraded`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(0.9f))
        assertEquals(Inkvandyke2Stage.Degraded, h.stage)
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(0.68f, h.state.translucency, 1e-5f)
    }

    @Test
    fun `exact gate oil zero point eight is not muddy`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(0.8f))
        assertEquals(Inkvandyke2Stage.Ready, h.stage)
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
        assertEquals(0.635f, h.state.translucency, 1e-5f)
    }

    @Test
    fun `earth below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(-1))
        assertEquals(Inkvandyke2Stage.Degraded, h.stage)
        assertEquals(0, h.state.spec.earthParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `earth above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(20))
        assertEquals(16, h.state.spec.earthParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oil below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(-0.2f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oil above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(1.5f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oil before earth is rejected and stays empty`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        assertEquals(Inkvandyke2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkvandyke2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same earth and oil repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.775f, h.state.translucency, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        h.dispatch(Inkvandyke2Event.Reset)
        assertEquals(Inkvandyke2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.earthParts)
        assertEquals(0f, h.state.spec.oilRatio, 1e-5f)
        assertEquals(0f, h.state.translucency, 1e-5f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `fresh host starts empty with zero translucency`() {
        val h = host()
        assertEquals(Inkvandyke2Stage.Empty, h.stage)
        assertEquals(0f, h.state.translucency, 1e-5f)
        assertFalse(h.state.muddy)
        assertNull(h.reason)
    }

    @Test
    fun `nan oil settles failed with invalid mark`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(Float.NaN))
        assertEquals(Inkvandyke2Stage.Failed, h.stage)
        assertNotNull(h.reason)
        assertEquals(Inkvandyke2Mark.INVALID, h.lastMark)
    }

    @Test
    fun `failed host rejects later events`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(Float.NaN))
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        assertEquals(Inkvandyke2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(16))
        h.dispatch(Inkvandyke2Event.SetOil(0.5f))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("muddyCount"))
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(-1))
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        assertEquals(Inkvandyke2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `failed reason names oil field`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(Float.NaN))
        assertTrue(h.reason!!.contains("油量比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inkvandyke2Event.SetEarth(8))
        h.dispatch(Inkvandyke2Event.SetOil(Float.POSITIVE_INFINITY))
        h.dispatch(Inkvandyke2Event.Reset)
        assertEquals(Inkvandyke2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkvandyke2Mark.PLAIN, h.lastMark)
    }
}
