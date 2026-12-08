package io.legado.app.core.host.inkchineseink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中国墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkchineseinkHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no sluggish`() {
        val h = InkchineseinkHost()
        assertEquals(InkchineseinkStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.sluggish)
        assertEquals(0f, h.state.spec.sootRatio, 1e-4f)
        assertEquals(0f, h.state.spec.glueRichness, 1e-4f)
    }

    @Test
    fun `set soot seeds condition and lands ready`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        assertEquals(InkchineseinkStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.sootRatio, 1e-4f)
    }

    @Test
    fun `standard soot and glue compute half depth without sluggish`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        // 0.5×0.75 + 0.5×0.25 = 0.375 + 0.125 = 0.5，不判滞笔。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.sluggish)
        assertEquals(InkchineseinkStage.Ready, h.stage)
    }

    @Test
    fun `soot below zero clamps to zero and above one clamps to one`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(-0.2f))
        assertEquals(0f, h.state.spec.sootRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkchineseinkEvent.SetSoot(1.5f))
        assertEquals(1f, h.state.spec.sootRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `glue below zero clamps to zero and above one clamps to one`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(-0.3f))
        assertEquals(0f, h.state.spec.glueRichness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkchineseinkEvent.SetGlue(1.6f))
        assertEquals(1f, h.state.spec.glueRichness, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `rich glue marks sluggish and degrades`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.9f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
        assertEquals(InkchineseinkMark.SLUGGISH, h.lastMark)
        assertEquals(InkchineseinkStage.Degraded, h.stage)
    }

    @Test
    fun `glue exactly zero point eight does not sluggish`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.8f))
        // 严格大于 0.8 才判滞笔，临界值 0.8 不判。
        assertFalse(h.state.sluggish)
    }

    @Test
    fun `glue zero point eight one is sluggish`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.81f))
        assertTrue(h.state.sluggish)
    }

    @Test
    fun `soot event reads back sluggish without double counting`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.9f))
        h.dispatch(InkchineseinkEvent.SetSoot(0.6f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
        assertEquals(InkchineseinkMark.PLAIN, h.lastMark)
    }

    @Test
    fun `depth reaches one at full soot and glue`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(1f))
        h.dispatch(InkchineseinkEvent.SetGlue(1f))
        assertEquals(1f, h.state.depth, 1e-4f)
        assertTrue(h.state.depth <= 1f)
    }

    @Test
    fun `depth stays zero at bare soot and glue`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0f))
        h.dispatch(InkchineseinkEvent.SetGlue(0f))
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.state.depth >= 0f)
    }

    @Test
    fun `repeating same soot and glue is idempotent`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkchineseinkMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `set glue before soot is rejected and stays empty`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        assertEquals(InkchineseinkStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchineseinkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan soot enters failed and later events are rejected`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(Float.NaN))
        assertEquals(InkchineseinkStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchineseinkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite soot enters failed`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(Float.POSITIVE_INFINITY))
        assertEquals(InkchineseinkStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `nan glue enters failed`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(Float.NaN))
        assertEquals(InkchineseinkStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(0.5f))
        h.dispatch(InkchineseinkEvent.Reset)
        assertEquals(InkchineseinkStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(-0.2f))
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        assertEquals(InkchineseinkStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.sootRatio, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(-0.2f))
        h.dispatch(InkchineseinkEvent.SetSoot(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkchineseinkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names soot field`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(Float.NaN))
        assertTrue(h.reason!!.contains("松烟"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkchineseinkHost()
        h.dispatch(InkchineseinkEvent.SetSoot(0.5f))
        h.dispatch(InkchineseinkEvent.SetGlue(Float.POSITIVE_INFINITY))
        h.dispatch(InkchineseinkEvent.Reset)
        assertEquals(InkchineseinkStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkchineseinkMark.PLAIN, h.lastMark)
    }
}
