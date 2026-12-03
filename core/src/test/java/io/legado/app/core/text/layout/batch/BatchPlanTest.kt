package io.legado.app.core.text.layout.batch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批切分与结果分类单测：半开区间、批大小收口、空书、空文本判 EMPTY_TEXT。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。每条用例标注「改坏哪条规则会让它红」。
 */
class BatchPlanTest {

    /** ① 切批起止章序正确：10 章、批大小 3，四段半开区间无重叠无空档。 */
    @Test
    fun `plan splits half-open chapter ranges in order`() {
        val plan = BatchPlan.of(totalChapters = 10, rawBatchSize = 3)

        assertEquals(10, plan.totalChapters)
        assertEquals(3, plan.batchSize)
        assertEquals(4, plan.batches.size)

        val expected = listOf(0 to 3, 3 to 6, 6 to 9, 9 to 10)
        plan.batches.forEachIndexed { index, batch ->
            assertEquals(index, batch.batchIndex)
            assertEquals(expected[index].first, batch.startChapter)
            assertEquals(expected[index].second, batch.endChapter)
        }
        assertEquals(3, plan.batches[0].chapterCount)
        assertEquals(1, plan.batches[3].chapterCount)
    }

    /** ② 批大小 0 与负数收口为 1：每批一章，批数等于总章数。 */
    @Test
    fun `batch size non-positive coerces to one`() {
        val zero = BatchPlan.of(totalChapters = 5, rawBatchSize = 0)
        assertEquals(1, zero.batchSize)
        assertEquals(5, zero.batches.size)
        zero.batches.forEach { assertEquals(1, it.chapterCount) }

        val negative = BatchPlan.of(totalChapters = 5, rawBatchSize = -4)
        assertEquals(1, negative.batchSize)
        assertEquals(5, negative.batches.size)
    }

    /** ③ 总章数 0（及负数）给空批列表：不抛、不除零。 */
    @Test
    fun `zero or negative chapters gives empty batches`() {
        val empty = BatchPlan.of(totalChapters = 0, rawBatchSize = 3)
        assertEquals(0, empty.totalChapters)
        assertTrue(empty.batches.isEmpty())

        val negative = BatchPlan.of(totalChapters = -7, rawBatchSize = 3)
        assertEquals(0, negative.totalChapters)
        assertTrue(negative.batches.isEmpty())
    }

    /** ⑨ 空文本（含空白串 / null）判 EMPTY_TEXT；非空给成功并回填行数页数。 */
    @Test
    fun `blank text classifies as empty text failure`() {
        val blank = BatchResult.classify(chapterIndex = 0, text = "   ", lines = 0, pages = 0)
        assertTrue(blank.failed)
        assertEquals(BatchReason.EMPTY_TEXT, blank.reason)
        assertNull(blank.lines)
        assertNull(blank.pages)

        val nullText = BatchResult.classify(chapterIndex = 1, text = null, lines = 0, pages = 0)
        assertEquals(BatchReason.EMPTY_TEXT, nullText.reason)

        val prose = BatchResult.classify(chapterIndex = 2, text = "正文一段", lines = 9, pages = 2)
        assertTrue(prose.ok)
        assertEquals(9, prose.lines)
        assertEquals(2, prose.pages)
        assertNull(prose.reason)
    }

    /** 失败结果四类原因可构造；失败侧行数 / 页数恒为 null。 */
    @Test
    fun `failure result carries reason and null metrics`() {
        val timeout = BatchResult.failure(chapterIndex = 3, reason = BatchReason.TIMEOUT)
        assertTrue(timeout.failed)
        assertEquals(BatchReason.TIMEOUT, timeout.reason)
        assertNull(timeout.lines)
        assertNull(timeout.pages)

        val overflow = BatchResult.failure(chapterIndex = 4, reason = BatchReason.OVERFLOW)
        assertEquals(BatchReason.OVERFLOW, overflow.reason)

        val unknown = BatchResult.failure(chapterIndex = 5, reason = BatchReason.UNKNOWN)
        assertEquals(BatchReason.UNKNOWN, unknown.reason)
    }
}
