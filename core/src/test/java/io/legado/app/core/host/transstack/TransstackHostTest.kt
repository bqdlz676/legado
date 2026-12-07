package io.legado.app.core.host.transstack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 译文栈单测：逐条对照派单判据，断言均为具体值——改坏排序、去重与并列口径即变红。
 */
class TransstackHostTest {

    private fun host() = TransstackHost()

    private fun entry(engine: String, text: String, score: Int) = EngineEntry(engine, text, score)

    @Test
    fun `single candidate becomes ready winner`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("alpha", "译文甲", 70)), 1000L)
        assertEquals(StackMark.OK, r.mark)
        assertEquals("alpha", r.result.winnerEngine)
        assertEquals("译文甲", r.result.winnerText)
        assertEquals(70, r.result.winnerScore)
        assertEquals(StackStage.Ready, h.stage())
    }

    @Test
    fun `higher score ranks first`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("low", "低分译文", 70), entry("high", "高分译文", 90)), 1000L)
        assertEquals("high", r.result.entries[0].engine)
        assertEquals(90, r.result.entries[0].score)
        assertEquals("low", r.result.entries[1].engine)
    }

    @Test
    fun `equal score breaks tie by engine name ascending`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("b", "译文乙", 80), entry("a", "译文甲", 80)), 1000L)
        assertEquals("a", r.result.entries[0].engine)
        assertEquals("b", r.result.entries[1].engine)
    }

    @Test
    fun `duplicate text kept once and counted deduped`() {
        val h = host()
        val r = h.push(
            "para-1",
            listOf(entry("first", "相同译文", 90), entry("second", "相同译文", 80)),
            1000L,
        )
        assertEquals(1, r.result.entries.size)
        assertEquals(1, r.result.deduped)
        assertEquals(StackMark.DEDUP, r.mark)
        assertEquals(StackStage.Degraded, h.stage())
    }

    @Test
    fun `equal score different text marks tie`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("a", "译文甲", 80), entry("b", "译文乙", 80)), 1000L)
        assertTrue(r.result.tie)
        assertEquals(StackMark.TIE, r.mark)
        assertEquals(StackStage.Degraded, h.stage())
    }

    @Test
    fun `source marks follow ranked engine order`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("c", "译文丙", 60), entry("a", "译文甲", 90)), 1000L)
        assertEquals(listOf("a", "c"), r.result.sourceMarks)
    }

    @Test
    fun `empty candidate list lands in empty stage`() {
        val h = host()
        val r = h.push("para-1", emptyList(), 1000L)
        assertEquals(StackMark.EMPTY, r.mark)
        assertEquals(0, r.result.entries.size)
        assertEquals(StackStage.Empty, h.stage())
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("a", "译文甲", 70)), -1L)
        assertEquals(StackMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(StackStage.Failed, h.stage())
    }

    @Test
    fun `blank paragraph key fails`() {
        val h = host()
        val r = h.push("   ", listOf(entry("a", "译文甲", 70)), 1000L)
        assertEquals(StackMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `blank engine identifier fails`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("", "译文甲", 70)), 1000L)
        assertEquals(StackMark.INVALID, r.mark)
    }

    @Test
    fun `score below minimum fails`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("a", "译文甲", -1)), 1000L)
        assertEquals(StackMark.INVALID, r.mark)
    }

    @Test
    fun `score above maximum fails`() {
        val h = host()
        val r = h.push("para-1", listOf(entry("a", "译文甲", 101)), 1000L)
        assertEquals(StackMark.INVALID, r.mark)
    }

    @Test
    fun `boundary scores zero and hundred are accepted`() {
        val h = host()
        val r = h.push(
            "para-1",
            listOf(entry("a", "译文零", 0), entry("b", "译文满", 100)),
            1000L,
        )
        assertFalse(r.result.tie)
        assertEquals("b", r.result.entries[0].engine)
    }

    @Test
    fun `stats record winner deduped tie empty and invalid`() {
        val h = host()
        h.push("p1", listOf(entry("a", "译文甲", 70)), 1000L)
        h.push("p2", listOf(entry("a", "重复", 90), entry("b", "重复", 80)), 1000L)
        h.push("p3", listOf(entry("a", "甲", 80), entry("b", "乙", 80)), 1000L)
        h.push("p4", emptyList(), 1000L)
        h.push("p5", listOf(entry("a", "甲", 70)), -1L)
        val snap = h.stats().snapshot()
        assertEquals(5, snap["pushes"])
        assertEquals(3, snap["winners"])
        assertEquals(1, snap["deduped"])
        assertEquals(1, snap["ties"])
        assertEquals(1, snap["empty"])
        assertEquals(1, snap["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.push("para-1", listOf(entry("a", "译文甲", 70)), 1000L)
        h.accept(StackEvent.Reset)
        assertEquals(StackStage.Empty, h.stage())
        assertEquals(0, h.state().result.entries.size)
    }
}
