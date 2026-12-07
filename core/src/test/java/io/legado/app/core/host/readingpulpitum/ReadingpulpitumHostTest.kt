package io.legado.app.core.host.readingpulpitum

import io.legado.app.core.host.readingpulpitum.ReadingpulpitumEvent
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumHost
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumMark
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumStage
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读经台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpulpitumHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and not slipping`() {
        val h = ReadingpulpitumHost()
        assertEquals(ReadingpulpitumStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-6f)
        assertFalse(h.state.slipping)
    }

    @Test
    fun `set slope lands ready with configured slope`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(15))
        assertEquals(ReadingpulpitumStage.Ready, h.stage)
        assertEquals(15, h.state.spec.slopeDeg)
    }

    @Test
    fun `level slope and ten brackets computes full comfort`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(0))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(10))
        assertEquals(1f, h.state.comfort, 1e-6f)
        assertEquals(ReadingpulpitumStage.Ready, h.stage)
    }

    @Test
    fun `forty five degrees and ten brackets yields point four five comfort`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(45))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(10))
        assertEquals(0.45f, h.state.comfort, 1e-6f)
    }

    @Test
    fun `slope below zero and above forty five both clamp`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(-5))
        assertEquals(0, h.state.spec.slopeDeg)
        h.dispatch(ReadingpulpitumEvent.SetSlope(60))
        assertEquals(45, h.state.spec.slopeDeg)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `brackets below one and above ten both clamp`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(15))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(0))
        assertEquals(1, h.state.spec.bracketCount)
        h.dispatch(ReadingpulpitumEvent.SetBrackets(12))
        assertEquals(10, h.state.spec.bracketCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `steep slope marks slipping and counts`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(40))
        assertTrue(h.state.slipping)
        assertEquals(1, h.stats.slippingCount)
        assertEquals(ReadingpulpitumStage.Degraded, h.stage)
        assertEquals(ReadingpulpitumMark.SLIPPING, h.lastMark)
    }

    @Test
    fun `slope at thirty five stays not slipping`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(35))
        assertFalse(h.state.slipping)
        assertEquals(0, h.stats.slippingCount)
    }

    @Test
    fun `repeated same slope is idempotent and state unchanged`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(15))
        val before = h.state.comfort
        h.dispatch(ReadingpulpitumEvent.SetSlope(15))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingpulpitumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.comfort, 1e-6f)
        assertEquals(15, h.state.spec.slopeDeg)
    }

    @Test
    fun `repeated same brackets is idempotent`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(15))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(6))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(6, h.state.spec.bracketCount)
    }

    @Test
    fun `brackets first does not leave empty stage`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetBrackets(5))
        assertEquals(ReadingpulpitumStage.Empty, h.stage)
        assertEquals(5, h.state.spec.bracketCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(60))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(0))
        h.dispatch(ReadingpulpitumEvent.Reset)
        assertEquals(ReadingpulpitumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.slopeDeg)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(60))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingpulpitumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec records both configured fields`() {
        val h = ReadingpulpitumHost()
        h.dispatch(ReadingpulpitumEvent.SetSlope(20))
        h.dispatch(ReadingpulpitumEvent.SetBrackets(8))
        assertEquals(20, h.state.spec.slopeDeg)
        assertEquals(8, h.state.spec.bracketCount)
    }
}
