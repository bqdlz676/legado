package io.legado.app.core.host.inkgamboge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藤黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgambogeHostTest {

    @Test
    fun `fresh host starts empty with zero brightness and no dull`() {
        val h = InkgambogeHost()
        assertEquals(InkgambogeStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertFalse(h.state.dulled)
    }

    @Test
    fun `set resin seeds condition and lands ready`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        assertEquals(InkgambogeStage.Ready, h.stage)
        assertEquals(25f, h.state.spec.gambogeResinG, 1e-4f)
    }

    @Test
    fun `standard resin and ideal temp compute brightness without dull`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        // 25/50×0.6 + (1−0)×0.4 = 0.3 + 0.4 = 0.7，不判发暗。
        assertEquals(0.7f, h.state.brightness, 1e-4f)
        assertFalse(h.state.dulled)
        assertEquals(InkgambogeStage.Ready, h.stage)
        assertEquals(InkgambogeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `resin below zero clamps to zero and counts clamped`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(-5f))
        assertEquals(0f, h.state.spec.gambogeResinG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkgambogeMark.CLAMPED, h.lastMark)
        assertEquals(InkgambogeStage.Degraded, h.stage)
    }

    @Test
    fun `resin above fifty clamps to fifty`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(60f))
        assertEquals(50f, h.state.spec.gambogeResinG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative temp clamps to ten and huge temp clamps to one hundred`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(-5f))
        assertEquals(10f, h.state.spec.waterTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkgambogeEvent.SetTemp(150f))
        assertEquals(100f, h.state.spec.waterTempC, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp above eighty five marks dulled and degrades`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(90f))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
        assertEquals(InkgambogeMark.DULLED, h.lastMark)
        assertEquals(InkgambogeStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing resin after dulled does not double count`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(90f))
        assertEquals(1, h.stats.dulledCount)
        // 同态再发脂量：发暗仍成立，脂量事件只回读，计数不再增加。
        h.dispatch(InkgambogeEvent.SetResin(30f))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
    }

    @Test
    fun `temp exactly eighty five does not dull`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(85f))
        assertFalse(h.state.dulled)
        assertEquals(InkgambogeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max resin and ideal temp yield full brightness`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(50f))
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        assertEquals(1f, h.state.brightness, 1e-4f)
        assertFalse(h.state.dulled)
    }

    @Test
    fun `repeating same resin and temp is idempotent`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkgambogeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.7f, h.state.brightness, 1e-4f)
    }

    @Test
    fun `set temp before resin is rejected and stays empty`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        assertEquals(InkgambogeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgambogeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite resin enters failed and later events are rejected`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(Float.NaN))
        assertEquals(InkgambogeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgambogeEvent.SetResin(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgambogeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(55f))
        h.dispatch(InkgambogeEvent.Reset)
        assertEquals(InkgambogeStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(-1f))
        h.dispatch(InkgambogeEvent.SetResin(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkgambogeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `resin alone does not report dulled until temp arrives`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(20f))
        assertFalse(h.state.dulled)
        assertEquals(0, h.stats.dulledCount)
        h.dispatch(InkgambogeEvent.SetTemp(86f))
        assertTrue(h.state.dulled)
    }

    @Test
    fun `failed reason names resin field`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(Float.NaN))
        assertTrue(h.reason!!.contains("脂量"))
    }

    @Test
    fun `failed reason names temp field`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(25f))
        h.dispatch(InkgambogeEvent.SetTemp(Float.NaN))
        assertEquals(InkgambogeStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("水温"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgambogeHost()
        h.dispatch(InkgambogeEvent.SetResin(Float.POSITIVE_INFINITY))
        h.dispatch(InkgambogeEvent.Reset)
        assertEquals(InkgambogeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgambogeMark.PLAIN, h.lastMark)
    }
}
