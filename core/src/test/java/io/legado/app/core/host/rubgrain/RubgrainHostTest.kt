package io.legado.app.core.host.rubgrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubgrain 墨色浓淡纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubgrainHostTest {

    @Test
    fun `balanced density keeps pressure as suggestion`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(500, 500, 1000L))
        assertEquals(RubgrainStage.Ready, h.stage)
        assertEquals(GrainKind.Balanced, h.state.kind)
        assertEquals(250, h.state.density)
        assertEquals(false, h.state.tooHeavy)
        assertEquals(500, h.state.suggestedPressure)
    }

    @Test
    fun `full force yields heavy density and trimmed suggestion`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 1000, 1000L))
        assertEquals(RubgrainStage.Degraded, h.stage)
        assertEquals(GrainKind.Heavy, h.state.kind)
        assertEquals(1000, h.state.density)
        assertEquals(true, h.state.tooHeavy)
        assertEquals(700, h.state.suggestedPressure)
    }

    @Test
    fun `density exactly eight fifty is not heavy`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 850, 1000L))
        assertEquals(RubgrainStage.Ready, h.stage)
        assertEquals(850, h.state.density)
        assertEquals(false, h.state.tooHeavy)
        assertEquals(850, h.state.suggestedPressure)
    }

    @Test
    fun `density eight fifty one is heavy`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 851, 1000L))
        assertEquals(RubgrainStage.Degraded, h.stage)
        assertEquals(851, h.state.density)
        assertEquals(true, h.state.tooHeavy)
    }

    @Test
    fun `zero grain yields flat empty`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(0, 500, 1000L))
        assertEquals(RubgrainStage.Empty, h.stage)
        assertEquals(GrainKind.Flat, h.state.kind)
        assertEquals("grain.empty.flat", h.state.messageKey)
        assertEquals(0, h.state.density)
    }

    @Test
    fun `grain over upper bound fails`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1001, 500, 1000L))
        assertEquals(RubgrainStage.Failed, h.stage)
        assertEquals(GrainMark.FAILED, h.lastMark)
    }

    @Test
    fun `negative grain fails`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(-1, 500, 1000L))
        assertEquals(RubgrainStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `pressure over upper bound fails`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(500, 1001, 1000L))
        assertEquals(RubgrainStage.Failed, h.stage)
    }

    @Test
    fun `negative pressure fails`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(500, -1, 1000L))
        assertEquals(RubgrainStage.Failed, h.stage)
    }

    @Test
    fun `zero pressure leaves ready with zero density`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(500, 0, 1000L))
        assertEquals(RubgrainStage.Ready, h.stage)
        assertEquals(0, h.state.density)
        assertEquals(0, h.state.suggestedPressure)
    }

    @Test
    fun `heavy case recomputes trimmed pressure`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 900, 1000L))
        assertEquals(900, h.state.density)
        assertEquals(true, h.state.tooHeavy)
        assertEquals(700, h.state.suggestedPressure)
    }

    @Test
    fun `heavy suggestion concrete`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 1000, 1000L))
        assertTrue(h.state.suggestion.startsWith("墨色过浓"))
    }

    @Test
    fun `flat suggestion concrete`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(0, 500, 1000L))
        assertTrue(h.state.suggestion.startsWith("纸面平坦"))
    }

    @Test
    fun `reset returns to ready zeros`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 1000, 1000L))
        h.dispatch(RubgrainEvent.Reset)
        assertEquals(RubgrainStage.Ready, h.stage)
        assertEquals(GrainKind.Balanced, h.state.kind)
        assertEquals(0L, h.state.nowMs)
        assertEquals(0, h.state.density)
    }

    @Test
    fun `degraded stat increments and snapshot baseline zeros`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(1000, 1000, 1000L))
        assertEquals(1, h.stats.degradedCount)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue(RubgrainStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(-1, 500, 1000L))
        h.dispatch(RubgrainEvent.Assess(500, 500, 2000L))
        assertEquals(RubgrainStage.Failed, h.stage)
        assertEquals(GrainMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `mid density computed exactly`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(400, 600, 1000L))
        assertEquals(240, h.state.density)
        assertEquals(RubgrainStage.Ready, h.stage)
    }

    @Test
    fun `non heavy keeps original pressure`() {
        val h = RubgrainHost()
        h.dispatch(RubgrainEvent.Assess(600, 400, 1000L))
        assertEquals(240, h.state.density)
        assertEquals(400, h.state.suggestedPressure)
        assertEquals(false, h.state.tooHeavy)
    }
}
