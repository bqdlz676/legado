package io.legado.app.core.host.shelfsima2

import io.legado.app.core.host.shelfsima2.Shelfsima2Event
import io.legado.app.core.host.shelfsima2.Shelfsima2Host
import io.legado.app.core.host.shelfsima2.Shelfsima2Mark
import io.legado.app.core.host.shelfsima2.Shelfsima2Stage
import io.legado.app.core.host.shelfsima2.Shelfsima2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 反曲线单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Shelfsima2HostTest {

    private fun host() = Shelfsima2Host()

    @Test
    fun `fresh host starts empty with zero softness and no harsh`() {
        val h = host()
        assertEquals(Shelfsima2Stage.Empty, h.stage)
        assertEquals(0f, h.state.softness, 1e-4f)
        assertFalse(h.state.harsh)
        assertEquals(Shelfsima2Stats.Empty, h.stats)
    }

    @Test
    fun `set lift only lands ready with lift term only`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(45))
        assertEquals(Shelfsima2Stage.Ready, h.stage)
        assertEquals(45, h.state.spec.liftMm)
        assertEquals(0, h.state.spec.overhangMm)
        // 45/90×0.6 = 0.3，出挑未设项为 0。
        assertEquals(0.3f, h.state.softness, 1e-4f)
        assertFalse(h.state.harsh)
    }

    @Test
    fun `set lift and overhang sums both terms`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(45))
        h.dispatch(Shelfsima2Event.SetOverhang(130))
        // 45/90×0.6 = 0.3；130/260×0.4 = 0.2；合计 0.5。
        assertEquals(0.5f, h.state.softness, 1e-4f)
        assertFalse(h.state.harsh)
        assertEquals(Shelfsima2Stage.Ready, h.stage)
    }

    @Test
    fun `lift below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(-12))
        assertEquals(0, h.state.spec.liftMm)
        assertEquals(Shelfsima2Stage.Degraded, h.stage)
        assertEquals(Shelfsima2Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lift above upper bound clamps to ninety`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(120))
        assertEquals(90, h.state.spec.liftMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang below lower bound clamps to ten`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(20))
        h.dispatch(Shelfsima2Event.SetOverhang(3))
        assertEquals(10, h.state.spec.overhangMm)
        assertEquals(Shelfsima2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang above upper bound clamps to two sixty`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(20))
        h.dispatch(Shelfsima2Event.SetOverhang(400))
        assertEquals(260, h.state.spec.overhangMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slender proportion lands harsh`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(20))
        h.dispatch(Shelfsima2Event.SetOverhang(100))
        // 20×4 = 80 < 100，生硬。
        assertTrue(h.state.harsh)
        assertEquals(Shelfsima2Stage.Degraded, h.stage)
        assertEquals(Shelfsima2Mark.HARSH, h.lastMark)
        assertEquals(1, h.stats.harshCount)
    }

    @Test
    fun `re-issuing overhang after harsh does not double count`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(20))
        h.dispatch(Shelfsima2Event.SetOverhang(100))
        assertEquals(1, h.stats.harshCount)
        // 同态再发出挑：生硬仍成立，边沿不翻转，计数不再增加。
        h.dispatch(Shelfsima2Event.SetOverhang(90))
        assertTrue(h.state.harsh)
        assertEquals(1, h.stats.harshCount)
    }

    @Test
    fun `proportion at ratio boundary not harsh`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(25))
        h.dispatch(Shelfsima2Event.SetOverhang(100))
        // 25×4 = 100，不满足严格小于。
        assertFalse(h.state.harsh)
        assertEquals(Shelfsima2Stage.Ready, h.stage)
    }

    @Test
    fun `repeat same lift is idempotent without success count`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(30))
        h.dispatch(Shelfsima2Event.SetLift(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(Shelfsima2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same overhang is idempotent`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(30))
        h.dispatch(Shelfsima2Event.SetOverhang(120))
        h.dispatch(Shelfsima2Event.SetOverhang(120))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `overhang before lift rejected and stays empty`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetOverhang(120))
        assertEquals(Shelfsima2Stage.Empty, h.stage)
        assertEquals(Shelfsima2Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.overhangMm)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(30))
        h.dispatch(Shelfsima2Event.SetOverhang(120))
        h.dispatch(Shelfsima2Event.Reset)
        assertEquals(Shelfsima2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.liftMm)
        assertEquals(0, h.state.spec.overhangMm)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `softness caps at one`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(90))
        h.dispatch(Shelfsima2Event.SetOverhang(260))
        assertEquals(1f, h.state.softness, 1e-4f)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(Shelfsima2Event.SetLift(30))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("harshCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
    }
}
