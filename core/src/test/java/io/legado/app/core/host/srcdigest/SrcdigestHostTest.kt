package io.legado.app.core.host.srcdigest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** srcdigest 书源摘要纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class SrcdigestHostTest {

    @Test
    fun `full valid rule lands ready`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com/search?q={{key}}", "get", "utf-8"), 1000L))
        assertEquals(SrcdigestStage.Ready, h.stage)
        assertEquals("GET", h.state.summaries.first().method)
        assertEquals("utf-8", h.state.summaries.first().encoding)
        assertTrue(h.state.summaries.first().missing.isEmpty())
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `missing name records degraded`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule(null, "https://x.com", "GET", "utf-8"), 1000L))
        assertEquals(SrcdigestStage.Degraded, h.stage)
        assertEquals("", h.state.summaries.first().name)
        assertEquals(listOf("name"), h.state.summaries.first().missing)
        assertEquals(SrcdigestMark.MISSING, h.lastMark)
    }

    @Test
    fun `missing multiple fields list fixed order`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", null, null), 1000L))
        assertEquals(listOf("method", "encoding"), h.state.summaries.first().missing)
        assertEquals(2, h.stats.missingFieldCount)
        assertEquals(1, h.stats.degradedRuleCount)
    }

    @Test
    fun `lowercase method normalizes to upper`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "post", "utf-8"), 1000L))
        assertEquals("POST", h.state.summaries.first().method)
        assertEquals(SrcdigestStage.Ready, h.stage)
    }

    @Test
    fun `blank method counts missing`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "   ", "utf-8"), 1000L))
        assertEquals(listOf("method"), h.state.summaries.first().missing)
        assertEquals("", h.state.summaries.first().method)
    }

    @Test
    fun `illegal method fails`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "PUT", "utf-8"), 1000L))
        assertEquals(SrcdigestStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(SrcdigestMark.FAILED, h.lastMark)
        // 成对提交 a1892e1f1：fail 分支本身计入 rejectedCount（与 `rejected while failed` 的 1+1 口径一致）。
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `blank url and encoding count missing`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "  ", "GET", ""), 1000L))
        assertEquals(listOf("searchUrl", "encoding"), h.state.summaries.first().missing)
    }

    @Test
    fun `two rules one degraded keeps degraded stage`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("甲", "https://a.com", "GET", "utf-8"), 1000L))
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("乙", null, "GET", "utf-8"), 2000L))
        assertEquals(SrcdigestStage.Degraded, h.stage)
        assertEquals(2, h.state.summaries.size)
    }

    @Test
    fun `reset returns to empty`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "GET", "utf-8"), 1000L))
        h.dispatch(SrcdigestEvent.Reset)
        assertEquals(SrcdigestStage.Empty, h.stage)
        assertTrue(h.state.summaries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected while failed`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "DELETE", "utf-8"), 1000L))
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "GET", "utf-8"), 2000L))
        assertEquals(SrcdigestStage.Failed, h.stage)
        // 首条 fail 分支 rejected+1，次条 reject 再 +1，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(SrcdigestMark.REJECTED, h.lastMark)
    }

    @Test
    fun `whitespace only name treated missing`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("\t ", "https://x.com", "GET", "utf-8"), 1000L))
        assertEquals(listOf("name"), h.state.summaries.first().missing)
    }

    @Test
    fun `missing counters accumulate across rules`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule(null, "https://a.com", "GET", "utf-8"), 1000L))
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("乙", "https://b.com", "GET", null), 2000L))
        assertEquals(2, h.stats.missingFieldCount)
        assertEquals(2, h.stats.degradedRuleCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule(null, "https://x.com", "GET", "utf-8"), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["missingFieldCount"])
        assertTrue(SrcdigestStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：method=GET 为合法方法枚举等号，原样归一为 GET，齐整落 Ready。
    @Test
    fun `get method equal stays ready`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "GET", "utf-8"), 1000L))
        val summary = h.state.summaries.first()
        assertEquals("GET", summary.method)
        assertTrue(summary.missing.isEmpty())
        assertEquals(SrcdigestStage.Ready, h.stage)
    }

    // 边界：method=POST 为合法方法枚举等号，原样归一为 POST，齐整落 Ready。
    @Test
    fun `post method equal stays ready`() {
        val h = SrcdigestHost()
        h.dispatch(SrcdigestEvent.Ingest(SourceRule("书名", "https://x.com", "POST", "utf-8"), 1000L))
        val summary = h.state.summaries.first()
        assertEquals("POST", summary.method)
        assertTrue(summary.missing.isEmpty())
        assertEquals(SrcdigestStage.Ready, h.stage)
    }
}
