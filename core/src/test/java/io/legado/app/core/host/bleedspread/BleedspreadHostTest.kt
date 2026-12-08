package io.legado.app.core.host.bleedspread

import io.legado.app.core.host.bleedspread.BleedspreadHost
import io.legado.app.core.host.bleedspread.SpreadEvent
import io.legado.app.core.host.bleedspread.SpreadMark
import io.legado.app.core.host.bleedspread.SpreadStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 渗化状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BleedspreadHostTest {

    @Test
    fun `fresh host starts empty with zero radius area and no blur`() {
        val h = BleedspreadHost()
        assertEquals(SpreadStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.area)
        assertFalse(h.state.blurred)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `balanced half ink and half absorbency give radius six area one thirteen`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(500))
        h.dispatch(SpreadEvent.SetAbsorbency(500))
        assertEquals(SpreadStage.Ready, h.stage)
        assertEquals(6, h.state.radius)
        assertEquals(113, h.state.area)
        assertFalse(h.state.blurred)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `full ink and full absorbency reach radius twenty five area one nine six two and blur`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        assertEquals(25, h.state.radius)
        assertEquals(1962, h.state.area)
        assertTrue(h.state.blurred)
        assertEquals(1, h.stats.blurredCount)
        assertEquals(SpreadStage.Degraded, h.stage)
        assertEquals(SpreadMark.BLURRED, h.lastMark)
    }

    @Test
    fun `re-issuing either setter while blurred does not double count`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        assertEquals(1, h.stats.blurredCount)
        // 同态再发墨量与吸水性：糊字仍成立，边沿不再累计，计数不再增加。
        h.dispatch(SpreadEvent.SetInk(900))
        h.dispatch(SpreadEvent.SetAbsorbency(900))
        assertTrue(h.state.blurred)
        assertEquals(1, h.stats.blurredCount)
    }

    @Test
    fun `radius exactly ten is the blur boundary and area three one four`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(800))
        h.dispatch(SpreadEvent.SetAbsorbency(500))
        assertEquals(10, h.state.radius)
        assertEquals(314, h.state.area)
        assertTrue(h.state.blurred)
    }

    @Test
    fun `radius five below the blur gate stays clean`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(400))
        h.dispatch(SpreadEvent.SetAbsorbency(500))
        assertEquals(5, h.state.radius)
        assertEquals(78, h.state.area)
        assertFalse(h.state.blurred)
        assertEquals(SpreadStage.Ready, h.stage)
    }

    @Test
    fun `zero ink yields zero radius and zero area`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(0))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.area)
        assertFalse(h.state.blurred)
    }

    @Test
    fun `zero absorbency yields zero radius and zero area`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(0))
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.area)
        assertFalse(h.state.blurred)
    }

    @Test
    fun `ink above upper bound is clamped to one thousand and counts clamped`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1500))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        assertEquals(1000, h.state.spec.ink)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(25, h.state.radius)
        assertEquals(SpreadStage.Degraded, h.stage)
    }

    @Test
    fun `absorbency below lower bound is clamped to zero`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(-5))
        assertEquals(0, h.state.spec.absorbency)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(0, h.state.radius)
    }

    @Test
    fun `repeated same ink after absorbency set is idempotent`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(500))
        h.dispatch(SpreadEvent.SetAbsorbency(500))
        h.dispatch(SpreadEvent.SetInk(500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(6, h.state.radius)
    }

    @Test
    fun `absorbency reported before ink is rejected and stays empty`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetAbsorbency(500))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SpreadMark.REJECTED, h.lastMark)
        assertEquals(SpreadStage.Empty, h.stage)
    }

    @Test
    fun `invalidate moves host to failed with reason`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.Invalidate("上游输入无法收口"))
        assertEquals(SpreadStage.Failed, h.stage)
        assertEquals(SpreadMark.INVALID, h.lastMark)
        assertEquals("上游输入无法收口", h.reason)
    }

    @Test
    fun `events after failed are rejected and state unchanged`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.Invalidate("坏数据"))
        h.dispatch(SpreadEvent.SetInk(600))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SpreadStage.Failed, h.stage)
        assertEquals(0, h.state.radius)
    }

    @Test
    fun `reset returns to empty while event totals persist`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        h.dispatch(SpreadEvent.Reset)
        assertEquals(SpreadStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.area)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `negative ink is clamped to zero without blur`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(-1))
        h.dispatch(SpreadEvent.SetAbsorbency(1000))
        assertEquals(0, h.state.spec.ink)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.blurred)
    }

    @Test
    fun `radius nine just below gate stays clean with area two five four`() {
        val h = BleedspreadHost()
        h.dispatch(SpreadEvent.SetInk(1000))
        h.dispatch(SpreadEvent.SetAbsorbency(399))
        assertEquals(9, h.state.radius)
        assertEquals(254, h.state.area)
        assertFalse(h.state.blurred)
    }
}
