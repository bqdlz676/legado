package io.legado.app.core.host.inksaffron2

import io.legado.app.core.host.inksaffron2.Inksaffron2Event
import io.legado.app.core.host.inksaffron2.Inksaffron2Host
import io.legado.app.core.host.inksaffron2.Inksaffron2Mark
import io.legado.app.core.host.inksaffron2.Inksaffron2Stage
import io.legado.app.core.host.inksaffron2.Inksaffron2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏红花黄单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Inksaffron2HostTest {

    private fun host() = Inksaffron2Host()

    @Test
    fun `fresh host starts empty with zero warmth and not faded`() {
        val h = host()
        assertEquals(Inksaffron2Stage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.faded)
        assertEquals(Inksaffron2Stats.Empty, h.stats)
    }

    @Test
    fun `set threads only lands ready with sun term neutral`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        assertEquals(Inksaffron2Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.threadParts)
        assertEquals(0, h.state.spec.sunHours)
        assertFalse(h.state.faded)
    }

    @Test
    fun `baseline full threads and zero sun computes full warmth`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(14))
        h.dispatch(Inksaffron2Event.SetSun(0))
        // 14/14×0.75 = 0.75；72/72×0.25 = 0.25；合计 1。
        assertEquals(1f, h.state.warmth, 1e-4f)
        assertEquals(Inksaffron2Stage.Ready, h.stage)
    }

    @Test
    fun `baseline zero threads and full sun computes zero warmth`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(0))
        h.dispatch(Inksaffron2Event.SetSun(72))
        // 蕊份项 0；(72−72)/72×0.25 = 0。
        assertEquals(0f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `baseline seven threads thirty six sun computes half warmth`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(36))
        // 7/14×0.75 = 0.375；(72−36)/72×0.25 = 0.125；合计 0.5。
        assertEquals(0.5f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `threads below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(-3))
        assertEquals(0, h.state.spec.threadParts)
        assertEquals(Inksaffron2Stage.Degraded, h.stage)
        assertEquals(Inksaffron2Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `threads above upper bound clamps to fourteen`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(20))
        assertEquals(14, h.state.spec.threadParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sun below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(-5))
        assertEquals(0, h.state.spec.sunHours)
        assertEquals(Inksaffron2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sun above upper bound clamps to seventy two`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(90))
        assertEquals(72, h.state.spec.sunHours)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy sun marks faded and counts`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(49))
        // 49 > 48，褪白。
        assertTrue(h.state.faded)
        assertEquals(Inksaffron2Stage.Degraded, h.stage)
        assertEquals(Inksaffron2Mark.FADED, h.lastMark)
        assertEquals(1, h.stats.fadedCount)
    }

    @Test
    fun `re-issuing threads after faded does not double count`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(49))
        assertEquals(1, h.stats.fadedCount)
        // 同态再发蕊份：褪白仍成立，蕊份事件只回读，计数不再增加。
        h.dispatch(Inksaffron2Event.SetThreads(8))
        assertTrue(h.state.faded)
        assertEquals(1, h.stats.fadedCount)
    }

    @Test
    fun `sun at forty eight stays not faded`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(48))
        // 48 不满足严格大于 48。
        assertFalse(h.state.faded)
        assertEquals(Inksaffron2Stage.Ready, h.stage)
        assertEquals(0, h.stats.fadedCount)
    }

    @Test
    fun `repeat same threads is idempotent without success count`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetThreads(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(Inksaffron2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same sun is idempotent`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(36))
        h.dispatch(Inksaffron2Event.SetSun(36))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `sun before threads rejected and stays empty`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetSun(36))
        assertEquals(Inksaffron2Stage.Empty, h.stage)
        assertEquals(Inksaffron2Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.sunHours)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(20))
        h.dispatch(Inksaffron2Event.SetSun(36))
        h.dispatch(Inksaffron2Event.Reset)
        assertEquals(Inksaffron2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.threadParts)
        assertEquals(0, h.state.spec.sunHours)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot exposes stable keys and empty baseline all zero`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("fadedCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
        val emptySnap = Inksaffron2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset after faded clears faded flag and mark`() {
        val h = host()
        h.dispatch(Inksaffron2Event.SetThreads(7))
        h.dispatch(Inksaffron2Event.SetSun(49))
        h.dispatch(Inksaffron2Event.Reset)
        assertEquals(Inksaffron2Stage.Empty, h.stage)
        assertFalse(h.state.faded)
        assertEquals(Inksaffron2Mark.PLAIN, h.lastMark)
    }
}
