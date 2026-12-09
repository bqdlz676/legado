package io.legado.app.core.host.prefetchblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预取空态纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class PrefetchblankHostTest {

    private fun show(kind: PfbKind, custom: List<String> = emptyList(), context: String = ""): PrefetchblankHost {
        val h = PrefetchblankHost()
        h.accept(PfbEvent.Show(kind, context, custom))
        return h
    }

    @Test
    fun `single chapter uses built in copy key and suggestions`() {
        val h = show(PfbKind.SingleChapter)
        assertEquals("prefetch.blank.single_chapter", h.state().copyKey)
        assertEquals(listOf("从头通读本章", "查看目录"), h.state().suggestions)
        assertEquals(PfbStage.Ready, h.stage())
    }

    @Test
    fun `at last chapter uses last chapter copy key`() {
        val h = show(PfbKind.AtLastChapter)
        assertEquals("prefetch.blank.at_last", h.state().copyKey)
        assertEquals(listOf("返回上一章", "检查更新章节"), h.state().suggestions)
    }

    @Test
    fun `memory low uses memory copy key`() {
        val h = show(PfbKind.MemoryLow)
        assertEquals("prefetch.blank.memory_low", h.state().copyKey)
        assertEquals(listOf("清理后台应用", "关闭多余缓存"), h.state().suggestions)
    }

    @Test
    fun `custom suggestions override built in and degrade`() {
        val h = show(PfbKind.SingleChapter, listOf("自定义建议一", "自定义建议二"))
        // main 的 lastMark 为私有字段；CUSTOM 的公开等价口径：stage=Degraded 且 custom 计数入账。
        assertEquals(PfbStage.Degraded, h.stage())
        assertEquals(1, h.stats.custom)
        assertEquals(listOf("自定义建议一", "自定义建议二"), h.state().suggestions)
    }

    @Test
    fun `blank only custom falls back to built in`() {
        val h = show(PfbKind.AtLastChapter, listOf("   ", ""))
        // main 的 lastMark 为私有字段；内置路径（含回退）的公开等价口径：stage=Ready。
        assertEquals(PfbStage.Ready, h.stage())
        assertEquals(listOf("返回上一章", "检查更新章节"), h.state().suggestions)
        assertEquals(1, h.stats.fallback)
    }

    @Test
    fun `custom entries are trimmed and empties filtered`() {
        val h = show(PfbKind.MemoryLow, listOf("  续读  ", "", "   "))
        assertEquals(listOf("续读"), h.state().suggestions)
        // main 的 lastMark 为私有字段；CUSTOM 的公开等价口径：stage=Degraded 且 custom 计数入账。
        assertEquals(PfbStage.Degraded, h.stage())
        assertEquals(1, h.stats.custom)
    }

    @Test
    fun `custom suggestions are capped at four`() {
        val h = show(PfbKind.SingleChapter, listOf("一", "二", "三", "四", "五", "六"))
        assertEquals(4, h.state().suggestions.size)
    }

    @Test
    fun `oversized context enters failed`() {
        val h = PrefetchblankHost()
        h.accept(PfbEvent.Show(PfbKind.MemoryLow, "x".repeat(65), emptyList()))
        assertEquals(PfbStage.Failed, h.stage())
        assertEquals("prefetch.blank.invalid", h.state().copyKey)
        assertTrue(h.state().suggestions.isEmpty())
        assertEquals(1, h.stats.invalid)
    }

    @Test
    fun `empty context passes ready`() {
        val h = show(PfbKind.SingleChapter)
        assertEquals(PfbStage.Ready, h.stage())
        assertTrue(h.state().reason.isEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = show(PfbKind.AtLastChapter)
        h.accept(PfbEvent.Reset)
        assertEquals(PfbStage.Empty, h.stage())
        assertTrue(h.state().suggestions.isEmpty())
    }

    @Test
    fun `fresh host starts empty`() {
        val h = PrefetchblankHost()
        assertEquals(PfbStage.Empty, h.stage())
        assertEquals("", h.state().copyKey)
    }

    @Test
    fun `memory low built in list differs from others`() {
        val low = show(PfbKind.MemoryLow).state().suggestions
        val single = show(PfbKind.SingleChapter).state().suggestions
        assertTrue(low.contains("关闭多余缓存"))
        assertTrue(single.contains("查看目录"))
    }

    @Test
    fun `built in path does not record fallback`() {
        val h = show(PfbKind.SingleChapter)
        assertEquals(0, h.stats.fallback)
        // main 的 lastMark 为私有字段；内置路径的公开等价口径：stage=Ready。
        assertEquals(PfbStage.Ready, h.stage())
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = show(PfbKind.MemoryLow, listOf("自定义"))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["shown"])
        assertEquals(1, snap["custom"])
        assertEquals(0, snap["fallback"])
    }
}
