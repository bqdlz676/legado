package io.legado.app.core.host.readinggarderobe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读更衣前室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggarderobeHostTest {

    @Test
    fun `fresh host starts empty with zero composure and no muggy`() {
        val h = ReadinggarderobeHost()
        assertEquals(ReadinggarderobeStage.Empty, h.stage)
        assertEquals(0f, h.state.composure, 1e-4f)
        assertFalse(h.state.muggy)
    }

    @Test
    fun `set pegs seeds condition and lands ready`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        assertEquals(ReadinggarderobeStage.Ready, h.stage)
        assertEquals(20, h.state.spec.pegCount)
    }

    @Test
    fun `standard pegs and ratio compute composure without muggy`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        // 20/40×0.4 + 0.6×0.6 = 0.2 + 0.36 = 0.56，不判潮闷。
        assertEquals(0.56f, h.state.composure, 1e-4f)
        assertFalse(h.state.muggy)
        assertEquals(ReadinggarderobeStage.Ready, h.stage)
    }

    @Test
    fun `pegs below four clamps to four and above forty clamps to forty`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(2))
        assertEquals(4, h.state.spec.pegCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinggarderobeEvent.SetPegs(60))
        assertEquals(40, h.state.spec.pegCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ratio below zero clamps to zero and above one clamps to one`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(-0.2f))
        assertEquals(0f, h.state.spec.dehumidifyRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(1.5f))
        assertEquals(1f, h.state.spec.dehumidifyRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low dehumidify marks muggy and degrades`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.2f))
        assertTrue(h.state.muggy)
        assertEquals(1, h.stats.muggyCount)
        assertEquals(ReadinggarderobeMark.MUGGY, h.lastMark)
        assertEquals(ReadinggarderobeStage.Degraded, h.stage)
    }

    @Test
    fun `ratio exactly zero point three does not muggy`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.3f))
        // 严格小于 0.3 才判潮闷，临界值 0.3 不判。
        assertFalse(h.state.muggy)
    }

    @Test
    fun `peg event reads back muggy without double counting`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.2f))
        h.dispatch(ReadinggarderobeEvent.SetPegs(30))
        assertTrue(h.state.muggy)
        assertEquals(1, h.stats.muggyCount)
        assertEquals(ReadinggarderobeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `composure never exceeds one even at full pegs and ratio`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(40))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(1f))
        assertEquals(1f, h.state.composure, 1e-4f)
        assertTrue(h.state.composure <= 1f)
    }

    @Test
    fun `repeating same pegs and ratio is idempotent`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggarderobeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.56f, h.state.composure, 1e-4f)
    }

    @Test
    fun `set dehumidify before pegs is rejected and stays empty`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        assertEquals(ReadinggarderobeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggarderobeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan ratio enters failed and later events are rejected`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(Float.NaN))
        assertEquals(ReadinggarderobeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggarderobeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite ratio enters failed`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(Float.POSITIVE_INFINITY))
        assertEquals(ReadinggarderobeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        h.dispatch(ReadinggarderobeEvent.Reset)
        assertEquals(ReadinggarderobeStage.Empty, h.stage)
        assertEquals(0f, h.state.composure, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(2))
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        assertEquals(ReadinggarderobeStage.Degraded, h.stage)
        assertEquals(20, h.state.spec.pegCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(2))
        h.dispatch(ReadinggarderobeEvent.SetPegs(2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggarderobeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设挂位 + 设除湿率两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(20))
        h.dispatch(ReadinggarderobeEvent.SetDehumidify(0.6f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设挂位 40、除湿率未设取 0，从容 = 40/40×0.4 + 0×0.6 = 0.4。
    @Test
    fun `pegs only blends zero ratio part`() {
        val h = ReadinggarderobeHost()
        h.dispatch(ReadinggarderobeEvent.SetPegs(40))
        assertEquals(0.4f, h.state.composure, 1e-4f)
    }
}
