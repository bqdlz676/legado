package io.legado.app.core.host.shelfacanthus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 茛苕叶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfacanthusHostTest {

    @Test
    fun `fresh host starts empty with zero richness and no stiff`() {
        val h = ShelfacanthusHost()
        assertEquals(ShelfacanthusStage.Empty, h.stage)
        assertEquals(0f, h.state.richness, 1e-4f)
        assertFalse(h.state.stiff)
        assertEquals(3, h.state.spec.lobeCount)
        assertEquals(0f, h.state.spec.curlRatio, 1e-4f)
    }

    @Test
    fun `set lobes seeds condition and lands ready`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        assertEquals(ShelfacanthusStage.Ready, h.stage)
        assertEquals(10, h.state.spec.lobeCount)
    }

    @Test
    fun `standard lobes and curl compute richness without stiff`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.5f))
        // 10/18×0.5 + 0.5×0.5 = 0.2778 + 0.25 = 0.5278，不判板滞。
        assertEquals(0.5278f, h.state.richness, 1e-3f)
        assertFalse(h.state.stiff)
        assertEquals(ShelfacanthusStage.Ready, h.stage)
    }

    @Test
    fun `lobes below three clamp to three and above eighteen clamp to eighteen`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(-1))
        assertEquals(3, h.state.spec.lobeCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfacanthusEvent.SetLobes(40))
        assertEquals(18, h.state.spec.lobeCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `curl below zero clamps to zero and above one clamps to one`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(-0.3f))
        assertEquals(0f, h.state.spec.curlRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfacanthusEvent.SetCurl(1.6f))
        assertEquals(1f, h.state.spec.curlRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low curl marks stiff and degrades`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.19f))
        assertTrue(h.state.stiff)
        assertEquals(1, h.stats.stiffCount)
        assertEquals(ShelfacanthusMark.STIFF, h.lastMark)
        assertEquals(ShelfacanthusStage.Degraded, h.stage)
    }

    @Test
    fun `curl exactly zero point two does not stiff`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.2f))
        // 严格小于 0.2 才判板滞，临界值 0.2 不判。
        assertFalse(h.state.stiff)
    }

    @Test
    fun `curl zero point nineteen stiffens`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.19f))
        assertTrue(h.state.stiff)
    }

    @Test
    fun `lobe event reads back stiff without double counting`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.19f))
        h.dispatch(ShelfacanthusEvent.SetLobes(11))
        assertTrue(h.state.stiff)
        assertEquals(1, h.stats.stiffCount)
        assertEquals(ShelfacanthusMark.PLAIN, h.lastMark)
    }

    @Test
    fun `richness reaches one at eighteen lobes and full curl`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(18))
        h.dispatch(ShelfacanthusEvent.SetCurl(1f))
        assertEquals(1f, h.state.richness, 1e-4f)
        assertTrue(h.state.richness <= 1f)
    }

    @Test
    fun `richness stays floor at three lobes and bare curl`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(3))
        h.dispatch(ShelfacanthusEvent.SetCurl(0f))
        assertEquals(0.0833f, h.state.richness, 1e-3f)
        assertTrue(h.state.richness >= 0f)
    }

    @Test
    fun `repeating same lobes and curl is idempotent`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.5f))
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfacanthusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5278f, h.state.richness, 1e-3f)
    }

    @Test
    fun `set curl before lobes is rejected and stays empty`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetCurl(0.5f))
        assertEquals(ShelfacanthusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacanthusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan curl enters failed and later events are rejected`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(Float.NaN))
        assertEquals(ShelfacanthusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfacanthusEvent.SetLobes(11))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacanthusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite curl enters failed`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(Float.POSITIVE_INFINITY))
        assertEquals(ShelfacanthusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(0.5f))
        h.dispatch(ShelfacanthusEvent.Reset)
        assertEquals(ShelfacanthusStage.Empty, h.stage)
        assertEquals(0f, h.state.richness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(-1))
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        assertEquals(ShelfacanthusStage.Degraded, h.stage)
        assertEquals(10, h.state.spec.lobeCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(-1))
        h.dispatch(ShelfacanthusEvent.SetLobes(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfacanthusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：叶裂数等于下限 3 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `lobes equal lower bound clamps neither`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(3))
        assertEquals(3, h.state.spec.lobeCount)
        assertEquals(ShelfacanthusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：卷曲度等于上限 1 不钳制，不计 clamped。
    @Test
    fun `curl equal upper bound clamps neither`() {
        val h = ShelfacanthusHost()
        h.dispatch(ShelfacanthusEvent.SetLobes(10))
        h.dispatch(ShelfacanthusEvent.SetCurl(1f))
        assertEquals(1f, h.state.spec.curlRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
