package io.legado.app.core.prefetch.report

import io.legado.app.core.prefetch.plan.PrefetchTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReuseTrimTest {

    private fun task(chapter: Int, bytes: Long = 10L) =
        PrefetchTask(chapter = chapter, priority = 0, estimatedBytes = bytes)

    @Test
    fun `report builder aggregates three fields`() {
        val tasks = listOf(task(1, 10L), task(2, 20L), task(3, 5L))
        val report = ReportBuilder.build(tasks, skipped = 4)
        assertEquals(3, report.tasks)
        assertEquals(35L, report.totalBytes)
        assertEquals(4, report.skipped)
    }

    @Test
    fun `empty report totals zero`() {
        val report = ReportBuilder.build(emptyList(), skipped = 0)
        assertEquals(0, report.tasks)
        assertEquals(0L, report.totalBytes)
        assertEquals(0, report.skipped)
    }

    @Test
    fun `reuse hit detects cached chapter`() {
        val cached = setOf(2, 5)
        assertTrue(ReuseCheck.hit(2, cached))
        assertTrue(ReuseCheck.hit(5, cached))
        assertFalse(ReuseCheck.hit(1, cached))
        assertFalse(ReuseCheck.hit(0, cached))
    }

    @Test
    fun `drop removes cached chapters keeping order`() {
        val tasks = listOf(task(1), task(2), task(3), task(5), task(7))
        val trimmed = ReuseTrim.drop(tasks, cached = setOf(2, 5))
        assertEquals(listOf(1, 3, 7), trimmed.map { it.chapter })
        assertEquals(3, trimmed.size)
    }

    @Test
    fun `drop keeps all when nothing cached`() {
        val tasks = listOf(task(1), task(2))
        val trimmed = ReuseTrim.drop(tasks, cached = emptySet())
        assertEquals(2, trimmed.size)
        assertEquals(listOf(1, 2), trimmed.map { it.chapter })
    }

    @Test
    fun `drop yields empty when all cached`() {
        val tasks = listOf(task(1), task(2))
        val trimmed = ReuseTrim.drop(tasks, cached = setOf(1, 2))
        assertTrue(trimmed.isEmpty())
        assertEquals(0, trimmed.size)
    }
}
