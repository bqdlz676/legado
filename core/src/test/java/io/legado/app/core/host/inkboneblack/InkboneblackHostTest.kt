package io.legado.app.core.host.inkboneblack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨黑墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkboneblackHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no ashen`() {
        val h = InkboneblackHost()
        assertEquals(InkboneblackStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.ashen)
    }

    @Test
    fun `set char seeds condition and lands ready`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        assertEquals(InkboneblackStage.Ready, h.stage)
        assertEquals(50f, h.state.spec.boneCharG, 1e-4f)
    }

    @Test
    fun `standard char and minutes compute half depth without ashen`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        // 50/100×0.5 + 90/180×0.5 = 0.25 + 0.25 = 0.5，不判返灰。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.ashen)
        assertEquals(InkboneblackStage.Ready, h.stage)
    }

    @Test
    fun `char below zero clamps to zero and above hundred clamps to hundred`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(-5f))
        assertEquals(0f, h.state.spec.boneCharG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkboneblackEvent.SetChar(150f))
        assertEquals(100f, h.state.spec.boneCharG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `minutes below zero clamps to zero and above one eighty clamps to one eighty`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(-10))
        assertEquals(0, h.state.spec.calcineMinutes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkboneblackEvent.SetMinutes(240))
        assertEquals(180, h.state.spec.calcineMinutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short calcine marks ashen and degrades`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(30))
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.ashenCount)
        assertEquals(InkboneblackMark.ASHEN, h.lastMark)
        assertEquals(InkboneblackStage.Degraded, h.stage)
    }

    @Test
    fun `minutes exactly forty does not ash`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(40))
        // 严格小于 40 才判返灰，临界值 40 不判。
        assertFalse(h.state.ashen)
    }

    @Test
    fun `char event reads back ashen without double counting`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(30))
        h.dispatch(InkboneblackEvent.SetChar(60f))
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.ashenCount)
        assertEquals(InkboneblackMark.PLAIN, h.lastMark)
    }

    @Test
    fun `depth never exceeds one even at full char and minutes`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(100f))
        h.dispatch(InkboneblackEvent.SetMinutes(180))
        assertEquals(1f, h.state.depth, 1e-4f)
        assertTrue(h.state.depth <= 1f)
    }

    @Test
    fun `repeating same char and minutes is idempotent`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkboneblackMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `set minutes before char is rejected and stays empty`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        assertEquals(InkboneblackStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneblackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan char enters failed and later events are rejected`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(Float.NaN))
        assertEquals(InkboneblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneblackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite char enters failed`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(Float.POSITIVE_INFINITY))
        assertEquals(InkboneblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetMinutes(90))
        h.dispatch(InkboneblackEvent.Reset)
        assertEquals(InkboneblackStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(-5f))
        h.dispatch(InkboneblackEvent.SetChar(50f))
        assertEquals(InkboneblackStage.Degraded, h.stage)
        assertEquals(50f, h.state.spec.boneCharG, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(-5f))
        h.dispatch(InkboneblackEvent.SetChar(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkboneblackStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names char field`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(Float.NaN))
        assertTrue(h.reason!!.contains("骨炭"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkboneblackHost()
        h.dispatch(InkboneblackEvent.SetChar(50f))
        h.dispatch(InkboneblackEvent.SetChar(Float.POSITIVE_INFINITY))
        h.dispatch(InkboneblackEvent.Reset)
        assertEquals(InkboneblackStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkboneblackMark.PLAIN, h.lastMark)
    }
}
