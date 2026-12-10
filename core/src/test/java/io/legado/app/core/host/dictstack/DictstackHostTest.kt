package io.legado.app.core.host.dictstack

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 释义栈单测：逐条对照派单判据，断言均为具体值——改坏排序去重即变红。
 */
class DictstackHostTest {

    private fun host() = DictstackHost()

    private fun entry(source: String, priority: Int, definition: String) =
        DictStackEntry(sourceId = source, priority = priority, definition = definition)

    @Test
    fun `sorts entries by priority ascending`() {
        val h = host()
        val seq = h.push(listOf(entry("d1", 2, "二"), entry("d2", 1, "一")))
        assertEquals(listOf("一", "二"), seq.items.map { it.definition })
    }

    @Test
    fun `same priority breaks tie by source id`() {
        val h = host()
        val seq = h.push(listOf(entry("b", 1, "乙"), entry("a", 1, "甲")))
        assertEquals(listOf("甲", "乙"), seq.items.map { it.definition })
    }

    @Test
    fun `duplicate definition keeps first source`() {
        val h = host()
        val seq = h.push(
            listOf(entry("d1", 1, "同释义"), entry("d2", 2, "同释义")),
        )
        assertEquals(1, seq.items.size)
        assertEquals("d1", seq.items.single().sourceId)
    }

    @Test
    fun `sources listed in first appearance order`() {
        val h = host()
        val seq = h.push(listOf(entry("d2", 1, "二"), entry("d1", 2, "一")))
        assertEquals(listOf("d2", "d1"), seq.sources)
    }

    @Test
    fun `blank source rejected`() {
        val h = host()
        h.push(listOf(entry("", 1, "释义甲"), entry("d1", 2, "释义乙")))
        assertEquals(1, h.stats().snapshot()["rejected"])
    }

    @Test
    fun `blank definition rejected`() {
        val h = host()
        val seq = h.push(listOf(entry("d1", 1, "   "), entry("d2", 2, "释义乙")))
        assertEquals(1, seq.items.size)
    }

    @Test
    fun `empty input yields empty stage`() {
        val h = host()
        h.push(emptyList())
        assertEquals(StackStage.Empty, h.stage())
    }

    @Test
    fun `all invalid entries yield failed stage`() {
        val h = host()
        h.push(listOf(entry("", 1, ""), entry("  ", 2, "  ")))
        assertEquals(StackStage.Failed, h.stage())
    }

    @Test
    fun `append adds entry and recomputes stack`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        h.append(entry("d2", 2, "乙"))
        val seq = h.state()
        assertEquals(listOf("甲", "乙"), seq.items.map { it.definition })
    }

    @Test
    fun `rank is zero based`() {
        val h = host()
        val seq = h.push(listOf(entry("d1", 1, "甲"), entry("d2", 2, "乙")))
        assertEquals(0, seq.items[0].rank)
        assertEquals(1, seq.items[1].rank)
    }

    @Test
    fun `dedupe is case insensitive`() {
        val h = host()
        val seq = h.push(listOf(entry("d1", 1, "Apple"), entry("d2", 2, "apple")))
        assertEquals(1, seq.items.size)
        assertEquals(1, h.stats().snapshot()["deduped"])
    }

    @Test
    fun `stats record source count`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲"), entry("d2", 2, "乙")))
        assertEquals(2, h.stats().snapshot()["sources"])
    }

    @Test
    fun `clean merge is ready stage`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        assertEquals(StackStage.Ready, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        h.accept(StackEvent.Reset)
        assertEquals(StackStage.Empty, h.stage())
    }

    @Test
    fun `accept append event mirrors direct append`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        val seq = h.accept(StackEvent.Append(entry("d2", 2, "乙")))
        assertEquals(listOf("甲", "乙"), seq.items.map { it.definition })
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        h.accept(StackEvent.Reset)
        assertEquals(1, h.stats().snapshot()["pushes"])
    }

    @Test
    fun `snapshot carries all five stat keys`() {
        val h = host()
        h.push(listOf(entry("d1", 1, "甲")))
        val snap = h.stats().snapshot()
        assertEquals(setOf("pushes", "deduped", "sources", "rejected", "merged"), snap.keys)
    }
}
