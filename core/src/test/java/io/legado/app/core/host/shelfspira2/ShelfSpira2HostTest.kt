package io.legado.app.core.host.shelfspira2

import io.legado.app.core.host.shelfspira2.Shelfspira2Event
import io.legado.app.core.host.shelfspira2.ShelfSpira2Host
import io.legado.app.core.host.shelfspira2.Shelfspira2Mark
import io.legado.app.core.host.shelfspira2.Shelfspira2Stage
import io.legado.app.core.host.shelfspira2.ShelfSpira2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绳纹圈状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfSpira2HostTest {

    @Test
    fun `fresh host starts empty with zero twist and not slack`() {
        val h = ShelfSpira2Host()
        assertEquals(Shelfspira2Stage.Empty, h.stage)
        assertEquals(0f, h.state.twist, 1e-6f)
        assertFalse(h.state.slack)
    }

    @Test
    fun `set coils lands ready with configured coils`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        assertEquals(Shelfspira2Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.coils)
    }

    @Test
    fun `full coils and full band computes full twist`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(10))
        h.dispatch(Shelfspira2Event.SetBand(60))
        assertEquals(1f, h.state.twist, 1e-6f)
        assertEquals(Shelfspira2Stage.Ready, h.stage)
    }

    @Test
    fun `minimum coils and minimum band compute low twist`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(2))
        h.dispatch(Shelfspira2Event.SetBand(8))
        assertEquals(0.17f, h.state.twist, 1e-6f)
    }

    @Test
    fun `mid values compute mid twist`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        h.dispatch(Shelfspira2Event.SetBand(34))
        assertEquals(0.585f, h.state.twist, 1e-6f)
    }

    @Test
    fun `coils below two and above ten both clamp`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(1))
        assertEquals(2, h.state.spec.coils)
        h.dispatch(Shelfspira2Event.SetCoils(20))
        assertEquals(10, h.state.spec.coils)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfspira2Stage.Degraded, h.stage)
    }

    @Test
    fun `band below eight and above sixty both clamp`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        h.dispatch(Shelfspira2Event.SetBand(4))
        assertEquals(8, h.state.spec.bandMm)
        h.dispatch(Shelfspira2Event.SetBand(70))
        assertEquals(60, h.state.spec.bandMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow band marks slack and counts`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        h.dispatch(Shelfspira2Event.SetBand(12))
        assertTrue(h.state.slack)
        assertEquals(1, h.stats.slackCount)
        assertEquals(Shelfspira2Stage.Degraded, h.stage)
        assertEquals(Shelfspira2Mark.SLACK, h.lastMark)
    }

    @Test
    fun `band at sixteen stays not slack`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        h.dispatch(Shelfspira2Event.SetBand(16))
        assertFalse(h.state.slack)
        assertEquals(0, h.stats.slackCount)
    }

    @Test
    fun `repeated same coils is idempotent and state unchanged`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        val before = h.state.twist
        h.dispatch(Shelfspira2Event.SetCoils(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfspira2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.twist, 1e-6f)
        assertEquals(6, h.state.spec.coils)
    }

    @Test
    fun `repeated same band is idempotent`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        h.dispatch(Shelfspira2Event.SetBand(34))
        h.dispatch(Shelfspira2Event.SetBand(34))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(34, h.state.spec.bandMm)
    }

    @Test
    fun `band before coils is rejected and stays empty`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetBand(34))
        assertEquals(Shelfspira2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfspira2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.bandMm)
    }

    @Test
    fun `slack is not judged before band setter succeeds`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        assertFalse(h.state.slack)
        assertEquals(0, h.stats.slackCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(6))
        val successBefore = h.stats.successCount
        h.dispatch(Shelfspira2Event.SetCoils(6))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetBand(34))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(1))
        h.dispatch(Shelfspira2Event.SetBand(4))
        h.dispatch(Shelfspira2Event.Reset)
        assertEquals(Shelfspira2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.coils)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfSpira2Host()
        h.dispatch(Shelfspira2Event.SetCoils(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfSpira2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
