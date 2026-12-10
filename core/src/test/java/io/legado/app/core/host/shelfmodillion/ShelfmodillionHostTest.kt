package io.legado.app.core.host.shelfmodillion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架托檐石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmodillionHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no crack`() {
        val h = ShelfmodillionHost()
        assertEquals(ShelfmodillionStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeDepth, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `set brackets seeds condition and lands ready`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        assertEquals(ShelfmodillionStage.Ready, h.stage)
        assertEquals(6, h.state.spec.bracketCount)
    }

    @Test
    fun `standard brackets and out compute depth without crack`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(90f))
        // 6/12×0.5 + 90/160×0.5 = 0.25 + 0.28125 = 0.53125，不判断裂。
        assertEquals(0.53125f, h.state.shadeDepth, 1e-4f)
        assertFalse(h.state.cracked)
        assertEquals(ShelfmodillionStage.Ready, h.stage)
        assertEquals(ShelfmodillionMark.PLAIN, h.lastMark)
    }

    @Test
    fun `brackets below one clamps to one and counts clamped`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(0))
        assertEquals(1, h.state.spec.bracketCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmodillionMark.CLAMPED, h.lastMark)
        assertEquals(ShelfmodillionStage.Degraded, h.stage)
    }

    @Test
    fun `brackets above twelve clamps to twelve`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(20))
        assertEquals(12, h.state.spec.bracketCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative out clamps to twenty and huge out clamps to one sixty`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(-10f))
        assertEquals(20f, h.state.spec.corbelOutMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfmodillionEvent.SetOut(300f))
        assertEquals(160f, h.state.spec.corbelOutMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `out above one thirty marks cracked and degrades`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(140f))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelfmodillionMark.CRACKED, h.lastMark)
        assertEquals(ShelfmodillionStage.Degraded, h.stage)
    }

    @Test
    fun `out exactly one thirty does not crack`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(130f))
        assertFalse(h.state.cracked)
        assertEquals(ShelfmodillionMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max brackets and out yield full depth`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(12))
        h.dispatch(ShelfmodillionEvent.SetOut(160f))
        // 满托石 + 满挑出：深度 12/12×0.5 + 160/160×0.5 = 1.0；但挑出 160 超开裂闸门 130，仍判 cracked，满档深度不免除开裂。
        assertEquals(1f, h.state.shadeDepth, 1e-4f)
        assertTrue(h.state.cracked)
    }

    @Test
    fun `repeating same brackets and out is idempotent`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(90f))
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(90f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfmodillionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.53125f, h.state.shadeDepth, 1e-4f)
    }

    @Test
    fun `set out before brackets is rejected and stays empty`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetOut(90f))
        assertEquals(ShelfmodillionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmodillionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite out enters failed and later events are rejected`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(Float.NaN))
        assertEquals(ShelfmodillionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfmodillionEvent.SetBrackets(8))
        // 非有限进 Failed 已计一次 rejected；Failed 下再到的事件再拒一次，累计 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelfmodillionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(90f))
        h.dispatch(ShelfmodillionEvent.Reset)
        assertEquals(ShelfmodillionStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeDepth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(0))
        h.dispatch(ShelfmodillionEvent.SetBrackets(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfmodillionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `out just below threshold stays plain`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(3))
        h.dispatch(ShelfmodillionEvent.SetOut(129.9f))
        assertFalse(h.state.cracked)
        assertEquals(0, h.stats.crackedCount)
        assertEquals(ShelfmodillionMark.PLAIN, h.lastMark)
    }

    // 主路径：托石数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `brackets equal lower bound clamps neither`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(1))
        assertEquals(1, h.state.spec.bracketCount)
        assertEquals(ShelfmodillionMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：挑出量等于上限 160mm 不钳制，回读挑出量与 clamped 计数，不臆断裂标记方向。
    @Test
    fun `out equal upper bound clamps neither`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(160f))
        assertEquals(160f, h.state.spec.corbelOutMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining cracked on brackets event does not increment count again`() {
        val h = ShelfmodillionHost()
        h.dispatch(ShelfmodillionEvent.SetBrackets(6))
        h.dispatch(ShelfmodillionEvent.SetOut(140f))
        assertEquals(1, h.stats.crackedCount)
        h.dispatch(ShelfmodillionEvent.SetBrackets(8))
        assertEquals(1, h.stats.crackedCount)
        assertTrue(h.state.cracked)
    }
}
