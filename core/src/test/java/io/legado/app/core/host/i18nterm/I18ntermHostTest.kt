package io.legado.app.core.host.i18nterm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** i18nterm 术语一致性纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class I18ntermHostTest {

    @Test
    fun `consistent terms land ready with no conflicts`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry(" Dao ", "道"), TermEntry("De", "德"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(TermStage.Ready, h.stage)
        assertTrue(h.state.conflicts.isEmpty())
        assertEquals(2, h.state.totalEntries)
    }

    @Test
    fun `one term two translations records conflict`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry("spirit", "神"), TermEntry("spirit", "灵"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(TermStage.Degraded, h.stage)
        assertEquals(1, h.state.conflicts.size)
        assertEquals(2, h.state.conflicts.first().count)
        assertEquals(listOf("神", "灵"), h.state.conflicts.first().variants)
    }

    @Test
    fun `multiple conflict groups all listed`() {
        val h = I18ntermHost()
        val entries = listOf(
            TermEntry("sky", "天"),
            TermEntry("sky", "苍穹"),
            TermEntry("earth", "地"),
            TermEntry("earth", "土壤"),
        )
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(2, h.state.conflicts.size)
        assertEquals(4, h.stats.conflictEntries)
    }

    @Test
    fun `source whitespace and case do not split group`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry(" Book ", "卷"), TermEntry("book", "册"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(1, h.state.conflicts.size)
        assertEquals("book", h.state.conflicts.first().source)
    }

    @Test
    fun `translation case difference counts as same variant`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry("name", "Ming"), TermEntry("name", "ming"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(TermStage.Ready, h.stage)
        assertTrue(h.state.conflicts.isEmpty())
    }

    @Test
    fun `blank source fails`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry("   ", "译"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(TermStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `empty entries lands empty`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(emptyList(), 1000L))
        assertEquals(TermStage.Empty, h.stage)
        assertEquals(0, h.state.totalEntries)
    }

    @Test
    fun `single consistent entry ready`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("heart", "心")), 1000L))
        assertEquals(TermStage.Ready, h.stage)
        assertEquals(1, h.state.totalEntries)
    }

    @Test
    fun `variant order preserves first appearance`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry("river", "川"), TermEntry("river", "河"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        assertEquals(listOf("川", "河"), h.state.conflicts.first().variants)
    }

    @Test
    fun `checked count accumulates across batches`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("a", "甲")), 1000L))
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("b", "乙"), TermEntry("c", "丙")), 1000L))
        assertEquals(3, h.stats.checkedCount)
    }

    @Test
    fun `reset returns to empty and keeps stats`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("a", "甲")), 1000L))
        h.dispatch(I18ntermEvent.Reset)
        assertEquals(TermStage.Empty, h.stage)
        assertEquals(0L, h.state.nowMs)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = I18ntermHost()
        val entries = listOf(TermEntry("x", "甲"), TermEntry("x", "乙"))
        h.dispatch(I18ntermEvent.Check(entries, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["conflictGroups"])
        assertEquals(2, snap["conflictEntries"])
        assertTrue(TermStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later check`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("  ", "译")), 1000L))
        val before = h.stats.rejectedCount
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("a", "甲")), 2000L))
        assertEquals(TermStage.Failed, h.stage)
        assertEquals(before + 1, h.stats.rejectedCount)
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `empty entries then check recovers ready`() {
        val h = I18ntermHost()
        h.dispatch(I18ntermEvent.Check(emptyList(), 1000L))
        h.dispatch(I18ntermEvent.Check(listOf(TermEntry("a", "甲")), 2000L))
        assertEquals(TermStage.Ready, h.stage)
        assertEquals(1, h.state.totalEntries)
        assertEquals(2000L, h.state.nowMs)
    }
}
