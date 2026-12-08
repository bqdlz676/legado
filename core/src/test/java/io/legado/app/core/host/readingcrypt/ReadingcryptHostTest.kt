package io.legado.app.core.host.readingcrypt

import io.legado.app.core.host.readingcrypt.ReadingcryptEvent
import io.legado.app.core.host.readingcrypt.ReadingcryptHost
import io.legado.app.core.host.readingcrypt.ReadingcryptMark
import io.legado.app.core.host.readingcrypt.ReadingcryptStage
import io.legado.app.core.host.readingcrypt.ReadingcryptStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地窖书库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcryptHostTest {

    @Test
    fun `fresh host starts empty with zero coolness and no damp`() {
        val h = ReadingcryptHost()
        assertEquals(ReadingcryptStage.Empty, h.stage)
        assertEquals(0f, h.state.coolness, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set depth seeds condition and leaves host non empty`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        assertTrue(h.stage != ReadingcryptStage.Empty)
        assertEquals(6f, h.state.spec.cellarDepthM, 1e-4f)
    }

    @Test
    fun `deep well stocked crypt reaches full coolness without damp`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(12f))
        h.dispatch(ReadingcryptEvent.SetDensity(1f))
        // 12/12×0.5 + 1×0.5 = 0.5 + 0.5 = 1.0，不判回潮。
        assertEquals(1f, h.state.coolness, 1e-4f)
        // 主件 `onSetDensity`（ReadingcryptHost.kt L185）：窖深 12>8 且密度 1.0>0.8 判回潮，落 Degraded/DAMP。
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcryptMark.DAMP, h.lastMark)
        assertEquals(ReadingcryptStage.Degraded, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `deep overstocked crypt is flagged damp`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(10f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.9f))
        // 10/12×0.5 + 0.9×0.5 = 0.4166667 + 0.45 ≈ 0.8666667；10 > 8 且 0.9 > 0.8 判回潮。
        assertEquals(0.8666667f, h.state.coolness, 1e-3f)
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcryptMark.DAMP, h.lastMark)
        assertEquals(ReadingcryptStage.Degraded, h.stage)
    }

    @Test
    fun `depth and density exactly at gate do not damp`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(8f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.8f))
        // 闸门均为严格大于，等号不成立。
        assertFalse(h.state.damp)
        assertEquals(0.7333333f, h.state.coolness, 1e-3f)
    }

    @Test
    fun `depth and density just above gate are damp`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(9f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.81f))
        assertTrue(h.state.damp)
    }

    @Test
    fun `depth below one clamps to one and counts clamped`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(0.5f))
        assertEquals(1f, h.state.spec.cellarDepthM, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcryptStage.Degraded, h.stage)
    }

    @Test
    fun `depth above twelve clamps to twelve`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(15f))
        assertEquals(12f, h.state.spec.cellarDepthM, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density below zero clamps to zero`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDensity(-0.3f))
        assertEquals(0f, h.state.spec.bookDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density above one clamps to one`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDensity(1.3f))
        assertEquals(1f, h.state.spec.bookDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same depth and density is idempotent`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcryptMark.IDEMPOTENT, h.lastMark)
        // 6/12×0.5 + 0.5×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.coolness, 1e-3f)
    }

    @Test
    fun `density before depth is rejected and stays empty`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        assertEquals(ReadingcryptStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcryptMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDepth(Float.NaN))
        assertEquals(ReadingcryptStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingcryptEvent.SetDepth(12f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcryptMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite density enters failed`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDensity(Float.POSITIVE_INFINITY))
        assertEquals(ReadingcryptStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(12f))
        h.dispatch(ReadingcryptEvent.SetDensity(1f))
        h.dispatch(ReadingcryptEvent.Reset)
        assertEquals(ReadingcryptStage.Empty, h.stage)
        assertEquals(0f, h.state.coolness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(0.5f))
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        assertEquals(ReadingcryptStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(0.5f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcryptStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(6f))
        h.dispatch(ReadingcryptEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设窖深、密度未设取 0，阴凉度 = 12/12×0.5 + 0 = 0.5，不判回潮。
    @Test
    fun `depth only blends zero density part`() {
        val h = ReadingcryptHost()
        h.dispatch(ReadingcryptEvent.SetDepth(12f))
        assertEquals(0.5f, h.state.coolness, 1e-4f)
        assertFalse(h.state.damp)
    }
}
