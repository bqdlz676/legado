package io.legado.app.core.host.inkcochineal2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胭脂虫红单测：正例（份数锡媒齐备落 Ready、鲜度折算）/ 边界（偏橙闸门等号、上下限钳制、幂等、复位）/
 * 非法（未设份先报锡媒、非有限值进 Failed、Failed 拒入）三类齐，断言均为具体值。
 */
class Inkcochineal2HostTest {

    private fun host() = Inkcochineal2Host()

    @Test
    fun `scales then tin settles ready with brilliance`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.3f))
        assertEquals(Inkcochineal2Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.scaleParts)
        assertEquals(0.3f, h.state.spec.tinMordant, 1e-5f)
        assertEquals(0.44f, h.state.brilliance, 1e-5f)
        assertFalse(h.state.orangey)
    }

    @Test
    fun `full scales and mild tin keep ready`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(20))
        h.dispatch(Inkcochineal2Event.SetTin(0.5f))
        assertEquals(Inkcochineal2Stage.Ready, h.stage)
        assertEquals(0.85f, h.state.brilliance, 1e-5f)
        assertFalse(h.state.orangey)
    }

    @Test
    fun `tin above gate settles orangey degraded`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.8f))
        assertEquals(Inkcochineal2Stage.Degraded, h.stage)
        assertTrue(h.state.orangey)
        assertEquals(1, h.stats.orangeyCount)
        assertEquals(0.59f, h.state.brilliance, 1e-5f)
    }

    @Test
    fun `re-issuing scales after orangey does not double count`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.8f))
        assertEquals(1, h.stats.orangeyCount)
        // 同态再发份数：偏橙仍成立，份数事件只回读，计数不再增加。
        h.dispatch(Inkcochineal2Event.SetScales(12))
        assertTrue(h.state.orangey)
        assertEquals(1, h.stats.orangeyCount)
    }

    @Test
    fun `exact gate zero sixty five is not orangey`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.65f))
        assertEquals(Inkcochineal2Stage.Ready, h.stage)
        assertFalse(h.state.orangey)
        assertEquals(0, h.stats.orangeyCount)
    }

    @Test
    fun `scales below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(-3))
        assertEquals(0, h.state.spec.scaleParts)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkcochineal2Stage.Degraded, h.stage)
    }

    @Test
    fun `scales above twenty clamps to maximum`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(40))
        assertEquals(20, h.state.spec.scaleParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tin below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(-0.2f))
        assertEquals(0f, h.state.spec.tinMordant, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tin above one clamps to maximum`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(1.5f))
        assertEquals(1f, h.state.spec.tinMordant, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tin before scales is rejected and stays empty`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetTin(0.3f))
        assertEquals(Inkcochineal2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcochineal2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same scales and tin repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.3f))
        h.dispatch(Inkcochineal2Event.SetScales(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.44f, h.state.brilliance, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.3f))
        h.dispatch(Inkcochineal2Event.Reset)
        assertEquals(Inkcochineal2Stage.Empty, h.stage)
        assertEquals(0f, h.state.brilliance, 1e-5f)
        assertFalse(h.state.orangey)
    }

    @Test
    fun `nan tin settles failed with reason`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(Float.NaN))
        assertEquals(Inkcochineal2Stage.Failed, h.stage)
        assertNotNull(h.reason)
        assertEquals(Inkcochineal2Mark.INVALID, h.lastMark)
    }

    @Test
    fun `infinite tin settles failed`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(Float.POSITIVE_INFINITY))
        assertEquals(Inkcochineal2Stage.Failed, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `failed host rejects further events`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(Float.NaN))
        h.dispatch(Inkcochineal2Event.SetScales(5))
        assertEquals(Inkcochineal2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(0.3f))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("orangeyCount"))
    }

    @Test
    fun `failed reason names tin field`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(Float.NaN))
        assertTrue(h.reason!!.contains("锡媒"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inkcochineal2Event.SetScales(10))
        h.dispatch(Inkcochineal2Event.SetTin(Float.POSITIVE_INFINITY))
        h.dispatch(Inkcochineal2Event.Reset)
        assertEquals(Inkcochineal2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkcochineal2Mark.PLAIN, h.lastMark)
    }
}
