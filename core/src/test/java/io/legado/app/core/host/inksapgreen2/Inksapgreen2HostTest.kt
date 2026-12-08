package io.legado.app.core.host.inksapgreen2

import io.legado.app.core.host.inksapgreen2.Inksapgreen2Event
import io.legado.app.core.host.inksapgreen2.Inksapgreen2Host
import io.legado.app.core.host.inksapgreen2.Inksapgreen2Mark
import io.legado.app.core.host.inksapgreen2.Inksapgreen2Stage
import io.legado.app.core.host.inksapgreen2.Inksapgreen2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 汁绿单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Inksapgreen2HostTest {

    private fun host() = Inksapgreen2Host()

    @Test
    fun `fresh host starts empty with zero freshness and no yellowing`() {
        val h = host()
        assertEquals(Inksapgreen2Stage.Empty, h.stage)
        assertEquals(0f, h.state.freshness, 1e-4f)
        assertFalse(h.state.yellowing)
        assertEquals(Inksapgreen2Stats.Empty, h.stats)
    }

    @Test
    fun `set juice only lands ready with juice term only`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        assertEquals(Inksapgreen2Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.juiceParts)
        // 9/18×0.65 = 0.325，明矾未设项为 0。
        assertEquals(0.325f, h.state.freshness, 1e-4f)
        assertFalse(h.state.yellowing)
    }

    @Test
    fun `set juice and alum sums both terms`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        h.dispatch(Inksapgreen2Event.SetAlum(0.5f))
        // 9/18×0.65 = 0.325；(1-0.5)×0.35 = 0.175；合计 0.5。
        assertEquals(0.5f, h.state.freshness, 1e-4f)
        assertFalse(h.state.yellowing)
        assertEquals(Inksapgreen2Stage.Ready, h.stage)
    }

    @Test
    fun `juice below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(-3))
        assertEquals(0, h.state.spec.juiceParts)
        assertEquals(Inksapgreen2Stage.Degraded, h.stage)
        assertEquals(Inksapgreen2Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `juice above upper bound clamps to eighteen`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(25))
        assertEquals(18, h.state.spec.juiceParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(-0.2f))
        assertEquals(0f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(Inksapgreen2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum above upper bound clamps to one`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(1.4f))
        assertEquals(1f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high alum lands yellowing`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(0.7f))
        assertTrue(h.state.yellowing)
        assertEquals(Inksapgreen2Stage.Degraded, h.stage)
        assertEquals(Inksapgreen2Mark.YELLOWING, h.lastMark)
        assertEquals(1, h.stats.yellowingCount)
    }

    @Test
    fun `alum at gate boundary not yellowing`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(0.6f))
        // 严格大于 0.6 才发黄，等于不入。
        assertFalse(h.state.yellowing)
        assertEquals(Inksapgreen2Stage.Ready, h.stage)
    }

    @Test
    fun `nan alum settles failed without mutating snapshot`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        h.dispatch(Inksapgreen2Event.SetAlum(Float.NaN))
        assertEquals(Inksapgreen2Stage.Failed, h.stage)
        assertEquals(Inksapgreen2Mark.FAILED_INPUT, h.lastMark)
        assertEquals(1, h.stats.failedCount)
        assertEquals(0.325f, h.state.freshness, 1e-4f)
        assertFalse(h.state.yellowing)
    }

    @Test
    fun `infinite alum settles failed`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        h.dispatch(Inksapgreen2Event.SetAlum(Float.POSITIVE_INFINITY))
        assertEquals(Inksapgreen2Stage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `repeat same juice is idempotent without success count`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(Inksapgreen2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same alum is idempotent`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(0.4f))
        h.dispatch(Inksapgreen2Event.SetAlum(0.4f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `alum before juice rejected and stays empty`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetAlum(0.4f))
        assertEquals(Inksapgreen2Stage.Empty, h.stage)
        assertEquals(Inksapgreen2Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0f, h.state.spec.alumRatio, 1e-4f)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        h.dispatch(Inksapgreen2Event.SetAlum(0.4f))
        h.dispatch(Inksapgreen2Event.Reset)
        assertEquals(Inksapgreen2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.juiceParts)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `freshness caps at one`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(18))
        h.dispatch(Inksapgreen2Event.SetAlum(0f))
        assertEquals(1f, h.state.freshness, 1e-4f)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(6))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("yellowingCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
    }

    @Test
    fun `failed reason names alum field`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        h.dispatch(Inksapgreen2Event.SetAlum(Float.NaN))
        assertTrue(h.reason!!.contains("明矾占比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inksapgreen2Event.SetJuice(9))
        h.dispatch(Inksapgreen2Event.SetAlum(Float.POSITIVE_INFINITY))
        h.dispatch(Inksapgreen2Event.Reset)
        assertEquals(Inksapgreen2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inksapgreen2Mark.PLAIN, h.lastMark)
    }
}
