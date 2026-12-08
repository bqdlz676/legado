package io.legado.app.core.host.inkochre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 赭石墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkochreHostTest {

    @Test
    fun `fresh host starts empty with zero warmth and no dull`() {
        val h = InkochreHost()
        assertEquals(InkochreStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.dulled)
    }

    @Test
    fun `set iron seeds condition and lands ready`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        assertEquals(InkochreStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.ironRatio, 1e-4f)
    }

    @Test
    fun `standard iron and temp compute half warmth without dull`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(450))
        // 0.5×0.6 + 450/900×0.4 = 0.3 + 0.2 = 0.5，不判发灰。
        assertEquals(0.5f, h.state.warmth, 1e-4f)
        assertFalse(h.state.dulled)
        assertEquals(InkochreStage.Ready, h.stage)
    }

    @Test
    fun `iron below zero clamps to zero`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkochreMark.CLAMPED, h.lastMark)
        assertEquals(InkochreStage.Degraded, h.stage)
    }

    @Test
    fun `iron above one clamps to one`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(1.5f))
        assertEquals(1f, h.state.spec.ironRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below zero clamps to zero and above nine hundred clamps to nine hundred`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(-50))
        assertEquals(0, h.state.spec.calcineTempC)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkochreEvent.SetTemp(1000))
        assertEquals(900, h.state.spec.calcineTempC)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp above seven hundred marks dulled and degrades`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(701))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
        assertEquals(InkochreMark.DULLED, h.lastMark)
        assertEquals(InkochreStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing iron after dulled does not double count`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(701))
        assertEquals(1, h.stats.dulledCount)
        // 同态再发含铁：发暗仍成立，含铁事件只回读，计数不再增加。
        h.dispatch(InkochreEvent.SetIron(0.6f))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
    }

    @Test
    fun `temp exactly seven hundred does not dull`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(700))
        assertFalse(h.state.dulled)
        assertEquals(InkochreMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max iron and temp yield full warmth`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(1f))
        h.dispatch(InkochreEvent.SetTemp(900))
        assertEquals(1f, h.state.warmth, 1e-4f)
        assertTrue(h.state.dulled)
    }

    @Test
    fun `repeating same iron and temp is idempotent`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(450))
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(450))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkochreMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `set temp before iron is rejected and stays empty`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetTemp(450))
        assertEquals(InkochreStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkochreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite iron enters failed and later events are rejected`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(Float.NaN))
        assertEquals(InkochreStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkochreEvent.SetTemp(450))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkochreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0.5f))
        h.dispatch(InkochreEvent.SetTemp(450))
        h.dispatch(InkochreEvent.Reset)
        assertEquals(InkochreStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `boundary iron zero and one are inclusive and not clamped`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(0f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(InkochreMark.PLAIN, h.lastMark)
        h.dispatch(InkochreEvent.SetIron(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(-0.2f))
        h.dispatch(InkochreEvent.SetTemp(450))
        h.dispatch(InkochreEvent.SetIron(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkochreStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("含铁"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkochreHost()
        h.dispatch(InkochreEvent.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(InkochreEvent.Reset)
        assertEquals(InkochreStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkochreMark.PLAIN, h.lastMark)
    }
}
