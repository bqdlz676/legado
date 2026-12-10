package io.legado.app.core.host.creaseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折痕空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CreaseblankHostTest {

    private fun host() = CreaseblankHost()

    private fun inspect(h: CreaseblankHost, hasCrease: Boolean, strength: Int, width: Int, height: Int) {
        h.dispatch(BlankEvent.Inspect(hasCrease = hasCrease, strength = strength, width = width, height = height))
    }

    @Test
    fun `initial state empty`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE_BLANK, h.report.kind)
    }

    @Test
    fun `healthy crease reports ready with none blank key`() {
        val h = host()
        inspect(h, true, 500, 100, 100)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE_BLANK, h.report.kind)
        assertEquals("crease.blank.none", h.report.textKey)
        assertEquals("crease.advice.none", h.report.adviceKey)
        assertFalse(h.report.retryable)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `no crease reports none crease blank`() {
        val h = host()
        inspect(h, false, 0, 100, 100)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE_CREASE, h.report.kind)
        assertEquals("crease.blank.none_crease", h.report.textKey)
        assertEquals("crease.advice.add_crease", h.report.adviceKey)
        assertTrue(h.report.retryable)
        assertEquals(BlankMark.BLANK_NONE, h.lastMark)
        assertEquals(1, h.stats.blankCount)
    }

    @Test
    fun `zero strength reports zero strength blank`() {
        val h = host()
        inspect(h, true, 0, 100, 100)
        assertEquals(BlankKind.ZERO_STRENGTH, h.report.kind)
        assertEquals("crease.blank.zero", h.report.textKey)
        assertEquals("crease.advice.raise_strength", h.report.adviceKey)
        assertTrue(h.report.retryable)
        assertEquals(BlankMark.BLANK_ZERO, h.lastMark)
    }

    @Test
    fun `narrow canvas reports too small`() {
        val h = host()
        inspect(h, true, 500, 10, 100)
        assertEquals(BlankKind.TOO_SMALL, h.report.kind)
        assertEquals("crease.blank.small", h.report.textKey)
        assertEquals("crease.advice.enlarge_canvas", h.report.adviceKey)
        assertTrue(h.report.retryable)
        assertEquals(BlankMark.BLANK_SMALL, h.lastMark)
    }

    @Test
    fun `short canvas reports too small`() {
        val h = host()
        inspect(h, true, 500, 100, 10)
        assertEquals(BlankKind.TOO_SMALL, h.report.kind)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `exact minimum size stays healthy`() {
        val h = host()
        inspect(h, true, 300, 24, 24)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE_BLANK, h.report.kind)
    }

    @Test
    fun `one below minimum width reports small`() {
        val h = host()
        inspect(h, true, 300, 23, 100)
        assertEquals(BlankKind.TOO_SMALL, h.report.kind)
    }

    @Test
    fun `negative strength fails`() {
        val h = host()
        inspect(h, true, -1, 100, 100)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, true, 100, -5, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        inspect(h, true, 100, 100, -2)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `inconsistent no crease with strength degrades`() {
        val h = host()
        inspect(h, false, 100, 100, 100)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.INCONSISTENT, h.lastMark)
        assertEquals("crease.advice.recheck_input", h.report.adviceKey)
        assertTrue(h.report.retryable)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `reset clears report and restores empty`() {
        val h = host()
        inspect(h, true, 500, 100, 100)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.report.textKey)
    }

    @Test
    fun `full strength healthy still ready`() {
        val h = host()
        inspect(h, true, 1000, 64, 64)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE_BLANK, h.report.kind)
    }

    @Test
    fun `small canvas wins over no crease blank`() {
        val h = host()
        inspect(h, false, 0, 10, 10)
        assertEquals(BlankKind.TOO_SMALL, h.report.kind)
        assertEquals(BlankMark.BLANK_SMALL, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        inspect(h, true, 500, 100, 100)
        inspect(h, false, 0, 100, 100)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["blankCount"])
        assertEquals(0, snap["invalidCount"])
    }
}
