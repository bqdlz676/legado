package io.legado.app.core.host.loremerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 交叉引用合并单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LoremergeHostTest {

    private fun host() = LoremergeHost()

    @Test
    fun `same event same title merged with both sources kept`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "赤壁之战", "三国志"),
            MergeRecord("r2", "e1", "赤壁之战", "资治通鉴"),
        ), 1000L)
        val ready = state as LoremergeState.Ready
        assertEquals(1, ready.groups.size)
        val group = ready.groups.single()
        assertEquals(listOf("赤壁之战"), group.titles)
        assertEquals(listOf("三国志", "资治通鉴"), group.sources)
        assertFalse(group.conflicting)
    }

    @Test
    fun `same event conflicting titles marks group degraded`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "赤壁之战", "三国志"),
            MergeRecord("r2", "e1", "乌林之役", "资治通鉴"),
        ), 2000L)
        val degraded = state as LoremergeState.Degraded
        assertEquals(1, degraded.conflicts)
        val group = degraded.groups.single()
        assertTrue(group.conflicting)
        assertEquals(listOf("赤壁之战", "乌林之役"), group.titles)
    }

    @Test
    fun `two event keys split into two groups`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "事件甲", "史一"),
            MergeRecord("r2", "e2", "事件乙", "史二"),
        ), 3000L)
        val ready = state as LoremergeState.Ready
        assertEquals(2, ready.groups.size)
    }

    @Test
    fun `sources kept in first appearance order`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "同题", "乙书"),
            MergeRecord("r2", "e1", "同题", "甲书"),
        ), 4000L)
        val ready = state as LoremergeState.Ready
        assertEquals(listOf("乙书", "甲书"), ready.groups.single().sources)
    }

    @Test
    fun `repeated source dedupes`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "同题", "三国志"),
            MergeRecord("r2", "e1", "同题", "三国志"),
        ), 5000L)
        val ready = state as LoremergeState.Ready
        assertEquals(listOf("三国志"), ready.groups.single().sources)
    }

    @Test
    fun `one conflict and one clean group counted separately`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "甲题", "史一"),
            MergeRecord("r2", "e1", "乙题", "史二"),
            MergeRecord("r3", "e2", "丙题", "史三"),
        ), 6000L)
        val degraded = state as LoremergeState.Degraded
        assertEquals(2, degraded.groups.size)
        assertEquals(1, degraded.conflicts)
    }

    @Test
    fun `empty record list yields Empty`() {
        val h = host()
        val state = h.merge(emptyList(), 7000L)
        assertTrue(state is LoremergeState.Empty)
    }

    @Test
    fun `blank record id yields Failed`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("", "e1", "同题", "史一"),
        ), 8000L)
        val failed = state as LoremergeState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank event key yields Failed`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "  ", "同题", "史一"),
        ), 9000L)
        assertTrue(state is LoremergeState.Failed)
    }

    @Test
    fun `blank title yields Failed`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "", "史一"),
        ), 10000L)
        assertTrue(state is LoremergeState.Failed)
    }

    @Test
    fun `blank source yields Failed`() {
        val h = host()
        val state = h.merge(listOf(
            MergeRecord("r1", "e1", "同题", ""),
        ), 11000L)
        assertTrue(state is LoremergeState.Failed)
    }

    @Test
    fun `stats snapshot accumulates probes emitted conflicts and misses`() {
        val h = host()
        h.merge(listOf(
            MergeRecord("r1", "e1", "甲题", "史一"),
            MergeRecord("r2", "e1", "乙题", "史二"),
        ), 12000L)
        h.merge(emptyList(), 13000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.conflicts)
        assertEquals(1, snap.misses)
        assertEquals(13000L, snap.lastMs)
    }

    @Test
    fun `stage maps Degraded after conflict`() {
        val h = host()
        h.merge(listOf(
            MergeRecord("r1", "e1", "甲题", "史一"),
            MergeRecord("r2", "e1", "乙题", "史二"),
        ), 14000L)
        assertEquals(LoremergeStage.Degraded, h.stage())
    }
}
