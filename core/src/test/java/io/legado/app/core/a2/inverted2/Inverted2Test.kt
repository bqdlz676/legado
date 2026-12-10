package io.legado.app.core.a2.inverted2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 倒排构建 / 集合求交求并 / 统计对账单测：锁定词频合并、空词跳过、指针归并、
 * 有序去重、空集兜底与快照对账。纯 JVM，仅 junit 与同包类型。
 */
class Inverted2Test {

    private fun fixture(): BuildResult = PostingBuilder.build(
        documents = listOf(
            DocTerms("d1", listOf("春", "花", "春")),
            DocTerms("d2", listOf("春", "月")),
            DocTerms("d3", listOf("", "  ")),
        ),
    )

    @Test
    fun `build maps each term to its documents`() {
        // 断言①：每个词下挂出现过它的文档，词表与文档表均可回源。
        val result = fixture()
        assertEquals(setOf("春", "花", "月"), result.postings.keys)
        assertEquals(listOf("d1", "d2"), result.postings["春"]!!.map { it.docId })
        assertEquals(listOf("d1"), result.postings["花"]!!.map { it.docId })
    }

    @Test
    fun `repeated term in same document merges frequency and dup`() {
        // 断言②：同词同文档重复出现合并词频为 2，dup 计数 +1，不新增条目。
        val result = fixture()
        val entry = result.postings["春"]!!.first { it.docId == "d1" }
        assertEquals(2, entry.freq)
        assertEquals(1, result.dupCount)
        assertEquals(2, result.postings["春"]!!.size)
    }

    @Test
    fun `blank term is invalid and skipped`() {
        // 断言③：空串与纯空白词判 invalid 跳过，不进倒排表并计入 invalid。
        val result = fixture()
        assertEquals(2, result.invalidCount)
        assertFalse(result.postings.containsKey(""))
        assertFalse(result.postings.containsKey("  "))
    }

    @Test
    fun `same term in different documents both listed`() {
        // 断言④：同一词出现在两篇文档，两条目分别保留，词频各为 1。
        val result = fixture()
        val chun = result.postings["春"]!!
        assertEquals(1, chun.first { it.docId == "d2" }.freq)
        assertEquals(2, chun.size)
    }

    @Test
    fun `blank document id skipped as invalid`() {
        // 断言⑤：文档标识为空白整篇跳过，计入 invalid，不污染任何词条。
        val result = PostingBuilder.build(
            listOf(DocTerms("  ", listOf("春")), DocTerms("d9", listOf("春"))),
        )
        assertEquals(1, result.invalidCount)
        assertEquals(1, result.docCount)
        assertEquals(listOf("d9"), result.postings["春"]!!.map { it.docId })
    }

    @Test
    fun `intersect keeps common documents`() {
        // 断言⑥：两表共有文档保留，只出现在单边的文档剔除。
        val result = PostingSet.intersect(listOf(listOf("d1", "d2"), listOf("d2", "d3")))
        assertEquals(listOf("d2"), result.docIds)
        assertFalse(result.empty)
        assertTrue(result.sorted)
    }

    @Test
    fun `intersect with any empty posting returns empty`() {
        // 断言⑦：任一倒排表为空，求交判 empty 返回空集。
        val result = PostingSet.intersect(listOf(listOf("d1", "d2"), emptyList()))
        assertTrue(result.empty)
        assertTrue(result.docIds.isEmpty())
        assertFalse(result.sorted)
    }

    @Test
    fun `intersect result is sorted ascending`() {
        // 断言⑧：求交结果按标识升序，不保留入参原始次序。
        val result = PostingSet.intersect(
            listOf(listOf("c", "a", "b"), listOf("b", "a", "c")),
        )
        assertEquals(listOf("a", "b", "c"), result.docIds)
    }

    @Test
    fun `union merges and deduplicates documents`() {
        // 断言⑨：求并合并两表并去重，重复文档只留一条。
        val result = PostingSet.union(listOf(listOf("d1", "d2"), listOf("d2", "d3")))
        assertEquals(listOf("d1", "d2", "d3"), result.docIds)
        assertFalse(result.empty)
        assertTrue(result.sorted)
    }

    @Test
    fun `union of all empty postings returns empty`() {
        // 断言⑩：全部倒排表为空，求并判 empty；空表只作跳过不拖垮合集。
        val result = PostingSet.union(listOf(emptyList(), emptyList()))
        assertTrue(result.empty)
        assertTrue(result.docIds.isEmpty())
    }

    @Test
    fun `stats reconcile terms docs average length dup invalid`() {
        // 断言⑪：一轮构建后词条数、文档数、平均倒排长度、dup 与 invalid 逐项对账。
        val recorder = InvertedStatsRecorder()
        recorder.recordBuild(fixture())
        val stats = recorder.snapshot()
        assertEquals(3, stats.termCount)
        assertEquals(3, stats.docCount)
        assertEquals(4.0 / 3.0, stats.avgPostingLength, 1e-9)
        assertEquals(1, stats.dupCount)
        assertEquals(2, stats.invalidCount)
    }

    @Test
    fun `empty build yields zero snapshot`() {
        // 断言⑫：无文档构建快照全归零；无词条时平均长度为 0，不走除法。
        val stats = InvertedStatsRecorder().snapshot()
        assertEquals(InvertedStats.Empty, stats)
        assertEquals(0, stats.termCount)
        assertEquals(0.0, stats.avgPostingLength, 1e-9)
    }

    @Test
    fun `recorder counts empty and sorted set results`() {
        // 断言⑬：一轮非空有序结果记 sorted，一轮空结果记 empty，两类计数分开。
        val recorder = InvertedStatsRecorder()
        recorder.recordSet(PostingSet.intersect(listOf(listOf("a"), listOf("a"))))
        recorder.recordSet(PostingSet.intersect(listOf(listOf("a"), emptyList())))
        val stats = recorder.snapshot()
        assertEquals(1, stats.sortedCount)
        assertEquals(1, stats.emptyCount)
    }

    @Test
    fun `unsorted inputs still yield sorted intersect output`() {
        // 断言⑭：入参次序混乱时，内部排序后归并，输出仍升序去重。
        val result = PostingSet.intersect(listOf(listOf("b", "a", "d"), listOf("d", "a", "c")))
        assertEquals(listOf("a", "d"), result.docIds)
    }
}
