package io.legado.app.core.host.inkblueverditer

import io.legado.app.core.host.inkblueverditer.InkblueverditerEvent
import io.legado.app.core.host.inkblueverditer.InkblueverditerHost
import io.legado.app.core.host.inkblueverditer.InkblueverditerMark
import io.legado.app.core.host.inkblueverditer.InkblueverditerStage
import io.legado.app.core.host.inkblueverditer.InkblueverditerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铜绿蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkblueverditerHostTest {

    private fun host() = InkblueverditerHost()

    private fun copper(h: InkblueverditerHost, n: Int) {
        h.dispatch(InkblueverditerEvent.SetCopper(n))
    }

    private fun chalk(h: InkblueverditerHost, v: Float) {
        h.dispatch(InkblueverditerEvent.SetChalk(v))
    }

    @Test
    fun `initial host empty with zero hue and not chalky`() {
        val h = host()
        assertEquals(InkblueverditerStage.Empty, h.stage)
        assertEquals(0f, h.state.hue, 1e-6f)
        assertFalse(h.state.chalky)
        assertEquals(0, h.state.spec.copperParts)
        assertEquals(0f, h.state.spec.chalkRatio, 1e-6f)
    }

    @Test
    fun `set copper lands ready with plain mark`() {
        val h = host()
        copper(h, 6)
        assertEquals(InkblueverditerStage.Ready, h.stage)
        assertEquals(InkblueverditerMark.PLAIN, h.lastMark)
        assertEquals(6, h.state.spec.copperParts)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `full copper no chalk reaches full hue`() {
        val h = host()
        copper(h, 12)
        chalk(h, 0f)
        assertEquals(1f, h.state.hue, 1e-6f)
        assertFalse(h.state.chalky)
        assertEquals(InkblueverditerStage.Ready, h.stage)
    }

    @Test
    fun `zero copper full chalk computes zero hue`() {
        val h = host()
        copper(h, 0)
        chalk(h, 1f)
        assertEquals(0f, h.state.hue, 1e-6f)
    }

    @Test
    fun `mid copper half chalk computes half hue`() {
        val h = host()
        copper(h, 6)
        chalk(h, 0.5f)
        assertEquals(0.5f, h.state.hue, 1e-6f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `copper below zero and above twelve both clamp`() {
        val h = host()
        copper(h, -2)
        assertEquals(0, h.state.spec.copperParts)
        copper(h, 15)
        assertEquals(12, h.state.spec.copperParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkblueverditerMark.CLAMPED, h.lastMark)
        assertEquals(InkblueverditerStage.Degraded, h.stage)
    }

    @Test
    fun `chalk below zero and above one both clamp`() {
        val h = host()
        copper(h, 6)
        chalk(h, -0.4f)
        assertEquals(0f, h.state.spec.chalkRatio, 1e-6f)
        chalk(h, 1.6f)
        assertEquals(1f, h.state.spec.chalkRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy chalk marks chalky and counts`() {
        val h = host()
        copper(h, 6)
        chalk(h, 0.8f)
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
        assertEquals(InkblueverditerMark.CHALKY, h.lastMark)
        assertEquals(InkblueverditerStage.Degraded, h.stage)
    }

    @Test
    fun `chalk at seventy stays not chalky`() {
        val h = host()
        copper(h, 6)
        chalk(h, 0.7f)
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
        assertEquals(InkblueverditerStage.Ready, h.stage)
    }

    @Test
    fun `chalk before copper rejected stays empty`() {
        val h = host()
        chalk(h, 0.5f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblueverditerMark.REJECTED, h.lastMark)
        assertEquals(InkblueverditerStage.Empty, h.stage)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat same copper is idempotent`() {
        val h = host()
        copper(h, 6)
        val before = h.state.hue
        copper(h, 6)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkblueverditerMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.hue, 1e-6f)
        assertEquals(6, h.state.spec.copperParts)
    }

    @Test
    fun `repeat same chalk is idempotent`() {
        val h = host()
        copper(h, 6)
        chalk(h, 0.5f)
        chalk(h, 0.5f)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.chalkRatio, 1e-6f)
    }

    @Test
    fun `nan chalk fails invalid`() {
        val h = host()
        chalk(h, Float.NaN)
        assertEquals(InkblueverditerStage.Failed, h.stage)
        assertEquals(InkblueverditerMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite chalk fails invalid`() {
        val h = host()
        copper(h, 6)
        chalk(h, Float.POSITIVE_INFINITY)
        assertEquals(InkblueverditerStage.Failed, h.stage)
        assertEquals(InkblueverditerMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = host()
        chalk(h, Float.NaN)
        copper(h, 6)
        assertEquals(InkblueverditerStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblueverditerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns empty keeps totals and snapshot baseline zero`() {
        val h = host()
        copper(h, 15)
        chalk(h, 1.6f)
        h.dispatch(InkblueverditerEvent.Reset)
        assertEquals(InkblueverditerStage.Empty, h.stage)
        assertFalse(h.state.chalky)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
        val snap = h.stats.snapshot()
        // Reset 只清面孔状态，不清累计统计（Host.kt:161-170）；chalkyCount 累计保留=1
        assertEquals(1, snap["chalkyCount"])
        val emptySnap = InkblueverditerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names chalk field`() {
        val h = host()
        chalk(h, Float.NaN)
        assertTrue(h.reason!!.contains("粉笔"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        copper(h, 6)
        chalk(h, Float.POSITIVE_INFINITY)
        h.dispatch(InkblueverditerEvent.Reset)
        assertEquals(InkblueverditerStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkblueverditerMark.PLAIN, h.lastMark)
    }
}
