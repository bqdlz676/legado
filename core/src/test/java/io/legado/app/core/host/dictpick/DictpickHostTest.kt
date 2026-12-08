package io.legado.app.core.host.dictpick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取词清洗单测：逐条对照派单判据，断言均为具体值——改坏清洗规则即变红。
 */
class DictpickHostTest {

    private fun host() = DictpickHost()

    private fun cand(raw: String, start: Int, end: Int) =
        PickCandidate(raw = raw, span = PickSpan(start = start, end = end))

    @Test
    fun `plain word parses unchanged`() {
        val h = host()
        val r = h.parse("春风", 0, 2)
        assertEquals("春风", r.word)
        assertEquals(PickSpan(0, 2), r.span)
        assertEquals("春风", r.normalized)
        assertEquals(PickMark.OK, r.mark)
        assertEquals(PickStage.Ready, h.stage())
    }

    @Test
    fun `leading punctuation stripped`() {
        val h = host()
        val r = h.parse("，春风", 0, 3)
        assertEquals("春风", r.word)
        assertEquals(PickMark.STRIPPED, r.mark)
    }

    @Test
    fun `trailing punctuation stripped`() {
        val h = host()
        val r = h.parse("春风。", 0, 3)
        assertEquals("春风", r.word)
        assertEquals(PickMark.STRIPPED, r.mark)
    }

    @Test
    fun `surrounding whitespace trimmed`() {
        val h = host()
        val r = h.parse(" 春风 ", 0, 4)
        assertEquals("春风", r.word)
        assertEquals(PickMark.STRIPPED, r.mark)
    }

    @Test
    fun `variant char normalized to standard`() {
        val h = host()
        val r = h.parse("裏面", 0, 2)
        assertEquals("裏面", r.word)
        assertEquals("里面", r.normalized)
        assertEquals(PickMark.VARIANT, r.mark)
        assertEquals(PickStage.Degraded, h.stage())
    }

    @Test
    fun `variant wins over stripped mark`() {
        val h = host()
        val r = h.parse("「後」", 0, 3)
        assertEquals("後", r.word)
        assertEquals("后", r.normalized)
        assertEquals(PickMark.VARIANT, r.mark)
    }

    @Test
    fun `punctuation only yields empty`() {
        val h = host()
        val r = h.parse("，。！", 0, 3)
        assertTrue(r.word.isEmpty())
        assertEquals(PickMark.EMPTY, r.mark)
        assertEquals(PickStage.Empty, h.stage())
    }

    @Test
    fun `negative start rejected as invalid`() {
        val h = host()
        val r = h.parse("春风", -1, 2)
        assertEquals(PickMark.INVALID, r.mark)
        assertEquals(PickSpan(0, 0), r.span)
        assertEquals(PickStage.Failed, h.stage())
    }

    @Test
    fun `end beyond length rejected as invalid`() {
        val h = host()
        val r = h.parse("春风", 0, 5)
        assertEquals(PickMark.INVALID, r.mark)
    }

    @Test
    fun `start after end rejected as invalid`() {
        val h = host()
        val r = h.parse("春风", 2, 1)
        assertEquals(PickMark.INVALID, r.mark)
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `longest candidate wins`() {
        val h = host()
        val result = h.pickLongest(listOf(cand("春", 0, 1), cand("春风", 0, 2), cand("春风拂面", 0, 4)))
        assertEquals("春风拂面", result.word)
        assertEquals(PickSpan(0, 4), result.span)
    }

    @Test
    fun `blank candidate skipped`() {
        val h = host()
        val result = h.pickLongest(listOf(cand("，。", 0, 2), cand("风", 1, 2)))
        assertEquals("风", result.word)
    }

    @Test
    fun `equal length keeps first candidate`() {
        val h = host()
        val result = h.pickLongest(listOf(cand("ab", 0, 2), cand("cd", 0, 2)))
        assertEquals("ab", result.word)
    }

    @Test
    fun `all blank candidates yield empty`() {
        val h = host()
        val result = h.pickLongest(listOf(cand("，", 0, 1), cand("。", 0, 1)))
        assertEquals(PickMark.EMPTY, result.mark)
        assertEquals(PickStage.Empty, h.stage())
    }

    @Test
    fun `stats count stripped and variant passes`() {
        val h = host()
        h.parse("，春风", 0, 3)
        h.parse("裏面", 0, 2)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DictpickStats:33）
        assertEquals(2L, snap["parses"])
        assertEquals(1L, snap["stripped"])
        assertEquals(1L, snap["variants"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.parse("春风", 0, 2)
        h.accept(PickEvent.Reset)
        assertEquals(PickStage.Empty, h.stage())
    }

    @Test
    fun `accept candidates event mirrors longest pick`() {
        val h = host()
        val result = h.accept(PickEvent.Candidates(listOf(cand("春", 0, 1), cand("春风", 0, 2))))
        assertEquals("春风", result.word)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.parse("春风", 0, 2)
        h.accept(PickEvent.Reset)
        assertEquals(1L, h.stats().snapshot()["parses"])
    }

    @Test
    fun `snapshot carries all six stat keys`() {
        val h = host()
        h.parse("裏面", 0, 2)
        val snap = h.stats().snapshot()
        assertEquals(
            setOf("parses", "stripped", "variants", "empty", "invalid", "longest"),
            snap.keys,
        )
    }
}
