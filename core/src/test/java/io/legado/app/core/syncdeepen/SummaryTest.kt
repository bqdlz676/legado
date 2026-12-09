package io.legado.app.core.syncdeepen

import io.legado.app.core.syncdeepen.summary.DiffCategory
import io.legado.app.core.syncdeepen.summary.DiffEntry
import io.legado.app.core.syncdeepen.summary.DiffSummarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * syncdeepen/summary 单测（纯 JVM，只用 org.junit）。
 * 覆盖：三类计数归集、条目数差、空差「已是最新」、人读摘要措辞、零条目级变更但总数不等、
 * 缺类别归 0、负总数拒绝、删除独立计数、两侧数字落文案、远端多 / 本地多措辞。
 */
class SummaryTest {

    private fun entry(id: String, category: DiffCategory) = DiffEntry(id, category)

    @Test
    fun `三类变更计数归集且合计对齐`() {
        val entries = listOf(
            entry("a", DiffCategory.Added),
            entry("b", DiffCategory.Added),
            entry("c", DiffCategory.Updated),
            entry("d", DiffCategory.Deleted),
        )
        val summary = DiffSummarizer.summarize(entries, localTotal = 10, remoteTotal = 12)
        assertEquals(2, summary.counts.added)
        assertEquals(1, summary.counts.updated)
        assertEquals(1, summary.counts.deleted)
        assertEquals(4, summary.counts.totalChanged)
    }

    @Test
    fun `远端减本地条目数差为正`() {
        val summary = DiffSummarizer.summarize(emptyList(), localTotal = 10, remoteTotal = 12)
        assertEquals(2, summary.counts.localRemoteDelta)
    }

    @Test
    fun `空差摘要固定为已是最新`() {
        val summary = DiffSummarizer.summarize(emptyList(), localTotal = 5, remoteTotal = 5)
        assertTrue(summary.upToDate)
        assertEquals("已是最新", summary.text)
    }

    @Test
    fun `非最新摘要包含新增措辞`() {
        val entries = listOf(entry("a", DiffCategory.Added))
        val summary = DiffSummarizer.summarize(entries, localTotal = 4, remoteTotal = 5)
        assertFalse(summary.upToDate)
        assertTrue(summary.text.contains("新增 1"))
    }

    @Test
    fun `零条目级变更但总数不等不算最新`() {
        val summary = DiffSummarizer.summarize(emptyList(), localTotal = 4, remoteTotal = 5)
        assertFalse(summary.upToDate)
        assertTrue(summary.text.contains("无条目级变更"))
    }

    @Test
    fun `缺类别计数归 0 不抛缺键`() {
        val entries = listOf(entry("a", DiffCategory.Deleted))
        val summary = DiffSummarizer.summarize(entries, localTotal = 3, remoteTotal = 2)
        assertEquals(0, summary.counts.added)
        assertEquals(0, summary.counts.updated)
        assertEquals(1, summary.counts.deleted)
    }

    @Test
    fun `条目总数为负构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            DiffSummarizer.summarize(emptyList(), localTotal = -1, remoteTotal = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DiffSummarizer.summarize(emptyList(), localTotal = 0, remoteTotal = -2)
        }
    }

    @Test
    fun `删除计数独立于新增更新`() {
        val entries = listOf(entry("x", DiffCategory.Deleted), entry("y", DiffCategory.Deleted))
        val summary = DiffSummarizer.summarize(entries, localTotal = 5, remoteTotal = 3)
        assertEquals(2, summary.counts.deleted)
        assertEquals(-2, summary.counts.localRemoteDelta)
    }

    @Test
    fun `摘要文案落两侧条目数字`() {
        val entries = listOf(entry("a", DiffCategory.Updated))
        val summary = DiffSummarizer.summarize(entries, localTotal = 4, remoteTotal = 5)
        assertTrue(summary.text.contains("本地 4"))
        assertTrue(summary.text.contains("远端 5"))
    }

    @Test
    fun `远端多条目差文案`() {
        val summary = DiffSummarizer.summarize(emptyList(), localTotal = 4, remoteTotal = 7)
        assertTrue(summary.text.contains("远端多 3"))
    }

    @Test
    fun `本地多条目差文案`() {
        val summary = DiffSummarizer.summarize(emptyList(), localTotal = 7, remoteTotal = 4)
        assertTrue(summary.text.contains("本地多 3"))
    }
}
