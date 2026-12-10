package io.legado.app.core.host.gluecure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 固化计时单测：逐条对照派单判据，断言已固化毫秒、可翻判定、剩余毫秒、
 * 阈值、文案键、命中原因与统计具体值。
 */
class GluecureHostTest {

    private fun host() = GluecureHost()

    @Test
    fun `cured standard glue reports ready with cured key`() {
        val h = host()
        val r = h.probe(13000L, 1000L, 2)
        assertEquals(CureStage.Ready, h.stage())
        assertEquals("glue.cure.cured", r.key)
        assertEquals("ok", r.reason)
        assertEquals(12000L, r.elapsedMs)
        assertEquals(12000L, r.thresholdMs)
        assertTrue(r.canTurn)
        assertEquals(0L, r.remainingMs)
    }

    @Test
    fun `still curing reports degraded and curing key`() {
        val h = host()
        val r = h.probe(5000L, 1000L, 2)
        assertEquals(CureStage.Degraded, h.stage())
        assertEquals("glue.cure.curing", r.key)
        assertEquals("curing", r.reason)
        assertEquals(4000L, r.elapsedMs)
        assertEquals(8000L, r.remainingMs)
        assertFalse(r.canTurn)
    }

    @Test
    fun `one millisecond below threshold still cannot turn`() {
        val h = host()
        val r = h.probe(12999L, 1000L, 2)
        assertFalse(r.canTurn)
        assertEquals(11999L, r.elapsedMs)
        assertEquals(1L, r.remainingMs)
        assertEquals(CureStage.Degraded, h.stage())
    }

    @Test
    fun `fast kind threshold is eight thousand`() {
        val h = host()
        val r = h.probe(10000L, 2000L, 1)
        assertEquals(8000L, r.thresholdMs)
        assertEquals(8000L, r.elapsedMs)
        assertTrue(r.canTurn)
        assertEquals(CureStage.Ready, h.stage())
    }

    @Test
    fun `slow kind threshold is sixteen thousand`() {
        val h = host()
        val r = h.probe(10000L, 2000L, 3)
        assertEquals(16000L, r.thresholdMs)
        assertEquals(8000L, r.elapsedMs)
        assertEquals(8000L, r.remainingMs)
        assertFalse(r.canTurn)
    }

    @Test
    fun `zero start reports empty not started`() {
        val h = host()
        val r = h.probe(5000L, 0L, 2)
        assertEquals(CureStage.Empty, h.stage())
        assertEquals("glue.cure.notstarted", r.key)
        assertEquals("notstarted", r.reason)
        assertEquals(0L, r.elapsedMs)
    }

    @Test
    fun `negative now reports failed clock`() {
        val h = host()
        val r = h.probe(-1L, 0L, 2)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("glue.cure.clock", r.key)
        assertEquals("clock", r.reason)
    }

    @Test
    fun `negative start reports failed clock`() {
        val h = host()
        val r = h.probe(5L, -2L, 2)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("clock", r.reason)
    }

    @Test
    fun `backward clock reports failed backward`() {
        val h = host()
        val r = h.probe(100L, 500L, 2)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("glue.cure.backward", r.key)
        assertEquals("backward", r.reason)
    }

    @Test
    fun `kind zero reports failed kind`() {
        val h = host()
        val r = h.probe(5000L, 1000L, 0)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("glue.cure.kind", r.key)
        assertEquals("kind", r.reason)
    }

    @Test
    fun `kind four reports failed kind`() {
        val h = host()
        val r = h.probe(5000L, 1000L, 4)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("kind", r.reason)
    }

    @Test
    fun `negative kind reports failed kind`() {
        val h = host()
        val r = h.probe(5000L, 1000L, -1)
        assertEquals(CureStage.Failed, h.stage())
        assertEquals("glue.cure.kind", r.key)
    }

    @Test
    fun `remaining is capped at zero once cured`() {
        val h = host()
        val r = h.probe(20000L, 1000L, 2)
        assertTrue(r.canTurn)
        assertEquals(0L, r.remainingMs)
        assertEquals(19000L, r.elapsedMs)
    }

    @Test
    fun `stats accumulate ready degraded empty failed separately`() {
        val h = host()
        h.probe(13000L, 1000L, 2)
        h.probe(5000L, 1000L, 2)
        h.probe(5000L, 0L, 2)
        h.probe(-1L, 0L, 2)
        val s = h.stats()
        assertEquals(4L, s.events)
        assertEquals(1L, s.ready)
        assertEquals(1L, s.degraded)
        assertEquals(1L, s.empty)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.cured)
        assertEquals(1L, s.curing)
        assertEquals(1L, s.notStarted)
        assertEquals(1L, s.clockNegative)
    }

    @Test
    fun `probe through accept probe event path`() {
        val h = host()
        val r = h.accept(CureEvent.Probe(9000L, 1000L, 2))
        // kind=2 STANDARD 阈值 12000ms；elapsed=8000 < 12000 未固化 → Degraded（非 Ready）
        assertEquals(CureStage.Degraded, h.stage())
        assertEquals(8000L, r.elapsedMs)
        assertEquals(9000L, r.nowMs)
        assertEquals(1000L, r.startMs)
    }

    @Test
    fun `reset returns to idle empty stage`() {
        val h = host()
        h.probe(13000L, 1000L, 2)
        val r = h.accept(CureEvent.Reset)
        assertEquals(CureStage.Empty, h.stage())
        assertEquals("", r.key)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `elapsed ms subtraction keeps concrete value`() {
        val h = host()
        val r = h.probe(9000L, 1000L, 3)
        assertEquals(8000L, r.elapsedMs)
        assertEquals(CureStage.Degraded, h.stage())
    }

    @Test
    fun `snapshot map exposes fixed count keys`() {
        val h = host()
        h.probe(13000L, 1000L, 2)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["ready"])
        assertEquals(0L, snap["failed"])
        assertEquals(1L, snap["events"])
    }

    @Test
    fun `慢干固化时长恰达阈值可翻`() {
        val h = host()
        val r = h.probe(17000L, 1000L, 3)
        assertEquals(16000L, r.elapsedMs)
        assertEquals(16000L, r.thresholdMs)
        assertTrue(r.canTurn)
        assertEquals(0L, r.remainingMs)
        assertEquals(CureStage.Ready, h.stage())
    }

    @Test
    fun `倒流与胶性非法细分计数复位后保留`() {
        val h = host()
        h.probe(100L, 500L, 2)
        h.probe(5000L, 1000L, 4)
        h.accept(CureEvent.Reset)
        val s = h.stats()
        assertEquals(2L, s.events)
        assertEquals(2L, s.failed)
        assertEquals(1L, s.backward)
        assertEquals(1L, s.kindIllegal)
        assertEquals(CureStage.Empty, h.stage())
    }
}
