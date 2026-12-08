package io.legado.app.core.host.excerpttag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标签建议单测：逐条对照派单判据，断言标签名、置信分、命中数与状态均为具体值。
 */
class ExcerpttagHostTest {

    private fun host() = ExcerpttagHost()

    @Test
    fun `single hit returns matching tag with base score`() {
        val h = host()
        val r = h.report("山水之间见君子", 100L)
        assertEquals(1, r.tags.size)
        assertEquals("山水田园", r.tags[0].tag)
        assertEquals(72, r.tags[0].score)
        assertEquals(TagStage.Ready, h.stage())
    }

    @Test
    fun `two keywords of same tag add hit bonus`() {
        val h = host()
        val r = h.report("山水田园入诗来", 100L)
        assertEquals(1, r.tags.size)
        assertEquals(77, r.tags[0].score)
        assertEquals(2, r.matched)
    }

    @Test
    fun `multiple tags sort by score descending`() {
        val h = host()
        val r = h.report("山水 思乡 边塞", 100L)
        assertEquals(3, r.tags.size)
        assertEquals("边塞征战", r.tags[0].tag)
        assertEquals(74, r.tags[0].score)
        assertEquals("山水田园", r.tags[1].tag)
        assertEquals("思乡抒情", r.tags[2].tag)
    }

    @Test
    fun `result carries at most three tags`() {
        val h = host()
        val r = h.report("山水 思乡 边塞 相思 月光", 100L)
        assertTrue(r.tags.size <= 3)
    }

    @Test
    fun `no hit falls back to generic tags degraded`() {
        val h = host()
        val r = h.report("今天天气不错适合散步", 100L)
        assertEquals(2, r.tags.size)
        assertEquals("随笔摘录", r.tags[0].tag)
        assertEquals(40, r.tags[0].score)
        assertEquals("未分类", r.tags[1].tag)
        assertEquals(TagStage.Degraded, h.stage())
        assertEquals(0, r.matched)
    }

    @Test
    fun `blank text yields empty stage`() {
        val h = host()
        val r = h.report("", 100L)
        assertEquals(TagStage.Empty, h.stage())
        assertTrue(r.tags.isEmpty())
    }

    @Test
    fun `whitespace only text yields empty stage`() {
        val h = host()
        val r = h.report("  \t ", 100L)
        assertEquals(TagStage.Empty, h.stage())
    }

    @Test
    fun `matched counts distinct keyword hits`() {
        val h = host()
        val r = h.report("山水 边塞 月光", 100L)
        assertEquals(3, r.matched)
    }

    @Test
    fun `stats accumulate ready degraded and empty`() {
        val h = host()
        h.report("山水之间", 1L)
        h.report("天气不错", 2L)
        h.report("", 3L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerpttagStats:30），字面量用 Long
        assertEquals(3L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
    }

    @Test
    fun `fallback recorded in stats`() {
        val h = host()
        h.report("天气不错", 1L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["fallback"])
    }

    @Test
    fun `tagged recorded for hit text`() {
        val h = host()
        h.report("山水之间", 1L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["tagged"])
    }

    @Test
    fun `reset returns empty stage and empty tags`() {
        val h = host()
        h.report("山水之间", 100L)
        h.accept(TagEvent.Reset)
        assertEquals(TagStage.Empty, h.stage())
        assertTrue(h.state().tags.isEmpty())
        assertEquals(0, h.state().matched)
    }

    // 对账 · 复位只清空标签面孔，事件总数、放行与打标签计数保留。
    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.report("山水之间", 1L)
        h.accept(TagEvent.Reset)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerpttagStats:30），字面量用 Long
        assertEquals(1L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["tagged"])
    }

    // 对账 · 回执时刻原样留痕，不取系统钟。
    @Test
    fun `now ms carried in snapshot state`() {
        val h = host()
        h.report("山水之间", 100L)
        assertEquals(100L, h.state().nowMs)
    }
}
