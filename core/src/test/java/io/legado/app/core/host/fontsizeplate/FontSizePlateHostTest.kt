package io.legado.app.core.host.fontsizeplate

import io.legado.app.core.host.fontsizeplate.PlateEvent
import io.legado.app.core.host.fontsizeplate.PlateMark
import io.legado.app.core.host.fontsizeplate.PlateStage
import io.legado.app.core.host.fontsizeplate.FontSizePlateHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontSizePlateHostTest {

    private fun host() = FontSizePlateHost()

    @Test
    fun `initial ready sixteen sp preset two clean`() {
        val h = host()
        assertEquals(PlateStage.Ready, h.stage)
        assertEquals(16f, h.state.plate.sizeSp, 0f)
        assertEquals(2, h.state.presetIndex)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `preset zero maps to min size`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(0))
        assertEquals(12f, h.state.plate.sizeSp, 0f)
        assertEquals(0, h.state.presetIndex)
        assertEquals(1, h.stats.presetCount)
    }

    @Test
    fun `preset four maps to max size`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(4))
        assertEquals(20f, h.state.plate.sizeSp, 0f)
        assertEquals(4, h.state.presetIndex)
    }

    @Test
    fun `preset two keeps sixteen`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(2))
        assertEquals(16f, h.state.plate.sizeSp, 0f)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `preset negative invalid unchanged`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(-1))
        assertEquals(16f, h.state.plate.sizeSp, 0f)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PlateMark.INVALID, h.lastMark)
        assertEquals(2, h.state.presetIndex)
    }

    @Test
    fun `preset five invalid unchanged`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(5))
        assertEquals(16f, h.state.plate.sizeSp, 0f)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `nudge positive half sp grows size`() {
        val h = host()
        h.dispatch(PlateEvent.Nudge(1f))
        assertEquals(16.5f, h.state.plate.sizeSp, 0f)
        assertEquals(-1, h.state.presetIndex)
        assertTrue(h.state.dirty)
    }

    @Test
    fun `nudge at max clamps with no change and rejected`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(20f))
        h.dispatch(PlateEvent.Nudge(1f))
        assertEquals(20f, h.state.plate.sizeSp, 0f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PlateMark.REJECTED, h.lastMark)
    }

    @Test
    fun `set size below min clamps and counts clamped`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(6f))
        assertEquals(12f, h.state.plate.sizeSp, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PlateMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `set size above max clamps`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(28f))
        assertEquals(20f, h.state.plate.sizeSp, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set size marks dirty and non preset`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(17f))
        assertTrue(h.state.dirty)
        assertEquals(-1, h.state.presetIndex)
    }

    @Test
    fun `line spacing below one clamped`() {
        val h = host()
        h.dispatch(PlateEvent.SetLineSpacing(0.4f))
        assertEquals(1.0f, h.state.plate.lineSpacing, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `line spacing above two point five clamped`() {
        val h = host()
        h.dispatch(PlateEvent.SetLineSpacing(3.2f))
        assertEquals(2.5f, h.state.plate.lineSpacing, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `commit clears dirty`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(17f))
        h.dispatch(PlateEvent.Commit)
        assertFalse(h.state.dirty)
        assertEquals(1, h.stats.commitCount)
        assertEquals(PlateMark.COMMITTED, h.lastMark)
    }

    @Test
    fun `dirty non preset lands empty before commit`() {
        val h = host()
        h.dispatch(PlateEvent.Nudge(1f))
        assertEquals(PlateStage.Empty, h.stage)
        h.dispatch(PlateEvent.Commit)
        assertEquals(PlateStage.Ready, h.stage)
    }

    @Test
    fun `clamped panel degrades after commit`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(6f))
        h.dispatch(PlateEvent.Commit)
        assertEquals(PlateStage.Degraded, h.stage)
    }

    @Test
    fun `nan size fails stage`() {
        val h = host()
        h.dispatch(PlateEvent.SetSize(Float.NaN))
        assertEquals(PlateStage.Failed, h.stage)
        assertEquals("size is NaN", h.reason)
    }

    @Test
    fun `reset restores initial keeps stats`() {
        val h = host()
        h.dispatch(PlateEvent.Nudge(1f))
        h.dispatch(PlateEvent.Reset)
        assertEquals(16f, h.state.plate.sizeSp, 0f)
        assertEquals(2, h.state.presetIndex)
        assertFalse(h.state.dirty)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `行距边界含等号合法非数值行距失败`() {
        val lo = host()
        lo.dispatch(PlateEvent.SetLineSpacing(1.0f))
        assertEquals(1.0f, lo.state.plate.lineSpacing, 0f)
        assertEquals(PlateMark.PLAIN, lo.lastMark)
        val hi = host()
        hi.dispatch(PlateEvent.SetLineSpacing(2.5f))
        assertEquals(2.5f, hi.state.plate.lineSpacing, 0f)

        val nan = host()
        nan.dispatch(PlateEvent.SetLineSpacing(Float.NaN))
        assertEquals(PlateStage.Failed, nan.stage)
        assertEquals("lineSpacing is NaN", nan.reason)
    }

    @Test
    fun `综合批次预设微调提交钳制非法计数回查`() {
        val h = host()
        h.dispatch(PlateEvent.SetPreset(0))
        h.dispatch(PlateEvent.Nudge(1f))
        h.dispatch(PlateEvent.SetSize(17f))
        h.dispatch(PlateEvent.Commit)
        h.dispatch(PlateEvent.SetLineSpacing(3.0f))
        h.dispatch(PlateEvent.SetPreset(5))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.presetCount)
        assertEquals(1, s.commitCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.rejectedCount)

        h.dispatch(PlateEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `nan and infinite nudge fail stage without clamping to upper bound`() {
        val nan = host()
        nan.dispatch(PlateEvent.Nudge(Float.NaN))
        assertEquals(PlateStage.Failed, nan.stage)
        assertEquals("nudge delta is not finite", nan.reason)
        assertEquals(16f, nan.state.plate.sizeSp, 0f)

        val inf = host()
        inf.dispatch(PlateEvent.Nudge(Float.POSITIVE_INFINITY))
        assertEquals(PlateStage.Failed, inf.stage)
        assertEquals("nudge delta is not finite", inf.reason)
        assertEquals(16f, inf.state.plate.sizeSp, 0f)
    }
}
