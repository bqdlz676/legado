package io.legado.app.core.host.readingscrinium

import io.legado.app.core.host.readingscrinium.ReadingscriniumEvent
import io.legado.app.core.host.readingscrinium.ReadingscriniumHost
import io.legado.app.core.host.readingscrinium.ReadingscriniumMark
import io.legado.app.core.host.readingscrinium.ReadingscriniumStage
import io.legado.app.core.host.readingscrinium.ReadingscriniumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读卷轴匣状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingscriniumHostTest {

    @Test
    fun `fresh host starts empty with zero extraction and no squeezing`() {
        val h = ReadingscriniumHost()
        assertEquals(ReadingscriniumStage.Empty, h.stage)
        assertEquals(0f, h.state.extraction, 1e-4f)
        assertFalse(h.state.squeezed)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        assertTrue(h.stage != ReadingscriniumStage.Empty)
        assertEquals(300, h.state.spec.slotWidthMm)
    }

    @Test
    fun `wide slot with few scrolls reaches high extraction without squeezing`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(600))
        h.dispatch(ReadingscriniumEvent.SetScrolls(1))
        // 600/600×0.6 + (120−1)/120×0.4 ≈ 0.6 + 0.3967；1 不大于 90。
        assertEquals(0.9967f, h.state.extraction, 1e-3f)
        assertFalse(h.state.squeezed)
        assertEquals(ReadingscriniumStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `crowded scrolls are flagged squeezed`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(100))
        // 300/600×0.6 + (120−100)/120×0.4 ≈ 0.3 + 0.06667；100 > 90 判挤压。
        assertEquals(0.36667f, h.state.extraction, 1e-3f)
        assertTrue(h.state.squeezed)
        assertEquals(1, h.stats.squeezedCount)
        assertEquals(ReadingscriniumMark.SQUEEZED, h.lastMark)
        assertEquals(ReadingscriniumStage.Degraded, h.stage)
    }

    @Test
    fun `scrolls exactly ninety do not squeeze`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(90))
        // 闸门严格大于，等号不成立。
        assertFalse(h.state.squeezed)
        // 300/600×0.6 + (120−90)/120×0.4 = 0.3 + 0.1 = 0.4。
        assertEquals(0.4f, h.state.extraction, 1e-3f)
    }

    @Test
    fun `scrolls just above gate squeeze`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(91))
        assertTrue(h.state.squeezed)
    }

    @Test
    fun `width below sixty clamps to sixty and counts clamped`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(30))
        assertEquals(60, h.state.spec.slotWidthMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingscriniumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingscriniumStage.Degraded, h.stage)
    }

    @Test
    fun `width above six hundred clamps to six hundred`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(700))
        assertEquals(600, h.state.spec.slotWidthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls below one clamp to one`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(0))
        assertEquals(1, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingscriniumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `scrolls above one twenty clamp to one twenty`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(150))
        assertEquals(120, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same width and scrolls is idempotent`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingscriniumMark.IDEMPOTENT, h.lastMark)
        // 300/600×0.6 + (120−60)/120×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.extraction, 1e-3f)
    }

    @Test
    fun `scrolls before width are rejected and stay empty`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        assertEquals(ReadingscriniumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingscriniumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(600))
        h.dispatch(ReadingscriniumEvent.SetScrolls(1))
        h.dispatch(ReadingscriniumEvent.Reset)
        assertEquals(ReadingscriniumStage.Empty, h.stage)
        assertEquals(0f, h.state.extraction, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(30))
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        assertEquals(ReadingscriniumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(30))
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingscriniumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设格宽 + 设卷轴两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        h.dispatch(ReadingscriniumEvent.SetScrolls(60))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位格宽 300、卷轴未设取 1，顺手 = 300/600×0.6 + (120−1)/120×0.4 ≈ 0.3 + 0.3967 = 0.6967；卷轴未越 90 不判挤压。
    @Test
    fun `width only blends minimum scroll part`() {
        val h = ReadingscriniumHost()
        h.dispatch(ReadingscriniumEvent.SetWidth(300))
        assertEquals(0.6967f, h.state.extraction, 1e-3f)
        assertFalse(h.state.squeezed)
    }
}
