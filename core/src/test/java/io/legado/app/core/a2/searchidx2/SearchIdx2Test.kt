package io.legado.app.core.a2.searchidx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 倒排索引单测：锁定字→位置映射、同字多次出现递增、空白不入表、上限截断标 truncated、
 * 空文本 emptyInput、差分解码闭环、回退与负首项判 corrupt、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class SearchIdx2Test {

    /** 取非空建表结果；EmptyInput 直接让断言失败。 */
    private fun builtOf(result: DocBuildResult): DocBuildResult.Built =
        requireNotNull(result as? DocBuildResult.Built)

    private fun postingOf(result: DocBuildResult.Built, term: String): TermPosting =
        result.postings.first { it.term == term }

    @Test
    fun `single term maps to character index`() {
        // 断言①：「春秋」二字分别落到下标 0 与 1；字键为单字符。
        val built = builtOf(InvertedIndex.buildDocument("春秋", maxPosting = 10))
        assertEquals(listOf("春", "秋"), built.postings.map { it.term })
        assertEquals(listOf(0), postingOf(built, "春").positions)
        assertEquals(listOf(1), postingOf(built, "秋").positions)
    }

    @Test
    fun `repeated term positions stay increasing`() {
        // 断言②：同字多次出现，位置按阅读顺序递增记录；「桃桃花」中「桃」在下标 0 与 1（0 基原始下标）。
        val built = builtOf(InvertedIndex.buildDocument("桃桃花", maxPosting = 10))
        assertEquals(listOf(0, 1), postingOf(built, "桃").positions)
    }

    @Test
    fun `whitespace characters are not indexed`() {
        // 断言③：空格与制表符不入倒排表；「春」位置跳过空白计数。
        val built = builtOf(InvertedIndex.buildDocument("春 秋\t冬", maxPosting = 10))
        assertEquals(listOf("春", "秋", "冬"), built.postings.map { it.term })
        assertEquals(listOf(2), postingOf(built, "秋").positions)
    }

    @Test
    fun `posting over limit is truncated and marked`() {
        // 断言④：某字位置数超过上限，只留前 limit 个并标 truncated；文档级 truncated 为 true。
        val built = builtOf(InvertedIndex.buildDocument("甲甲甲甲甲", maxPosting = 3))
        val posting = postingOf(built, "甲")
        assertEquals(listOf(0, 1, 2), posting.positions)
        assertTrue(posting.truncated)
        assertTrue(built.truncated)
    }

    @Test
    fun `posting within limit is not truncated`() {
        // 断言⑤：位置数未超上限，完整保留，truncated 为 false。
        val built = builtOf(InvertedIndex.buildDocument("甲乙", maxPosting = 3))
        assertFalse(built.truncated)
        assertFalse(postingOf(built, "甲").truncated)
    }

    @Test
    fun `blank document is empty input`() {
        // 断言⑥：空串判 EmptyInput，不产生词项。
        assertTrue(InvertedIndex.buildDocument("", maxPosting = 10) is DocBuildResult.EmptyInput)
    }

    @Test
    fun `whitespace document is empty input`() {
        // 断言⑦：纯空白文档同判 EmptyInput；堵住上游用空白文本冒充有内容文档。
        assertTrue(InvertedIndex.buildDocument("   \t\n", maxPosting = 10) is DocBuildResult.EmptyInput)
    }

    @Test
    fun `limit below one does not truncate`() {
        // 断言⑧：上限小于 1 视为未设上限，合法索引不被清空；五条位置全保留。
        val built = builtOf(InvertedIndex.buildDocument("甲甲甲甲甲", maxPosting = 0))
        assertEquals(5, postingOf(built, "甲").positions.size)
        assertFalse(built.truncated)
    }

    @Test
    fun `batch build keeps per document positions independent`() {
        // 断言⑨：批量建表逐文档独立，位置下标不跨文档累加；两份结果各自对账。
        val results = InvertedIndex.buildAll(listOf("甲乙", "乙丙"), maxPosting = 10)
        assertEquals(2, results.size)
        val first = builtOf(results[0])
        val second = builtOf(results[1])
        assertEquals(listOf(0), postingOf(first, "甲").positions)
        assertEquals(listOf(1), postingOf(second, "丙").positions)
    }

    @Test
    fun `encode decode round trip restores positions`() {
        // 断言⑩：差分编码再解码，位置列表闭环一致；编码可逆是压缩的基本口径。
        val positions = listOf(0, 3, 7, 7, 12)
        val code = PostingCoder.encode(positions)
        val decoded = PostingCoder.decode(code) as DecodeOutcome.Decoded
        assertEquals(positions, decoded.positions)
    }

    @Test
    fun `encode keeps first absolute and following deltas`() {
        // 断言⑪：首项为绝对位置，其后为相邻差分；[0,3,7] 编码为 [0,3,4]。
        assertEquals(listOf(0, 3, 4), PostingCoder.encode(listOf(0, 3, 7)))
    }

    @Test
    fun `decode rejects negative delta rollback as corrupt`() {
        // 断言⑫：差分使位置回退判 Corrupt 返空，不把坏位置还原进结果。
        val outcome = PostingCoder.decode(listOf(10, -5))
        assertTrue(outcome is DecodeOutcome.Corrupt)
        assertTrue((outcome as DecodeOutcome.Corrupt).reason.isNotEmpty())
    }

    @Test
    fun `decode rejects negative first position as corrupt`() {
        // 断言⑬：首项位置为负判 Corrupt；负位置不构成合法锚点。
        assertTrue(PostingCoder.decode(listOf(-3)) is DecodeOutcome.Corrupt)
    }

    @Test
    fun `empty code decodes to empty list`() {
        // 断言⑭：空编码合法还原为空列表，不造占位位置。
        val decoded = PostingCoder.decode(emptyList()) as DecodeOutcome.Decoded
        assertTrue(decoded.positions.isEmpty())
    }

    @Test
    fun `recorder reconciles terms average truncated corrupt empty`() {
        // 断言⑮：两份建表（其一截断）、一份空输入、一次损坏解码，计数与均值逐项对账。
        val recorder = IdxStatsRecorder()
        recorder.addBuilt(builtOf(InvertedIndex.buildDocument("甲甲甲", maxPosting = 2)))
        recorder.addBuilt(builtOf(InvertedIndex.buildDocument("乙丙", maxPosting = 10)))
        recorder.addEmptyInput()
        recorder.addCorrupt()
        val stats = recorder.snapshot()
        assertEquals(3, stats.termCount)
        assertEquals(1, stats.truncatedCount)
        assertEquals(1, stats.emptyInputCount)
        assertEquals(1, stats.corruptCount)
        val expectedPositions = 2 + 2
        assertEquals(expectedPositions / 3.0, stats.avgPostingSize, 1e-9)
    }

    @Test
    fun `empty stats snapshot is zero`() {
        // 断言⑯：空累加器快照全归零，与 Empty 常量一致；词项为零不走除法。
        assertEquals(IdxStats.Empty, IdxStatsRecorder().snapshot())
        assertEquals(0.0, IdxStatsRecorder().snapshot().avgPostingSize, 1e-9)
    }
}
