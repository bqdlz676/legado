package io.legado.app.core.host.jumpblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 跳转空态单测：逐条对照派单判据，断言文案键与建议项均为具体值——
 * 改坏文案键、建议口径或非法拦截即变红。
 */
class JumpblankHostTest {

    private fun host() = JumpblankHost()

    @Test
    fun `no progress copy key and built in suggestions`() {
        val h = host()
        val s = h.show(BlankKind.NoProgress, "夜读", emptyList())
        assertEquals("jump.blank.no_progress", s.copyKey)
        assertEquals(listOf("继续上次阅读", "从第一章开始"), s.suggestions)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `new book copy key`() {
        val h = host()
        val s = h.show(BlankKind.NewBook, "夜读", emptyList())
        assertEquals("jump.blank.new_book", s.copyKey)
        assertEquals(listOf("开始阅读", "查看目录"), s.suggestions)
    }

    @Test
    fun `progress invalid copy key`() {
        val h = host()
        val s = h.show(BlankKind.ProgressInvalid, "夜读", emptyList())
        assertEquals("jump.blank.progress_invalid", s.copyKey)
        assertEquals(listOf("重新定位章节", "清除失效进度"), s.suggestions)
    }

    @Test
    fun `custom suggestions take precedence`() {
        val h = host()
        val s = h.show(BlankKind.NoProgress, "夜读", listOf("自定义甲", "自定义乙"))
        assertEquals(listOf("自定义甲", "自定义乙"), s.suggestions)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `blank custom entries fall back to built in`() {
        val h = host()
        val s = h.show(BlankKind.NoProgress, "夜读", listOf("  ", "　"))
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals(2, s.suggestions.size)
        assertEquals(1L, h.stats().snapshot()["fallback"])
    }

    @Test
    fun `suggestions capped to host limit`() {
        val h = JumpblankHost(maxSuggestions = 1)
        val s = h.show(BlankKind.NewBook, "夜读", listOf("甲", "乙", "丙"))
        assertEquals(1, s.suggestions.size)
    }

    @Test
    fun `overlong context rejected as failed`() {
        val h = host()
        val context = "夜读".repeat(33)
        val s = h.show(BlankKind.ProgressInvalid, context, emptyList())
        assertEquals("jump.blank.invalid", s.copyKey)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.show(BlankKind.NewBook, "夜读", emptyList())
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `stats count shown and custom`() {
        val h = host()
        h.show(BlankKind.NoProgress, "夜读", emptyList())
        h.show(BlankKind.NoProgress, "夜读", listOf("自定义甲"))
        val snap = h.stats().snapshot()
        assertEquals(2L, snap["shown"])
        assertEquals(1L, snap["custom"])
    }

    @Test
    fun `custom entries trimmed before kept`() {
        val h = host()
        val s = h.show(BlankKind.NewBook, "夜读", listOf("  甲  ", "  "))
        assertEquals(listOf("甲"), s.suggestions)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `empty custom list does not record fallback`() {
        val h = host()
        h.show(BlankKind.ProgressInvalid, "夜读", emptyList())
        assertEquals(0L, h.stats().snapshot()["fallback"])
    }

    @Test
    fun `built in suggestions count two per kind`() {
        val h = host()
        assertEquals(2, h.show(BlankKind.NoProgress, "", emptyList()).suggestions.size)
        assertEquals(2, h.show(BlankKind.NewBook, "", emptyList()).suggestions.size)
        assertEquals(2, h.show(BlankKind.ProgressInvalid, "", emptyList()).suggestions.size)
    }

    @Test
    fun `reset retains shown custom fallback invalid counters`() {
        val h = host()
        h.show(BlankKind.NoProgress, "夜读", emptyList())
        h.show(BlankKind.NoProgress, "夜读", listOf("自定义甲"))
        h.show(BlankKind.NoProgress, "夜读", listOf("  "))
        h.show(BlankKind.ProgressInvalid, "夜读".repeat(33), emptyList())
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals(4L, h.stats().snapshot()["shown"])
        assertEquals(1L, h.stats().snapshot()["custom"])
        assertEquals(1L, h.stats().snapshot()["fallback"])
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `context length sixty four accepted sixty five rejected`() {
        val h = host()
        val s = h.show(BlankKind.NoProgress, "甲".repeat(64), emptyList())
        assertEquals(BlankStage.Ready, h.stage())
        h.show(BlankKind.NoProgress, "甲".repeat(65), emptyList())
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `invalid failed state recovers to ready on later valid show`() {
        val h = host()
        h.show(BlankKind.ProgressInvalid, "夜读".repeat(33), emptyList())
        val s = h.show(BlankKind.NoProgress, "夜读", emptyList())
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals(2, s.suggestions.size)
    }

    @Test
    fun `fresh host starts empty with empty reason`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", h.state().reason)
    }
}
