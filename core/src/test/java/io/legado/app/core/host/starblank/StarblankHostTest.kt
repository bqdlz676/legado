package io.legado.app.core.host.starblank

import io.legado.app.core.host.starblank.BlankKind
import io.legado.app.core.host.starblank.StarblankEvent
import io.legado.app.core.host.starblank.StarblankHost
import io.legado.app.core.host.starblank.StarblankMark
import io.legado.app.core.host.starblank.StarblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StarblankHostTest {

    @Test
    fun `fresh host starts empty with none record`() {
        val h = StarblankHost()
        assertEquals(StarblankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.record.kind)
        assertEquals("", h.state.record.messageKey)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(StarblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero spikes lands on zero spikes blank`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 0, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarblankStage.Empty, h.stage)
        assertEquals(BlankKind.ZERO_SPIKES, h.state.record.kind)
        assertEquals("star.blank.zero_spikes", h.state.record.messageKey)
        assertEquals("请补入角数（不小于 3）", h.state.record.suggestion)
        assertEquals(1, h.stats.emptyTotal)
    }

    @Test
    fun `zero radius lands on illegal radius blank`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 0, penWidth = 10, nowMs = 1000L))
        assertEquals(BlankKind.ILLEGAL_RADIUS, h.state.record.kind)
        assertEquals("star.blank.illegal_radius", h.state.record.messageKey)
        assertEquals("半径须为正整数", h.state.record.suggestion)
    }

    @Test
    fun `negative radius lands on illegal radius blank`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = -5, penWidth = 10, nowMs = 1000L))
        assertEquals(BlankKind.ILLEGAL_RADIUS, h.state.record.kind)
        assertEquals("star.blank.illegal_radius", h.state.record.messageKey)
    }

    @Test
    fun `zero pen lands on zero pen blank`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 100, penWidth = 0, nowMs = 1000L))
        assertEquals(BlankKind.ZERO_PEN, h.state.record.kind)
        assertEquals("star.blank.zero_pen", h.state.record.messageKey)
        assertEquals("请设定非零笔宽", h.state.record.suggestion)
    }

    @Test
    fun `zero spikes wins over illegal radius`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 0, radius = 0, penWidth = 0, nowMs = 1000L))
        assertEquals(BlankKind.ZERO_SPIKES, h.state.record.kind)
        assertEquals("star.blank.zero_spikes", h.state.record.messageKey)
    }

    @Test
    fun `illegal radius wins over zero pen`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 0, penWidth = 0, nowMs = 1000L))
        assertEquals(BlankKind.ILLEGAL_RADIUS, h.state.record.kind)
        assertEquals("star.blank.illegal_radius", h.state.record.messageKey)
    }

    @Test
    fun `valid combo reaches ready with none record`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarblankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.record.kind)
        assertEquals("", h.state.record.messageKey)
        assertEquals(1, h.stats.readyTotal)
    }

    @Test
    fun `valid combo preserves raw inputs in record`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 12, radius = 160, penWidth = 16, nowMs = 1000L))
        assertEquals(12, h.state.record.spikes)
        assertEquals(160, h.state.record.radius)
        assertEquals(16, h.state.record.penWidth)
    }

    @Test
    fun `spikes above max clamps and degrades`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 40, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative spikes fail host`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = -1, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative pen fail host`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 100, penWidth = -1, nowMs = 1000L))
        assertEquals(StarblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `identical repeat event is idempotent`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 6, radius = 120, penWidth = 12, nowMs = 1000L))
        h.dispatch(StarblankEvent.Inspect(spikes = 6, radius = 120, penWidth = 12, nowMs = 1200L))
        assertEquals(StarblankMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `empty total accumulates across two blanks`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 0, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 0, penWidth = 10, nowMs = 1200L))
        assertEquals(2, h.stats.emptyTotal)
        assertEquals(0, h.stats.readyTotal)
    }

    @Test
    fun `failed host rejects later inspects`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = -1, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarblankEvent.Inspect(spikes = 8, radius = 100, penWidth = 10, nowMs = 1200L))
        assertEquals(StarblankStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty and clears record`() {
        val h = StarblankHost()
        h.dispatch(StarblankEvent.Inspect(spikes = 0, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarblankEvent.Reset)
        assertEquals(StarblankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.record.kind)
        assertEquals(0, h.state.record.spikes)
    }
}
