package io.legado.app.core.host.relichunt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线索递进查找单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RelichuntHostTest {

    private fun host() = RelichuntHost()

    @Test
    fun `higher hit count ranks first`() {
        val h = host()
        val state = h.hunt("铜炉置于玉杯之侧", listOf(
            ClueSpec("a1", "炉", listOf("铜炉")),
            ClueSpec("a2", "杯", listOf("玉杯", "之侧")),
        ))
        val ready = state as RelichuntState.Ready
        assertEquals("a2", ready.candidates.first().id)
        assertEquals(2, ready.candidates.first().hitCount)
    }

    @Test
    fun `tie hit count falls back to earlier position`() {
        val h = host()
        val state = h.hunt("前有玉杯后有铜炉", listOf(
            ClueSpec("b1", "炉", listOf("铜炉")),
            ClueSpec("b2", "杯", listOf("玉杯")),
        ))
        val ready = state as RelichuntState.Ready
        assertEquals("b2", ready.candidates.first().id)
        assertEquals(2, ready.candidates.size)
    }

    @Test
    fun `zero hit clue excluded from candidates`() {
        val h = host()
        val state = h.hunt("铜炉在案", listOf(
            ClueSpec("c1", "炉", listOf("铜炉")),
            ClueSpec("c2", "剑", listOf("宝剑")),
        ))
        val ready = state as RelichuntState.Ready
        assertEquals(1, ready.candidates.size)
        assertEquals("c1", ready.candidates.single().id)
    }

    @Test
    fun `duplicate word in clue counted once`() {
        val h = host()
        val state = h.hunt("铜炉", listOf(ClueSpec("d1", "炉", listOf("铜炉", "铜炉"))))
        val ready = state as RelichuntState.Ready
        assertEquals(1, ready.candidates.single().hitCount)
    }

    @Test
    fun `candidate carries first position`() {
        val h = host()
        val state = h.hunt("案上铜炉", listOf(ClueSpec("e1", "炉", listOf("铜炉"))))
        val ready = state as RelichuntState.Ready
        assertEquals(2, ready.candidates.single().firstPosition)
    }

    @Test
    fun `word at head keeps position zero`() {
        val h = host()
        val state = h.hunt("玉杯在案", listOf(ClueSpec("f1", "杯", listOf("玉杯"))))
        val ready = state as RelichuntState.Ready
        assertEquals(0, ready.candidates.single().firstPosition)
    }

    @Test
    fun `first position is earliest matched word`() {
        val h = host()
        val state = h.hunt("后段出现铜炉前段有玉杯", listOf(
            ClueSpec("g1", "杂", listOf("铜炉", "玉杯")),
        ))
        val ready = state as RelichuntState.Ready
        assertEquals(4, ready.candidates.single().firstPosition)
    }

    @Test
    fun `empty text yields Empty`() {
        val h = host()
        val state = h.hunt("", listOf(ClueSpec("h1", "炉", listOf("炉"))))
        assertTrue(state is RelichuntState.Empty)
    }

    @Test
    fun `empty clue list yields Empty`() {
        val h = host()
        val state = h.hunt("一段正文", emptyList())
        assertTrue(state is RelichuntState.Empty)
    }

    @Test
    fun `identical count and position marked as tie`() {
        val h = host()
        val state = h.hunt("玉杯", listOf(
            ClueSpec("i1", "杯甲", listOf("玉杯")),
            ClueSpec("i2", "杯乙", listOf("玉杯")),
        ))
        val degraded = state as RelichuntState.Degraded
        assertEquals(1, degraded.ties)
        assertEquals(2, degraded.candidates.size)
    }

    @Test
    fun `blank clue id yields Failed`() {
        val h = host()
        val state = h.hunt("正文", listOf(ClueSpec("", "炉", listOf("炉"))))
        val failed = state as RelichuntState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank clue word yields Failed`() {
        val h = host()
        val state = h.hunt("正文", listOf(ClueSpec("j1", "炉", listOf("  "))))
        assertTrue(state is RelichuntState.Failed)
    }

    @Test
    fun `empty words list yields Failed`() {
        val h = host()
        val state = h.hunt("正文", listOf(ClueSpec("k1", "炉", emptyList())))
        assertTrue(state is RelichuntState.Failed)
    }

    @Test
    fun `duplicate clue id yields Degraded`() {
        val h = host()
        val state = h.hunt("铜炉", listOf(
            ClueSpec("l1", "炉甲", listOf("铜炉")),
            ClueSpec("l1", "炉乙", listOf("铜炉")),
        ))
        val degraded = state as RelichuntState.Degraded
        assertEquals(1, degraded.duplicates)
        assertEquals(1, degraded.candidates.size)
    }

    @Test
    fun `stats snapshot accumulates hunts and misses`() {
        val h = host()
        h.hunt("铜炉", listOf(ClueSpec("m1", "炉", listOf("铜炉"))))
        h.hunt("正文", listOf(ClueSpec("m1", "炉", listOf("宝剑"))))
        val snap = h.stats().snapshot()
        assertEquals(2, snap.hunts)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.misses)
    }
}
