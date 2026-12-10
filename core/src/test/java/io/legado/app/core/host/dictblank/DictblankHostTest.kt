package io.legado.app.core.host.dictblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 取词空态单测：逐条对照派单判据，断言均为具体值——改坏文案键与建议即变红。
 */
class DictblankHostTest {

    private fun host() = DictblankHost()

    @Test
    fun `no result copy key and built-in suggestions`() {
        val h = host()
        val s = h.show(BlankKind.NoResult, "风", emptyList())
        assertEquals("dict.blank.no_result", s.copyKey)
        assertEquals(listOf("换一个词试试", "清除当前选择"), s.suggestions)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `offline no dict copy key`() {
        val h = host()
        val s = h.show(BlankKind.OfflineNoDict, "风", emptyList())
        assertEquals("dict.blank.offline_no_dict", s.copyKey)
        assertEquals(listOf("检查网络连接", "下载离线词典"), s.suggestions)
    }

    @Test
    fun `disabled copy key`() {
        val h = host()
        val s = h.show(BlankKind.Disabled, "风", emptyList())
        assertEquals("dict.blank.disabled", s.copyKey)
        assertEquals(listOf("去启用词典", "管理词典列表"), s.suggestions)
    }

    @Test
    fun `custom suggestions take precedence`() {
        val h = host()
        val s = h.show(BlankKind.NoResult, "风", listOf("自定义甲", "自定义乙"))
        assertEquals(listOf("自定义甲", "自定义乙"), s.suggestions)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `blank custom entries fall back to built in`() {
        val h = host()
        val s = h.show(BlankKind.NoResult, "风", listOf("  ", "　"))
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals(2, s.suggestions.size)
        assertEquals(1, h.stats().snapshot()["fallback"])
    }

    @Test
    fun `suggestions capped to host limit`() {
        val h = DictblankHost(maxSuggestions = 1)
        val s = h.show(BlankKind.NoResult, "风", listOf("甲", "乙", "丙"))
        assertEquals(1, s.suggestions.size)
    }

    @Test
    fun `overlong context rejected as failed`() {
        val h = host()
        val context = "风".repeat(65)
        val s = h.show(BlankKind.NoResult, context, emptyList())
        assertEquals("dict.blank.invalid", s.copyKey)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.show(BlankKind.Disabled, "风", emptyList())
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `stats count shown and custom`() {
        val h = host()
        h.show(BlankKind.NoResult, "风", emptyList())
        h.show(BlankKind.NoResult, "风", listOf("自定义甲"))
        val snap = h.stats().snapshot()
        assertEquals(2, snap["shown"])
        assertEquals(1, snap["custom"])
    }

    @Test
    fun `custom entries trimmed before kept`() {
        val h = host()
        val s = h.show(BlankKind.OfflineNoDict, "风", listOf("  甲  ", "  "))
        assertEquals(listOf("甲"), s.suggestions)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `empty custom list does not record fallback`() {
        val h = host()
        h.show(BlankKind.Disabled, "风", emptyList())
        assertEquals(0, h.stats().snapshot()["fallback"])
    }

    @Test
    fun `built in suggestions count two per kind`() {
        val h = host()
        assertEquals(2, h.show(BlankKind.NoResult, "", emptyList()).suggestions.size)
        assertEquals(2, h.show(BlankKind.OfflineNoDict, "", emptyList()).suggestions.size)
        assertEquals(2, h.show(BlankKind.Disabled, "", emptyList()).suggestions.size)
    }

    @Test
    fun `accept show event mirrors direct show`() {
        val h = host()
        val s = h.accept(BlankEvent.Show(BlankKind.NoResult, "风", emptyList()))
        assertEquals("dict.blank.no_result", s.copyKey)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.show(BlankKind.NoResult, "风", emptyList())
        h.accept(BlankEvent.Reset)
        assertEquals(1, h.stats().snapshot()["shown"])
        assertEquals(0, h.stats().snapshot()["custom"])
    }

    @Test
    fun `snapshot carries all four stat keys`() {
        val h = host()
        h.show(BlankKind.NoResult, "风", listOf("自定义甲"))
        val snap = h.stats().snapshot()
        assertEquals(setOf("shown", "custom", "fallback", "invalid"), snap.keys)
    }
}
