package io.legado.app.core.host.srcprobe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** srcprobe 静态探针纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class SrcprobeHostTest {

    @Test
    fun `valid xpath lands ready`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("//div[@class='book']", ProbeKind.XPath)), 1000L))
        assertEquals(SrcprobeStage.Ready, h.stage)
        assertTrue(h.state.results.first().valid)
        assertTrue(h.state.results.first().issues.isEmpty())
        assertEquals(ProbeKind.XPath, h.state.results.first().kind)
    }

    @Test
    fun `valid css selector lands ready`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput(".chapter-list .title", ProbeKind.CSS)), 1000L))
        assertTrue(h.state.results.first().valid)
        assertEquals(1, h.stats.validCount)
    }

    @Test
    fun `valid css attribute selector accepted`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("a[href]", ProbeKind.CSS)), 1000L))
        assertTrue(h.state.results.first().valid)
    }

    @Test
    fun `empty selector rejected`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("", ProbeKind.CSS)), 1000L))
        val result = h.state.results.first()
        assertFalse(result.valid)
        assertEquals(listOf("空选择器拒绝"), result.issues)
        assertEquals(SrcprobeStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `blank selector rejected as empty`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("   ", ProbeKind.CSS)), 1000L))
        assertFalse(h.state.results.first().valid)
        assertEquals(listOf("空选择器拒绝"), h.state.results.first().issues)
    }

    @Test
    fun `unbalanced paren flagged bracket`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("div(", ProbeKind.CSS)), 1000L))
        assertFalse(h.state.results.first().valid)
        assertTrue(h.state.results.first().issues.contains("括号不配对"))
    }

    @Test
    fun `unbalanced square flagged bracket`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("//div[@class='x'", ProbeKind.XPath)), 1000L))
        assertFalse(h.state.results.first().valid)
        assertEquals(listOf("括号不配对"), h.state.results.first().issues)
    }

    @Test
    fun `missing attribute name flagged attr`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("[=href]", ProbeKind.CSS)), 1000L))
        assertFalse(h.state.results.first().valid)
        assertEquals(listOf("属性名缺失"), h.state.results.first().issues)
    }

    @Test
    fun `crossed bracket flagged bracket`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("(]", ProbeKind.CSS)), 1000L))
        assertFalse(h.state.results.first().valid)
        assertTrue(h.state.results.first().issues.contains("括号不配对"))
    }

    @Test
    fun `mixed batch keeps degraded with split counts`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput(".ok", ProbeKind.CSS), ProbeInput("[=x]", ProbeKind.CSS)), 1000L))
        assertEquals(SrcprobeStage.Degraded, h.stage)
        assertEquals(1, h.stats.validCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SrcprobeMark.INVALID, h.lastMark)
    }

    @Test
    fun `all valid batch counts every selector`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("#main", ProbeKind.CSS), ProbeInput("//li/a", ProbeKind.XPath)), 1000L))
        assertEquals(SrcprobeStage.Ready, h.stage)
        assertEquals(2, h.stats.validCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput(".x", ProbeKind.CSS)), 1000L))
        h.dispatch(SrcprobeEvent.Reset)
        assertEquals(SrcprobeStage.Empty, h.stage)
        assertTrue(h.state.results.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `control character fails batch`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("a\u0001b", ProbeKind.CSS)), 1000L))
        assertEquals(SrcprobeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput(".x", ProbeKind.CSS), ProbeInput("", ProbeKind.CSS)), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["validCount"])
        assertEquals(1, snap["invalidCount"])
        assertTrue(SrcprobeStats.Empty.snapshot().values.all { it == 0 })
    }

    // 边界：控制字符码位 31（\u001F）为阈值等号，判控制字符进 Failed。
    @Test
    fun `control char code thirty one equal fails`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("a\u001Fb", ProbeKind.CSS)), 1000L))
        assertEquals(SrcprobeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    // 主路径：空格码位 32 在控制阈值之上且属空白，不判控制字符，形态校验放行。
    @Test
    fun `space code thirty two not treated as control`() {
        val h = SrcprobeHost()
        h.dispatch(SrcprobeEvent.Probe(listOf(ProbeInput("a b", ProbeKind.CSS)), 1000L))
        assertEquals(SrcprobeStage.Ready, h.stage)
        assertTrue(h.state.results.first().valid)
        assertEquals(0, h.stats.rejectedCount)
    }
}
