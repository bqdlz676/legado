package io.legado.app.core.host.transblankz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻译空态单测：逐条对照派单判据，断言均为具体值——改坏归类与文案键口径即变红。
 */
class TransblankzHostTest {

    private fun host() = TransblankzHost()

    @Test
    fun `normal scene lands ready with no blank`() {
        val h = host()
        val r = h.inspect("原文段落", "译文段落", emptyList(), 2, 1000L)
        assertEquals(BlankKind.NONE, r.report.kind)
        assertEquals(BlankMark.OK, r.mark)
        assertEquals("", r.report.copyKey)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `blank source maps source empty copy key`() {
        val h = host()
        val r = h.inspect("   ", "译文段落", emptyList(), 2, 1000L)
        assertEquals(BlankKind.SOURCE_EMPTY, r.report.kind)
        assertEquals(BlankMark.SOURCE, r.mark)
        assertEquals("translate.blank.source", r.report.copyKey)
        assertTrue(r.report.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `blank target maps target empty copy key`() {
        val h = host()
        val r = h.inspect("原文段落", "", emptyList(), 2, 1000L)
        assertEquals(BlankKind.TARGET_EMPTY, r.report.kind)
        assertEquals(BlankMark.TARGET, r.mark)
        assertEquals("translate.blank.target", r.report.copyKey)
        assertTrue(r.report.suggestion.isNotEmpty())
    }

    @Test
    fun `all engines failed maps engine copy key`() {
        val h = host()
        val r = h.inspect("原文段落", "译文段落", listOf("alpha", "beta"), 2, 1000L)
        assertEquals(BlankKind.ENGINE_ALL_FAILED, r.report.kind)
        assertEquals(BlankMark.ENGINE, r.mark)
        assertEquals("translate.blank.engine", r.report.copyKey)
        assertTrue(r.report.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `partial engine failure with target lands degraded`() {
        val h = host()
        val r = h.inspect("原文段落", "译文段落", listOf("alpha"), 3, 1000L)
        assertEquals(BlankKind.NONE, r.report.kind)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `blank source takes priority over engine failure`() {
        val h = host()
        val r = h.inspect("", "译文段落", listOf("alpha", "beta"), 2, 1000L)
        assertEquals(BlankKind.SOURCE_EMPTY, r.report.kind)
        assertEquals(BlankMark.SOURCE, r.mark)
    }

    @Test
    fun `report records source and target char counts`() {
        val h = host()
        val r = h.inspect("甲段", "译甲段", emptyList(), 2, 1000L)
        assertEquals(2, r.report.sourceChars)
        assertEquals(3, r.report.targetChars)
        assertEquals(0, r.report.failedEngines)
        assertEquals(2, r.report.totalEngines)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val r = h.inspect("原文", "译文", emptyList(), 2, -1L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `negative total engines fails`() {
        val h = host()
        val r = h.inspect("原文", "译文", emptyList(), -1, 1000L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `failed list exceeding total fails`() {
        val h = host()
        val r = h.inspect("原文", "译文", listOf("a", "b"), 1, 1000L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `whitespace only source counts as blank`() {
        val h = host()
        val r = h.inspect("\t\n ", "译文", emptyList(), 0, 1000L)
        assertEquals(BlankKind.SOURCE_EMPTY, r.report.kind)
        assertEquals(0, r.report.sourceChars)
    }

    @Test
    fun `zero engines with nonblank target stays ready`() {
        val h = host()
        val r = h.inspect("原文", "译文", emptyList(), 0, 1000L)
        assertEquals(BlankKind.NONE, r.report.kind)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `stats record ready degraded source target engine and invalid`() {
        val h = host()
        h.inspect("原文", "译文", emptyList(), 2, 1000L)
        h.inspect("原文", "译文", listOf("a"), 3, 1000L)
        h.inspect("", "译文", emptyList(), 2, 1000L)
        h.inspect("原文", "", emptyList(), 2, 1000L)
        h.inspect("原文", "译文", listOf("a", "b"), 2, 1000L)
        h.inspect("原文", "译文", emptyList(), -1, 1000L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(6L, snap["inspects"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["sourceBlank"])
        assertEquals(1L, snap["targetBlank"])
        assertEquals(1L, snap["engineFailed"])
        assertEquals(1L, snap["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect("原文", "译文", emptyList(), 2, 1000L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals(BlankKind.NONE, h.state().report.kind)
    }
}
