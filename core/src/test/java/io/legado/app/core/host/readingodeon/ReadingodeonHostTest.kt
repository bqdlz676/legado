package io.legado.app.core.host.readingodeon

import io.legado.app.core.host.readingodeon.ReadingodeonEvent
import io.legado.app.core.host.readingodeon.ReadingodeonHost
import io.legado.app.core.host.readingodeon.ReadingodeonMark
import io.legado.app.core.host.readingodeon.ReadingodeonStage
import io.legado.app.core.host.readingodeon.ReadingodeonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读音乐厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingodeonHostTest {

    @Test
    fun `fresh host starts empty with zero wrap and no reverb`() {
        val h = ReadingodeonHost()
        assertEquals(ReadingodeonStage.Empty, h.stage)
        assertEquals(0f, h.state.wrap, 1e-4f)
        assertFalse(h.state.reverberant)
    }

    @Test
    fun `set boxes seeds condition and leaves host non empty`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        assertTrue(h.stage != ReadingodeonStage.Empty)
        assertEquals(3, h.state.spec.boxTiers)
    }

    @Test
    fun `full tiers and narrow opening land ready without reverb`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(5))
        h.dispatch(ReadingodeonEvent.SetProscenium(4))
        // 5/5×0.5 + (30-4)/26×0.5 = 0.5 + 0.5 = 1.0；开口 4 不判混响。
        assertEquals(1.0f, h.state.wrap, 1e-4f)
        assertFalse(h.state.reverberant)
        assertEquals(ReadingodeonStage.Ready, h.stage)
    }

    @Test
    fun `wrap blends tier and width parts`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        // 3/5×0.5 + (30-17)/26×0.5 = 0.3 + 0.25 = 0.55。
        assertEquals(0.55f, h.state.wrap, 1e-4f)
    }

    @Test
    fun `tiers below one clamp to one and count clamped`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(0))
        assertEquals(1, h.state.spec.boxTiers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingodeonMark.CLAMPED, h.lastMark)
        assertEquals(ReadingodeonStage.Degraded, h.stage)
    }

    @Test
    fun `tiers above five clamp to five`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(9))
        assertEquals(5, h.state.spec.boxTiers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below four clamps to four`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(2))
        assertEquals(4, h.state.spec.prosceniumWidthM)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingodeonMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `width above thirty clamps to thirty`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(40))
        assertEquals(30, h.state.spec.prosceniumWidthM)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wide opening is flagged reverberant`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(19))
        // 开口 19 > 18，判混响；0.3 + 11/26×0.5 ≈ 0.5115。
        assertTrue(h.state.reverberant)
        assertEquals(0.5115f, h.state.wrap, 1e-3f)
        assertEquals(1, h.stats.reverberantCount)
        assertEquals(ReadingodeonMark.REVERBERANT, h.lastMark)
        assertEquals(ReadingodeonStage.Degraded, h.stage)
    }

    @Test
    fun `width eighteen does not reverberate`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(18))
        // 开口 18 不满足 > 18，不判混响。
        assertFalse(h.state.reverberant)
        assertEquals(0, h.stats.reverberantCount)
    }

    @Test
    fun `repeating same boxes and width is idempotent`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingodeonMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.55f, h.state.wrap, 1e-4f)
    }

    @Test
    fun `proscenium before boxes is rejected and stays empty`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        assertEquals(ReadingodeonStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingodeonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `inclusive bounds do not count clamped`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(5))
        h.dispatch(ReadingodeonEvent.SetProscenium(30))
        assertEquals(0, h.stats.clampedCount)
        // 台口宽 30 > 18 触发 reverberant 置 degraded（ReadingodeonHost.kt L138/L141），非 Ready。
        assertEquals(ReadingodeonStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        h.dispatch(ReadingodeonEvent.Reset)
        assertEquals(ReadingodeonStage.Empty, h.stage)
        assertEquals(0f, h.state.wrap, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(9))
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        assertEquals(ReadingodeonStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(19))
        h.dispatch(ReadingodeonEvent.SetProscenium(19))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["reverberantCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingodeonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设包厢 + 设开口宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(17))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设包厢下限 1、开口宽未设取 4，包裹 = 1/5×0.5 + (30-4)/26×0.5 = 0.6，不混响。
    @Test
    fun `tiers only blends minimum width part`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(1))
        assertEquals(0.6f, h.state.wrap, 1e-4f)
        assertFalse(h.state.reverberant)
    }

    // 混响状态延续到包厢事件时，包厢事件只回读标记，不二次累计混响计数。
    @Test
    fun `remaining reverberant on boxes event does not increment count again`() {
        val h = ReadingodeonHost()
        h.dispatch(ReadingodeonEvent.SetBoxes(3))
        h.dispatch(ReadingodeonEvent.SetProscenium(19))
        assertTrue(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
        h.dispatch(ReadingodeonEvent.SetBoxes(4))
        assertTrue(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
    }
}
