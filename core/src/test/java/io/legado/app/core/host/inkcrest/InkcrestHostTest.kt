package io.legado.app.core.host.inkcrest

import io.legado.app.core.host.inkcrest.InkcrestEvent
import io.legado.app.core.host.inkcrest.InkcrestMark
import io.legado.app.core.host.inkcrest.InkcrestStage
import io.legado.app.core.host.inkcrest.InkcrestHost
import io.legado.app.core.host.inkcrest.InkcrestStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨纹冠饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcrestHostTest {

    @Test
    fun `fresh host starts empty with default three arcs`() {
        val h = InkcrestHost()
        assertEquals(InkcrestStage.Empty, h.stage)
        assertEquals(3, h.state.arcCount)
        assertFalse(h.state.wide)
    }

    @Test
    fun `positive title length lands ready with three arcs`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        assertEquals(InkcrestStage.Ready, h.stage)
        assertEquals(3, h.state.arcCount)
        assertFalse(h.state.wide)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero title length is rejected and stays empty`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(0))
        assertEquals(InkcrestStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcrestMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative title length is rejected`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(-7))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `level above four clamps to four with nine arcs`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetLevel(9))
        assertEquals(4, h.state.spec.level)
        assertEquals(9, h.state.arcCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcrestStage.Degraded, h.stage)
    }

    @Test
    fun `level below one clamps to one`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetLevel(-2))
        assertEquals(1, h.state.spec.level)
        assertEquals(3, h.state.arcCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `title length above twenty is wide and counts wide`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(21))
        assertTrue(h.state.wide)
        assertEquals(1, h.stats.wideCount)
        assertEquals(InkcrestStage.Degraded, h.stage)
    }

    @Test
    fun `title length exactly twenty stays narrow and ready`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(20))
        assertFalse(h.state.wide)
        assertEquals(0, h.stats.wideCount)
        assertEquals(InkcrestStage.Ready, h.stage)
    }

    @Test
    fun `arc count follows level times two plus one`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetLevel(3))
        assertEquals(7, h.state.arcCount)
    }

    @Test
    fun `repeated same level event is idempotent`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetLevel(2))
        val before = h.stats.successCount
        h.dispatch(InkcrestEvent.SetLevel(2))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcrestMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `repeated same title length event is idempotent`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcrestMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.Reset)
        assertEquals(InkcrestStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `setting level before title still leaves empty stage`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetLevel(3))
        assertEquals(InkcrestStage.Empty, h.stage)
        assertEquals(7, h.state.arcCount)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(21))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["wideCount"])
        val emptySnap = InkcrestStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `rejected title length does not rewrite existing title`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(10))
        h.dispatch(InkcrestEvent.SetTitleLength(-3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(10, h.state.spec.titleLength)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset clears mark and title length`() {
        val h = InkcrestHost()
        h.dispatch(InkcrestEvent.SetTitleLength(21))
        h.dispatch(InkcrestEvent.Reset)
        assertEquals(InkcrestStage.Empty, h.stage)
        assertEquals(InkcrestMark.PLAIN, h.lastMark)
        assertEquals(0, h.state.spec.titleLength)
        assertFalse(h.state.wide)
    }
}
