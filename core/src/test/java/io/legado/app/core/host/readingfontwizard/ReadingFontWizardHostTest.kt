package io.legado.app.core.host.readingfontwizard

import io.legado.app.core.host.readingfontwizard.ReadingFontWizardEvent
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardHost
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardMark
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardStage
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardStats
import io.legado.app.core.host.readingfontwizard.WizardStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体向导状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingFontWizardHostTest {

    private fun hostWithFamily(): ReadingFontWizardHost {
        val h = ReadingFontWizardHost()
        h.dispatch(ReadingFontWizardEvent.PickFamily("Song"))
        return h
    }

    private fun hostAtConfirm(): ReadingFontWizardHost {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickSize(16f))
        h.dispatch(ReadingFontWizardEvent.PickWeight(600))
        return h
    }

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingFontWizardHost()
        assertEquals(ReadingFontWizardStage.Empty, h.stage)
        assertEquals(WizardStep.PICK_FAMILY, h.state.step)
        assertNull(h.state.family)
        assertFalse(h.state.confirmed)
    }

    @Test
    fun `pick family advances to pick size`() {
        val h = hostWithFamily()
        assertEquals(WizardStep.PICK_SIZE, h.state.step)
        assertEquals("Song", h.state.family)
        assertEquals(ReadingFontWizardStage.Ready, h.stage)
    }

    @Test
    fun `pick size before family is rejected as jump`() {
        val h = ReadingFontWizardHost()
        h.dispatch(ReadingFontWizardEvent.PickSize(16f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingFontWizardMark.REJECTED, h.lastMark)
        assertEquals(WizardStep.PICK_FAMILY, h.state.step)
        assertNull(h.state.family)
    }

    @Test
    fun `pick weight out of order is rejected`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickWeight(500))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WizardStep.PICK_SIZE, h.state.step)
    }

    @Test
    fun `size below ten clamps to ten`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickSize(4f))
        assertEquals(10f, h.state.sizeSp, 1e-6f)
        assertEquals(WizardStep.PICK_WEIGHT, h.state.step)
    }

    @Test
    fun `size above thirty two clamps to thirty two`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickSize(40f))
        assertEquals(32f, h.state.sizeSp, 1e-6f)
    }

    @Test
    fun `valid weight is accepted`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickSize(16f))
        h.dispatch(ReadingFontWizardEvent.PickWeight(600))
        assertEquals(600, h.state.weight)
        assertEquals(WizardStep.CONFIRM, h.state.step)
    }

    @Test
    fun `invalid weight falls back to four hundred and counts invalid`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.PickSize(16f))
        h.dispatch(ReadingFontWizardEvent.PickWeight(250))
        assertEquals(400, h.state.weight)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ReadingFontWizardMark.INVALID, h.lastMark)
        assertEquals(ReadingFontWizardStage.Degraded, h.stage)
    }

    @Test
    fun `back from pick size returns to pick family`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.Back)
        assertEquals(WizardStep.PICK_FAMILY, h.state.step)
    }

    @Test
    fun `back from confirm returns to pick weight and clears confirmed`() {
        val h = hostAtConfirm()
        h.dispatch(ReadingFontWizardEvent.Confirm)
        assertTrue(h.state.confirmed)
        h.dispatch(ReadingFontWizardEvent.Back)
        assertEquals(WizardStep.PICK_WEIGHT, h.state.step)
        assertFalse(h.state.confirmed)
    }

    @Test
    fun `confirm before confirm step is rejected`() {
        val h = hostWithFamily()
        h.dispatch(ReadingFontWizardEvent.Confirm)
        assertEquals(1, h.stats.rejectedCount)
        assertFalse(h.state.confirmed)
    }

    @Test
    fun `confirm at confirm step sets confirmed`() {
        val h = hostAtConfirm()
        h.dispatch(ReadingFontWizardEvent.Confirm)
        assertTrue(h.state.confirmed)
        assertEquals(ReadingFontWizardMark.CONFIRMED, h.lastMark)
    }

    @Test
    fun `repick family keeps size and weight and counts kept`() {
        val h = hostAtConfirm()
        h.dispatch(ReadingFontWizardEvent.PickFamily("Hei"))
        assertEquals(16f, h.state.sizeSp, 1e-6f)
        assertEquals(600, h.state.weight)
        assertEquals(1, h.stats.keptCount)
        assertEquals(ReadingFontWizardMark.KEPT, h.lastMark)
        assertEquals(ReadingFontWizardStage.Degraded, h.stage)
    }

    @Test
    fun `back at pick family is rejected`() {
        val h = ReadingFontWizardHost()
        h.dispatch(ReadingFontWizardEvent.Back)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WizardStep.PICK_FAMILY, h.state.step)
    }

    @Test
    fun `reset returns to initial snapshot`() {
        val h = hostAtConfirm()
        h.dispatch(ReadingFontWizardEvent.Reset)
        assertEquals(WizardStep.PICK_FAMILY, h.state.step)
        assertNull(h.state.family)
        assertEquals(16f, h.state.sizeSp, 1e-6f)
        assertEquals(400, h.state.weight)
        assertFalse(h.state.confirmed)
        assertEquals(ReadingFontWizardStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys and empty companion is all zero`() {
        val h = hostAtConfirm()
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        val empty = ReadingFontWizardStats.Empty.snapshot()
        assertEquals(0, empty["eventTotal"])
        assertEquals(0, empty["rejectedCount"])
        assertEquals(0, empty["invalidCount"])
        assertEquals(0, empty["keptCount"])
    }

    // 主路径：选家族 + 选字号 + 选字重三条事件，eventTotal=3。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingFontWizardHost()
        h.dispatch(ReadingFontWizardEvent.PickFamily("Song"))
        h.dispatch(ReadingFontWizardEvent.PickSize(16f))
        h.dispatch(ReadingFontWizardEvent.PickWeight(600))
        assertEquals(3, h.stats.eventTotal)
    }

    // 边界：空白家族被拒，快照保持未开始。
    @Test
    fun `blank family is rejected and stays empty`() {
        val h = ReadingFontWizardHost()
        h.dispatch(ReadingFontWizardEvent.PickFamily("   "))
        assertEquals(1, h.stats.rejectedCount)
        assertNull(h.state.family)
        assertEquals(ReadingFontWizardStage.Empty, h.stage)
    }

    // 边界：NaN / +Inf / -Inf 字号一律拒绝，步骤与字号快照保持不变。
    @Test
    fun `non finite size is rejected and keeps default snapshot`() {
        val h = hostWithFamily()
        val nonFiniteSizes = listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (size in nonFiniteSizes) {
            h.dispatch(ReadingFontWizardEvent.PickSize(size))
        }
        assertEquals(3, h.stats.rejectedCount)
        assertEquals(ReadingFontWizardMark.REJECTED, h.lastMark)
        assertEquals(WizardStep.PICK_SIZE, h.state.step)
        assertEquals(16f, h.state.sizeSp, 1e-6f)
        assertEquals("Song", h.state.family)
    }
}
