package io.legado.app.core.host.readingchartophylax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读典籍掌守处状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingchartophylaxHostTest {

    @Test
    fun `fresh host starts empty with zero authority and no pending`() {
        val h = ReadingchartophylaxHost()
        assertEquals(ReadingchartophylaxStage.Empty, h.stage)
        assertEquals(0f, h.state.authority, 1e-4f)
        assertFalse(h.state.pending)
    }

    @Test
    fun `set capsae seeds condition and lands ready`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        assertEquals(ReadingchartophylaxStage.Ready, h.stage)
        assertEquals(30, h.state.spec.capsaCount)
    }

    @Test
    fun `standard capsae and seal compute half authority without pending`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        // 30/60×0.4 + 3/6×0.6 = 0.2 + 0.3 = 0.5，不判滞办。
        assertEquals(0.5f, h.state.authority, 1e-4f)
        assertFalse(h.state.pending)
        assertEquals(ReadingchartophylaxStage.Ready, h.stage)
    }

    @Test
    fun `capsa below one clamps to one and above sixty clamps to sixty`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(0))
        assertEquals(1, h.state.spec.capsaCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(90))
        assertEquals(60, h.state.spec.capsaCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `seal below zero clamps to zero and above six clamps to six`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(-1))
        assertEquals(0, h.state.spec.sealGrade)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingchartophylaxEvent.SetSeal(9))
        assertEquals(6, h.state.spec.sealGrade)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low seal with many capsae marks pending and degrades`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(40))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(1))
        // 印级 1 <= 1 且函匣 40 > 30 判滞办；权限 = 40/60×0.4 + 1/6×0.6 ≈ 0.3667。
        assertTrue(h.state.pending)
        assertEquals(0.3667f, h.state.authority, 1e-4f)
        assertEquals(1, h.stats.pendingCount)
        assertEquals(ReadingchartophylaxMark.PENDING, h.lastMark)
        assertEquals(ReadingchartophylaxStage.Degraded, h.stage)
    }

    @Test
    fun `seal one with thirty capsae does not pending`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(1))
        // 函匣严格大于 30 才判多函匣，临界值 30 不判。
        assertFalse(h.state.pending)
        assertEquals(0.3f, h.state.authority, 1e-4f)
    }

    @Test
    fun `seal two with many capsae does not pending`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(40))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(2))
        // 印级 2 > 1，不满足低印级条件，不判滞办。
        assertFalse(h.state.pending)
        assertEquals(0.4667f, h.state.authority, 1e-4f)
    }

    @Test
    fun `full input reaches authority one`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(60))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(6))
        assertEquals(1f, h.state.authority, 1e-4f)
        assertFalse(h.state.pending)
        assertEquals(ReadingchartophylaxMark.PLAIN, h.lastMark)
    }

    @Test
    fun `authority never exceeds one`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(60))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(6))
        assertTrue(h.state.authority <= 1f)
    }

    @Test
    fun `repeating same capsae and seal is idempotent`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingchartophylaxMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.authority, 1e-4f)
    }

    @Test
    fun `set seal before capsae is rejected and stays empty`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        assertEquals(ReadingchartophylaxStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchartophylaxMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        h.dispatch(ReadingchartophylaxEvent.Reset)
        assertEquals(ReadingchartophylaxStage.Empty, h.stage)
        assertEquals(0f, h.state.authority, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(0))
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        assertEquals(ReadingchartophylaxStage.Degraded, h.stage)
        assertEquals(30, h.state.spec.capsaCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(0))
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingchartophylaxStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        h.dispatch(ReadingchartophylaxEvent.SetSeal(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设函匣、印级未设，印级项取 0，authority 折算 30/60×0.4 = 0.2，不判滞办。
    @Test
    fun `capsae only blends seal zero part`() {
        val h = ReadingchartophylaxHost()
        h.dispatch(ReadingchartophylaxEvent.SetCapsae(30))
        assertEquals(0.2f, h.state.authority, 1e-4f)
        assertFalse(h.state.pending)
    }
}
