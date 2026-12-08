package io.legado.app.core.host.shelfarmilla

import io.legado.app.core.host.shelfarmilla.ShelfarmillaEvent
import io.legado.app.core.host.shelfarmilla.ShelfarmillaHost
import io.legado.app.core.host.shelfarmilla.ShelfarmillaMark
import io.legado.app.core.host.shelfarmilla.ShelfarmillaStage
import io.legado.app.core.host.shelfarmilla.ShelfarmillaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfarmillaHostTest {

    @Test
    fun `fresh host starts empty with zero tension and no loose`() {
        val h = ShelfarmillaHost()
        assertEquals(ShelfarmillaStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `set ring seeds condition and leaves host non empty`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        assertTrue(h.stage != ShelfarmillaStage.Empty)
        assertEquals(120f, h.state.spec.ringDiameterMm, 1e-4f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `full ring and twelve bands reach full tension without loose`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(240f))
        h.dispatch(ShelfarmillaEvent.SetBands(12))
        // 240/240×0.45 + 12/12×0.55 = 0.45 + 0.55 = 1.0，箍数 12 不松脱。
        assertEquals(1f, h.state.tension, 1e-4f)
        assertFalse(h.state.loose)
        assertEquals(ShelfarmillaStage.Ready, h.stage)
    }

    @Test
    fun `thin ring and single band yield low tension and loose`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(10f))
        h.dispatch(ShelfarmillaEvent.SetBands(1))
        // 10/240×0.45 + 1/12×0.55 ≈ 0.01875 + 0.04583 = 0.06458，箍数 1<2 判松脱。
        assertEquals(0.06458f, h.state.tension, 1e-4f)
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        assertEquals(ShelfarmillaMark.LOOSE, h.lastMark)
        assertEquals(ShelfarmillaStage.Degraded, h.stage)
    }

    @Test
    fun `medium ring and six bands land at half tension`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(6))
        // 120/240×0.45 + 6/12×0.55 = 0.225 + 0.275 = 0.5。
        assertEquals(0.5f, h.state.tension, 1e-4f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `two bands do not loose while one band does`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(2))
        assertFalse(h.state.loose)
        h.dispatch(ShelfarmillaEvent.SetBands(1))
        assertTrue(h.state.loose)
    }

    @Test
    fun `ring below ten clamps to ten and counts clamped`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(-5f))
        assertEquals(10f, h.state.spec.ringDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfarmillaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfarmillaStage.Degraded, h.stage)
    }

    @Test
    fun `ring above two hundred forty clamps to two hundred forty`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(300f))
        assertEquals(240f, h.state.spec.ringDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bands below one clamp to one`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(-3))
        assertEquals(1, h.state.spec.bandCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfarmillaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `bands above twelve clamps to twelve`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(20))
        assertEquals(12, h.state.spec.bandCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same ring and bands is idempotent`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(6))
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfarmillaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.tension, 1e-4f)
    }

    @Test
    fun `bands before ring is rejected and stays empty`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetBands(6))
        assertEquals(ShelfarmillaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarmillaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite ring enters failed and later events are rejected`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(Float.NaN))
        assertEquals(ShelfarmillaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfarmillaEvent.SetBands(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarmillaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(240f))
        h.dispatch(ShelfarmillaEvent.SetBands(12))
        h.dispatch(ShelfarmillaEvent.Reset)
        assertEquals(ShelfarmillaStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(300f))
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        assertEquals(ShelfarmillaStage.Degraded, h.stage)
        h.dispatch(ShelfarmillaEvent.Reset)
        assertEquals(ShelfarmillaStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(-5f))
        h.dispatch(ShelfarmillaEvent.SetRing(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 第二条 -5 仍越界钳制（主件 ShelfarmillaHost.kt 环径分支）；箍数未设不命中幂等（idempotent 需 rawBand!=null），clampedCount=2、idempotentCount=0。
        assertEquals(2, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = ShelfarmillaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：环径等于下限 10mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `ring equal lower bound clamps neither`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(10f))
        assertEquals(10f, h.state.spec.ringDiameterMm, 1e-4f)
        assertEquals(ShelfarmillaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：箍数等于上限 12 不钳制，不计 clamped。
    @Test
    fun `bands equal upper bound clamps neither`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(120f))
        h.dispatch(ShelfarmillaEvent.SetBands(12))
        assertEquals(12, h.state.spec.bandCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining loose on ring event does not increment count again`() {
        val h = ShelfarmillaHost()
        h.dispatch(ShelfarmillaEvent.SetRing(10f))
        h.dispatch(ShelfarmillaEvent.SetBands(1))
        assertEquals(1, h.stats.looseCount)
        h.dispatch(ShelfarmillaEvent.SetRing(60f))
        assertEquals(1, h.stats.looseCount)
        assertTrue(h.state.loose)
    }
}
