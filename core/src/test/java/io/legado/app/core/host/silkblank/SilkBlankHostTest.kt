package io.legado.app.core.host.silkblank

import io.legado.app.core.host.silkblank.BlankKind
import io.legado.app.core.host.silkblank.BlankQuery
import io.legado.app.core.host.silkblank.SilkBlankEvent
import io.legado.app.core.host.silkblank.SilkBlankHost
import io.legado.app.core.host.silkblank.SilkBlankStage
import io.legado.app.core.host.silkblank.SilkBlankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态稽查状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilkBlankHostTest {

    private fun inspect(width: Int, density: Int, length: Int, nowMs: Long = 1000L): SilkBlankHost {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(width, density, length), nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with none kind`() {
        val h = SilkBlankHost()
        assertEquals(SilkBlankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
    }

    @Test
    fun `valid query lands ready with empty copy keys`() {
        val h = inspect(width = 12, density = 80, length = 6)
        assertEquals(SilkBlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero width hits zero width blank with copy key`() {
        val h = inspect(width = 0, density = 80, length = 6)
        assertEquals(SilkBlankStage.Empty, h.stage)
        assertEquals(BlankKind.ZERO_WIDTH, h.state.kind)
        assertEquals("silk.blank.zero_width", h.state.copyKey)
        assertEquals("silk.advice.recheck_width", h.state.advice)
    }

    @Test
    fun `zero density hits zero density blank with copy key`() {
        val h = inspect(width = 12, density = 0, length = 6)
        assertEquals(SilkBlankStage.Empty, h.stage)
        assertEquals(BlankKind.ZERO_DENSITY, h.state.kind)
        assertEquals("silk.blank.zero_density", h.state.copyKey)
        assertEquals("silk.advice.recheck_density", h.state.advice)
    }

    @Test
    fun `zero length hits illegal length blank with copy key`() {
        val h = inspect(width = 12, density = 80, length = 0)
        assertEquals(SilkBlankStage.Empty, h.stage)
        assertEquals(BlankKind.ILLEGAL_LENGTH, h.state.kind)
        assertEquals("silk.blank.illegal_length", h.state.copyKey)
        assertEquals("silk.advice.recheck_length", h.state.advice)
    }

    @Test
    fun `negative length fails with reason`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 80, -1), 1000L))
        assertEquals(SilkBlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails with reason`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(-2, 80, 6), 1000L))
        assertEquals(SilkBlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative density fails with reason`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, -5, 6), 1000L))
        assertEquals(SilkBlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `width zero takes priority over density zero`() {
        val h = inspect(width = 0, density = 0, length = 6)
        assertEquals(BlankKind.ZERO_WIDTH, h.state.kind)
        assertEquals("silk.blank.zero_width", h.state.copyKey)
    }

    @Test
    fun `further events are rejected after failed`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(-2, 80, 6), 1000L))
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 80, 6), 2000L))
        assertEquals(SilkBlankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `clear returns empty and keeps cumulative stats`() {
        val h = inspect(width = 0, density = 80, length = 6)
        h.dispatch(SilkBlankEvent.Clear(3000L))
        assertEquals(SilkBlankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `negative clear timestamp is rejected and does not reset`() {
        val h = inspect(width = 12, density = 80, length = 6)
        val before = h.state
        h.dispatch(SilkBlankEvent.Clear(-1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(before.kind, h.state.kind)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero width count accumulates`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(0, 80, 6), 1000L))
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(0, 80, 6), 2000L))
        assertEquals(2, h.stats.zeroWidthCount)
    }

    @Test
    fun `zero density count accumulates`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 0, 6), 1000L))
        assertEquals(1, h.stats.zeroDensityCount)
    }

    @Test
    fun `illegal length count accumulates`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 80, 0), 1000L))
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 80, -3), 2000L))
        assertEquals(1, h.stats.illegalLengthCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `last event ms is carried from input`() {
        val h = SilkBlankHost()
        h.dispatch(SilkBlankEvent.Inspect(BlankQuery(12, 80, 6), 33L))
        assertEquals(33L, h.stats.lastEventMs)
        h.dispatch(SilkBlankEvent.Clear(59L))
        assertEquals(59L, h.stats.lastEventMs)
    }

    @Test
    fun `state echoes raw query values back`() {
        val h = inspect(width = 12, density = 80, length = 6)
        assertEquals(12, h.state.width)
        assertEquals(80, h.state.density)
        assertEquals(6, h.state.length)
    }

    @Test
    fun `stats snapshot and empty baseline`() {
        val h = inspect(width = 0, density = 80, length = 6)
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["zeroWidthCount"])
        assertEquals(1L, snap["successCount"])
        val emptySnap = SilkBlankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
