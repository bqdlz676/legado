package io.legado.app.core.host.coverblank

import io.legado.app.core.host.coverblank.BlankKind
import io.legado.app.core.host.coverblank.CoverblankEvent
import io.legado.app.core.host.coverblank.CoverblankHost
import io.legado.app.core.host.coverblank.CoverblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封面空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CoverblankHostTest {

    private fun show(kind: BlankKind, context: String = "", custom: List<String> = emptyList()) =
        CoverblankHost().show(kind, context, custom)

    @Test
    fun `loading carries copy key and retry key`() {
        val h = CoverblankHost()
        h.show(BlankKind.Loading, "chapter-1", emptyList())
        assertEquals("cover.blank.loading", h.state().copyKey)
        assertEquals("cover.retry.reload", h.state().retryKey)
        assertEquals(CoverblankStage.Ready, h.stage())
    }

    @Test
    fun `corrupted carries copy key and retry key`() {
        val h = CoverblankHost()
        h.show(BlankKind.Corrupted, "chapter-1", emptyList())
        assertEquals("cover.blank.corrupted", h.state().copyKey)
        assertEquals("cover.retry.reopen", h.state().retryKey)
    }

    @Test
    fun `plain text carries copy key and retry none`() {
        val h = CoverblankHost()
        h.show(BlankKind.PlainText, "chapter-1", emptyList())
        assertEquals("cover.blank.plain_text", h.state().copyKey)
        assertEquals("cover.retry.none", h.state().retryKey)
    }

    @Test
    fun `built in suggestions per kind`() {
        assertEquals(listOf("等待封面加载", "稍后重试"), show(BlankKind.Loading).suggestions)
        assertEquals(listOf("重新加载封面", "更换书籍来源"), show(BlankKind.Corrupted).suggestions)
        assertEquals(listOf("继续阅读正文", "查看书籍简介"), show(BlankKind.PlainText).suggestions)
    }

    @Test
    fun `custom suggestions trimmed and kept`() {
        val h = CoverblankHost()
        h.show(BlankKind.Corrupted, "c1", listOf("  更换来源 ", "", "重开本籍"))
        assertEquals(listOf("更换来源", "重开本籍"), h.state().suggestions)
        assertEquals(CoverblankStage.Degraded, h.stage())
        // stats 计数为 Long（CoverblankStats:18-24），断言按 Long 字面量钉值
        assertEquals(1L, h.stats().custom)
    }

    @Test
    fun `custom blank falls back to builtin`() {
        val h = CoverblankHost()
        h.show(BlankKind.Loading, "c1", listOf("", "  "))
        assertEquals(listOf("等待封面加载", "稍后重试"), h.state().suggestions)
        assertEquals(1L, h.stats().fallback)
        assertEquals(CoverblankStage.Ready, h.stage())
    }

    @Test
    fun `context too long enters failed`() {
        val h = CoverblankHost()
        val longContext = "x".repeat(65)
        h.show(BlankKind.Corrupted, longContext, emptyList())
        assertEquals(CoverblankStage.Failed, h.stage())
        assertEquals("cover.blank.invalid", h.state().copyKey)
        assertEquals(1L, h.stats().invalid)
    }

    @Test
    fun `initial state empty`() {
        val h = CoverblankHost()
        assertEquals(CoverblankStage.Empty, h.stage())
    }

    @Test
    fun `reset returns to empty`() {
        val h = CoverblankHost()
        h.show(BlankKind.Loading, "c1", emptyList())
        h.accept(CoverblankEvent.Reset)
        assertEquals(CoverblankStage.Empty, h.stage())
        assertEquals("", h.state().copyKey)
    }

    @Test
    fun `custom mark degrades stage`() {
        val h = CoverblankHost()
        h.show(BlankKind.PlainText, "c1", listOf("自定义建议"))
        assertEquals(CoverblankStage.Degraded, h.stage())
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = CoverblankHost()
        h.show(BlankKind.Loading, "c1", emptyList())
        val snap = h.stats().snapshot()
        assertEquals(7, snap.size)
        assertEquals(0L, snap["invalid"])
        assertEquals(1L, snap["shown"])
    }

    @Test
    fun `suggestions clamped to max`() {
        val h = CoverblankHost(maxSuggestions = 2)
        h.show(BlankKind.Corrupted, "c1", listOf("甲", "乙", "丙", "丁"))
        assertEquals(2, h.state().suggestions.size)
    }

    @Test
    fun `per kind counts recorded`() {
        val h = CoverblankHost()
        h.show(BlankKind.Loading, "c1", emptyList())
        h.show(BlankKind.Corrupted, "c1", emptyList())
        h.show(BlankKind.PlainText, "c1", emptyList())
        assertEquals(1L, h.stats().loading)
        assertEquals(1L, h.stats().corrupted)
        assertEquals(1L, h.stats().plainText)
        assertTrue(h.stats().shown == 3L)
    }
}
