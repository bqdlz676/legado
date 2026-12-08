package io.legado.app.core.host.shelftriglyph

import io.legado.app.core.host.shelftriglyph.ShelftriglyphEvent
import io.legado.app.core.host.shelftriglyph.ShelftriglyphHost
import io.legado.app.core.host.shelftriglyph.ShelftriglyphMark
import io.legado.app.core.host.shelftriglyph.ShelftriglyphStage
import io.legado.app.core.host.shelftriglyph.ShelftriglyphStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三陇板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftriglyphHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm`() {
        val h = ShelftriglyphHost()
        assertEquals(ShelftriglyphStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 0.0001f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `moderate grooves and depth lands ready with computed rhythm`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        assertEquals(ShelftriglyphStage.Ready, h.stage)
        assertEquals(0.6f, h.state.rhythm, 0.0001f)
        assertFalse(h.state.cracked)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `grooves above nine clamps to max`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(12))
        assertEquals(9, h.state.spec.grooveCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftriglyphStage.Degraded, h.stage)
    }

    @Test
    fun `grooves below one clamps to min`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(0))
        assertEquals(1, h.state.spec.grooveCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above sixteen clamps to max`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(20f))
        assertEquals(16f, h.state.spec.grooveDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.cracked)
        assertEquals(ShelftriglyphMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `depth below one clamps to min`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(0.5f))
        assertEquals(1f, h.state.spec.grooveDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `deep groove marks cracked`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(13f))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelftriglyphMark.CRACKED, h.lastMark)
        assertEquals(ShelftriglyphStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly twelve is not cracked`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(12f))
        assertFalse(h.state.cracked)
        assertEquals(0, h.stats.crackedCount)
    }

    @Test
    fun `repeated groove event is idempotent`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelftriglyphMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        val before = h.stats.successCount
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelftriglyphMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        h.dispatch(ShelftriglyphEvent.Reset)
        assertEquals(ShelftriglyphStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(12))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelftriglyphStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `depth event before grooves is rejected`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        assertEquals(ShelftriglyphStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftriglyphMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth lands failed and later rejected`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(Float.NaN))
        assertEquals(ShelftriglyphStage.Failed, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        h.dispatch(ShelftriglyphEvent.SetDepth(8f))
        assertEquals(ShelftriglyphStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full range reaches unit rhythm with cracked`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(9))
        h.dispatch(ShelftriglyphEvent.SetDepth(16f))
        assertEquals(1f, h.state.rhythm, 0.0001f)
        assertTrue(h.state.cracked)
    }

    @Test
    fun `lower bound keeps minimal rhythm and no crack`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(1))
        h.dispatch(ShelftriglyphEvent.SetDepth(1f))
        assertEquals(0.09166f, h.state.rhythm, 0.0001f)
        assertFalse(h.state.cracked)
        assertEquals(ShelftriglyphStage.Ready, h.stage)
    }

    // 主路径：陇槽数等于下限 1 不钳制，回读槽数，不计 clamped。
    @Test
    fun `grooves equal lower bound clamps neither`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(1))
        assertEquals(1, h.state.spec.grooveCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：槽深等于上限 16mm 不钳制，回读槽深，不计 clamped（开裂标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelftriglyphHost()
        h.dispatch(ShelftriglyphEvent.SetGrooves(6))
        h.dispatch(ShelftriglyphEvent.SetDepth(16f))
        assertEquals(16f, h.state.spec.grooveDepthMm, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }
}
