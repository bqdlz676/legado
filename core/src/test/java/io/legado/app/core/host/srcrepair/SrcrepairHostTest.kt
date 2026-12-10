package io.legado.app.core.host.srcrepair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** srcrepair 规则修补纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class SrcrepairHostTest {

    @Test
    fun `clean draft returns empty suggestions`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf(".a", ".b")), 1000L))
        assertEquals(SrcrepairStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertEquals(".a", h.state.cleaned.selectors.first())
        assertEquals(SrcrepairMark.CLEAN, h.lastMark)
    }

    @Test
    fun `empty selector dropped`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf("", ".a")), 1000L))
        assertEquals(1, h.state.items.size)
        assertEquals(RepairKind.DROP_EMPTY, h.state.items.first().kind)
        assertEquals(listOf(".a"), h.state.cleaned.selectors)
        assertEquals(1, h.stats.droppedEmpty)
    }

    @Test
    fun `whitespace selector dropped as empty`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf("   ", ".b")), 1000L))
        assertEquals(RepairKind.DROP_EMPTY, h.state.items.first().kind)
        assertEquals(listOf(".b"), h.state.cleaned.selectors)
    }

    @Test
    fun `duplicate selector deduped keeping first`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf(".a", ".a")), 1000L))
        assertEquals(RepairKind.DEDUP_FIELD, h.state.items.first().kind)
        assertEquals(listOf(".a"), h.state.cleaned.selectors)
        assertEquals(1, h.stats.deduped)
    }

    @Test
    fun `url without scheme gets https header`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "www.x.com/search", listOf(".a")), 1000L))
        val item = h.state.items.first()
        assertEquals(RepairKind.ADD_PROTOCOL, item.kind)
        assertEquals("https://www.x.com/search", item.after)
        assertEquals(1, h.stats.addedProtocol)
    }

    @Test
    fun `url with existing scheme kept`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "http://x.com", listOf(".a")), 1000L))
        assertTrue(h.state.items.isEmpty())
        assertEquals("http://x.com", h.state.cleaned.searchUrl)
    }

    @Test
    fun `unbalanced selector marked unfixable and kept`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf("div(")), 1000L))
        assertEquals(SrcrepairStage.Degraded, h.stage)
        assertEquals(RepairKind.UNFIXABLE, h.state.items.first().kind)
        assertEquals(listOf("div("), h.state.cleaned.selectors)
        assertEquals(SrcrepairMark.UNFIXABLE, h.lastMark)
        assertEquals(1, h.stats.unfixable)
    }

    @Test
    fun `combined fixes land ready`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "www.x.com", listOf(".a", ".a", "")), 1000L))
        assertEquals(SrcrepairStage.Ready, h.stage)
        val kinds = h.state.items.map { it.kind }.toSet()
        assertTrue(kinds.contains(RepairKind.DROP_EMPTY))
        assertTrue(kinds.contains(RepairKind.DEDUP_FIELD))
        assertTrue(kinds.contains(RepairKind.ADD_PROTOCOL))
        assertEquals(listOf(".a"), h.state.cleaned.selectors)
    }

    @Test
    fun `blank url gets no protocol repair`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "", listOf(".a")), 1000L))
        assertTrue(h.state.items.none { it.kind == RepairKind.ADD_PROTOCOL })
        assertEquals("", h.state.cleaned.searchUrl)
    }

    @Test
    fun `reset returns to empty`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "www.x.com", listOf(".a", "")), 1000L))
        h.dispatch(SrcrepairEvent.Reset)
        assertEquals(SrcrepairStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertTrue(h.state.cleaned.selectors.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `control character fails draft`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书\u0001名", "https://x.com", listOf(".a")), 1000L))
        assertEquals(SrcrepairStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `cleaned selector order preserved`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf(".c", ".a", ".b")), 1000L))
        assertEquals(listOf(".c", ".a", ".b"), h.state.cleaned.selectors)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "www.x.com", listOf(".a", ".a", "")), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["droppedEmpty"])
        assertEquals(1, snap["deduped"])
        assertTrue(SrcrepairStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：https:// 前缀等号已带协议，地址原样保留，不补协议头。
    @Test
    fun `https scheme prefix kept unchanged`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书名", "https://x.com", listOf(".a")), 1000L))
        assertTrue(h.state.items.none { it.kind == RepairKind.ADD_PROTOCOL })
        assertEquals("https://x.com", h.state.cleaned.searchUrl)
    }

    // 边界：控制字符码位 31（\u001F）为阈值等号，判脏输入进 Failed。
    @Test
    fun `control char code thirty one equal fails`() {
        val h = SrcrepairHost()
        h.dispatch(SrcrepairEvent.Repair(RepairDraft("书\u001F名", "https://x.com", listOf(".a")), 1000L))
        assertEquals(SrcrepairStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }
}
