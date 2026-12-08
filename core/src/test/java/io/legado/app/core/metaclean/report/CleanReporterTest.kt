package io.legado.app.core.metaclean.report

import io.legado.app.core.metaclean.dedupe.MetaConflict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * report 子包验收：报告渲染、配额闸门、干跑截断。
 */
class CleanReporterTest {

    private fun report(): CleanReport {
        val conflicts = listOf(
            MetaConflict("author", listOf("甲", "乙")),
            MetaConflict("category", listOf("文"))
        )
        return CleanReport(cleaned = 12, merged = 3, conflicts = conflicts, skipped = 2, builtAtMs = 1700000000000L)
    }

    @Test
    fun `render contains cleaned line`() {
        assertTrue(CleanReporter.render(report()).any { it == "cleaned: 12" })
    }

    @Test
    fun `render contains merged line`() {
        assertTrue(CleanReporter.render(report()).any { it == "merged: 3" })
    }

    @Test
    fun `render contains skipped line`() {
        assertTrue(CleanReporter.render(report()).any { it == "skipped: 2" })
    }

    @Test
    fun `render contains builtAtMs line`() {
        assertTrue(CleanReporter.render(report()).any { it == "builtAtMs: 1700000000000" })
    }

    @Test
    fun `render contains conflicts count line`() {
        assertTrue(CleanReporter.render(report()).any { it == "conflicts: 2" })
    }

    @Test
    fun `conflict line carries candidate count`() {
        val line = CleanReporter.render(report()).first { it.startsWith("conflict: author") }
        assertTrue(line.contains("2 candidates"))
    }

    @Test
    fun `conflict line joins values`() {
        val line = CleanReporter.render(report()).first { it.startsWith("conflict: author") }
        assertTrue(line.contains("甲、乙"))
    }

    @Test
    fun `render line count is stable`() {
        // 5 行汇总 + 2 行冲突明细
        assertEquals(7, CleanReporter.render(report()).size)
    }

    @Test
    fun `quota zero means unlimited`() {
        assertFalse(CleanQuota.shouldStop(100, 0))
    }

    @Test
    fun `negative quota means unlimited`() {
        assertFalse(CleanQuota.shouldStop(100, -1))
    }

    @Test
    fun `quota stops when processed reaches quota`() {
        assertTrue(CleanQuota.shouldStop(5, 5))
    }

    @Test
    fun `quota does not stop below quota`() {
        assertFalse(CleanQuota.shouldStop(4, 5))
    }

    @Test
    fun `dry run truncates wouldClean to limit`() {
        val plan = CleanDryRun.plan(report(), 1)
        assertEquals(1, plan.wouldClean.size)
    }

    @Test
    fun `dry run truncates wouldMerge to limit`() {
        val plan = CleanDryRun.plan(report(), 1)
        assertEquals(1, plan.wouldMerge.size)
    }

    @Test
    fun `dry run label retains total count`() {
        val plan = CleanDryRun.plan(report(), 1)
        assertTrue(plan.wouldClean.first().contains("total 12"))
        assertTrue(plan.wouldMerge.first().contains("total 3"))
    }

    @Test
    fun `dry run unlimited limit keeps all`() {
        val plan = CleanDryRun.plan(report(), 0)
        assertEquals(2, plan.wouldClean.size)
        assertEquals(2, plan.wouldMerge.size)
    }

    @Test
    fun `plan does not mutate report counts`() {
        val r = report()
        CleanDryRun.plan(r, 1)
        assertEquals(12, r.cleaned)
        assertEquals(3, r.merged)
    }
}
