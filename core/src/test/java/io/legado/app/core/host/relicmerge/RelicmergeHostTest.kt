package io.legado.app.core.host.relicmerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同名器物归并单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RelicmergeHostTest {

    private fun host() = RelicmergeHost()

    @Test
    fun `same name records merged with summed source count`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "铜炉", 2),
            MergeRecord("r2", "铜炉", 3),
        ))
        val ready = state as RelicmergeState.Ready
        assertEquals(1, ready.groups.size)
        assertEquals(5, ready.groups.single().sourceCount)
    }

    @Test
    fun `variant characters normalize into one group`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("v1", "歌臺", 2),
            MergeRecord("v2", "歌台", 3),
        ))
        val ready = state as RelicmergeState.Ready
        assertEquals(1, ready.groups.size)
        assertEquals(5, ready.groups.single().sourceCount)
    }

    @Test
    fun `leading modifier stripped before grouping`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("m1", "古鼎", 1),
            MergeRecord("m2", "鼎", 2),
        ))
        val degraded = state as RelicmergeState.Degraded
        assertEquals(1, degraded.modifierMerged)
        assertEquals(3, degraded.groups.single().sourceCount)
    }

    @Test
    fun `members keep distinct names in first appearance order`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "铜炉", 1),
            MergeRecord("r2", "铜炉", 1),
            MergeRecord("r3", "古铜炉", 1),
        ))
        val degraded = state as RelicmergeState.Degraded
        assertEquals(listOf("铜炉", "古铜炉"), degraded.groups.first().members)
    }

    @Test
    fun `canonical name is first raw name`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "旧玉杯", 1),
            MergeRecord("r2", "玉杯", 1),
        ))
        val degraded = state as RelicmergeState.Degraded
        assertEquals("旧玉杯", degraded.groups.single().canonicalName)
    }

    @Test
    fun `three records split into two groups`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "铜炉", 1),
            MergeRecord("r2", "玉杯", 1),
            MergeRecord("r3", "铜炉", 1),
        ))
        val ready = state as RelicmergeState.Ready
        assertEquals(2, ready.groups.size)
    }

    @Test
    fun `single record stays one group`() {
        val h = host()
        val state = h.merge(listOf(MergeRecord("r1", "木简", 4)))
        val ready = state as RelicmergeState.Ready
        assertEquals(1, ready.groups.size)
        assertEquals(4, ready.groups.single().sourceCount)
    }

    @Test
    fun `empty record list yields Empty`() {
        val h = host()
        val state = h.merge(emptyList())
        assertTrue(state is RelicmergeState.Empty)
    }

    @Test
    fun `zero source count kept in sum`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "石砚", 0),
            MergeRecord("r2", "石砚", 2),
        ))
        val ready = state as RelicmergeState.Ready
        assertEquals(2, ready.groups.single().sourceCount)
    }

    @Test
    fun `blank record id yields Failed`() {
        val h = host()
        val state = h.merge(listOf(MergeRecord("", "铜炉", 1)))
        val failed = state as RelicmergeState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank raw name yields Failed`() {
        val h = host()
        val state = h.merge(listOf(MergeRecord("r1", "  ", 1)))
        assertTrue(state is RelicmergeState.Failed)
    }

    @Test
    fun `negative source count yields Failed`() {
        val h = host()
        val state = h.merge(listOf(MergeRecord("r1", "铜炉", -1)))
        assertTrue(state is RelicmergeState.Failed)
    }

    @Test
    fun `variant only merge does not mark degraded`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("v1", "瓷鉢", 1),
            MergeRecord("v2", "瓷钵", 1),
        ))
        assertTrue(state is RelicmergeState.Ready)
    }

    @Test
    fun `stats snapshot accumulates merges and misses`() {
        val h = host()
        h.merge(listOf(MergeRecord("r1", "铜炉", 1)))
        h.merge(emptyList())
        val snap = h.stats().snapshot()
        assertEquals(2, snap.merges)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.misses)
    }

    @Test
    fun `stage maps Empty after no records`() {
        val h = host()
        h.merge(emptyList())
        assertEquals(RelicmergeStage.Empty, h.stage())
    }
}
