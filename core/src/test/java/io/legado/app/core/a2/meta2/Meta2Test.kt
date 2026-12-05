package io.legado.app.core.a2.meta2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 元数据合并统计单测：锁定可信度择优、冲突留痕、缺字段 MISSING、负字数 INVALID、
 * 空集 Empty、统计对账与空集归零。纯 JVM，仅 junit 与同包类型。
 */
class Meta2Test {

    private fun mergedOf(outcome: MergeOutcome): MergeOutcome.Merged =
        requireNotNull(outcome as? MergeOutcome.Merged)

    @Test
    fun `single source present fields win directly`() {
        // 断言①：单来源五字段齐全，winner 即该来源，无冲突无缺失。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("甲站", 0.9, "史记", "司马迁", "史部", 120000, "http://x/1"),
            ),
        )
        val book = mergedOf(outcome).book
        assertTrue(book.title.present)
        assertEquals("史记", book.title.winner?.value)
        assertTrue(book.author.present)
        assertTrue(book.category.present)
        assertTrue(book.wordCount.present)
        assertTrue(book.source.present)
        assertFalse(book.title.conflict)
    }

    @Test
    fun `higher credibility wins on conflicting title`() {
        // 断言②：书名两条异说，高可信来源入选 winner，低可信值压为 loser 留痕，标 conflict。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("低站", 0.4, "太史公书", "司马迁", "史部", 100000, "http://x/a"),
                BookSourceEntry("高站", 0.9, "史记", "司马迁", "史部", 120000, "http://x/b"),
            ),
        )
        val title = mergedOf(outcome).book.title
        assertTrue(title.conflict)
        assertEquals("史记", title.winner?.value)
        assertEquals("低站", title.loser?.provenance)
        assertEquals("太史公书", title.loser?.value)
    }

    @Test
    fun `equal credibility keeps first occurrence stably`() {
        // 断言③：可信度打平按入参首现保留，不随实现版本漂移。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("丙站", 0.7, "春秋三传", "左丘明", "经部", 80000, "http://x/c"),
                BookSourceEntry("甲站", 0.7, "左氏春秋", "左丘明", "经部", 80000, "http://x/a"),
            ),
        )
        val title = mergedOf(outcome).book.title
        assertEquals("丙站", title.winner?.provenance)
        assertTrue(title.conflict)
    }

    @Test
    fun `equal values across sources are not conflict`() {
        // 断言④：取值相同、来源不同不算冲突，loser 为 null。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("甲站", 0.9, "论语", "孔子", "经部", 30000, "http://x/1"),
                BookSourceEntry("乙站", 0.8, "论语", "孔子", "经部", 30000, "http://x/2"),
            ),
        )
        val title = mergedOf(outcome).book.title
        assertFalse(title.conflict)
        assertNull(title.loser)
    }

    @Test
    fun `blank text field is missing not empty string`() {
        // 断言⑤：空白作者判 MISSING，取值为 null，不用空串冒充有效字段。
        val book = Book.of("史记", "   ", "史部", 120000, "http://x/1")
        assertTrue(book.author.missing)
        assertNull(book.author.value)
    }

    @Test
    fun `null word count is missing`() {
        // 断言⑥：字数缺失判 MISSING；与负数 INVALID 区分开。
        val book = Book.of("史记", "司马迁", "史部", null, "http://x/1")
        assertTrue(book.wordCount.missing)
        assertFalse(book.wordCount.invalid)
    }

    @Test
    fun `negative word count is invalid and excluded from candidates`() {
        // 断言⑦：负字数判 INVALID 并保留原值；合并择优时不把它当有效候选。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("甲站", 0.9, "史记", "司马迁", "史部", -5, "http://x/1"),
                BookSourceEntry("乙站", 0.7, "史记", "司马迁", "史部", 120000, "http://x/2"),
            ),
        )
        val merged = mergedOf(outcome)
        assertTrue(merged.book.wordCount.present)
        assertEquals(120000, merged.book.wordCount.winner?.value)
        assertEquals(1, merged.invalidWordCountCount)
    }

    @Test
    fun `empty entry list yields Empty outcome`() {
        // 断言⑧：空序列合并直接给 Empty，不造空壳书。
        assertTrue(MetaMerger.merge(emptyList()) is MergeOutcome.Empty)
    }

    @Test
    fun `all fields absent yields Empty outcome`() {
        // 断言⑨：每条来源五字段都缺，合并结果仍为 Empty。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("甲站", 0.9, null, null, null, null, null),
                BookSourceEntry("乙站", 0.8, "  ", "", "", null, "  "),
            ),
        )
        assertTrue(outcome is MergeOutcome.Empty)
    }

    @Test
    fun `recorder reconciles missing conflict invalid and completeness`() {
        // 断言⑩：一轮冲突合并 + 一轮全缺 Empty，逐类计数、完整度分布与均值对账。
        val recorder = MetaStatsRecorder()
        recorder.addMerge(
            MetaMerger.merge(
                listOf(
                    BookSourceEntry("低站", 0.4, "太史公书", "司马迁", "史部", 100000, "http://x/a"),
                    BookSourceEntry("高站", 0.9, "史记", "司马迁", "", 120000, "http://x/b"),
                ),
            ),
        )
        recorder.addMerge(MetaMerger.merge(emptyList()))
        val stats = recorder.snapshot()
        assertEquals(2, stats.mergeCount)
        // KDoc：取值不同即标 conflict；本例 title / wordCount / source 三处异说，合计 3。
        assertEquals(3, stats.conflictCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(1, stats.completeness[5])
        assertEquals(5.0, stats.avgPresentFields, 1e-9)
    }

    @Test
    fun `invalid word count recorded separately`() {
        // 断言⑪：散件负字数直接调累加器留痕；invalidCount 独立于合并轮次计数。
        val recorder = MetaStatsRecorder()
        recorder.addInvalidWordCount()
        recorder.addInvalidWordCount()
        val stats = recorder.snapshot()
        assertEquals(2, stats.invalidCount)
        assertEquals(0, stats.mergeCount)
    }

    @Test
    fun `empty recorder snapshot is zero without division`() {
        // 断言⑫：空累加器快照全归零；合并书数为零不走除法，均值为 0，completeness 为空映射。
        val stats = MetaStatsRecorder().snapshot()
        assertEquals(MetaStats.Empty, stats)
        assertEquals(0.0, stats.avgPresentFields, 1e-9)
        assertTrue(stats.completeness.isEmpty())
    }

    @Test
    fun `loser retains other provenance for traceback`() {
        // 断言⑬：冲突被压掉的异说保留出处与可信度，供人工复核回源。
        val outcome = MetaMerger.merge(
            listOf(
                BookSourceEntry("乙库", 0.5, "国风", "佚名", "诗集", 15000, "http://x/y"),
                BookSourceEntry("甲库", 0.8, "诗经", "佚名", "诗集", 15000, "http://x/a"),
            ),
        )
        val loser = mergedOf(outcome).book.title.loser
        assertEquals(0.5, loser?.credibility ?: 0.0, 1e-9)
        assertEquals("乙库", loser?.provenance)
    }

    @Test
    fun `book field counters match status split`() {
        // 断言⑭：单本书 present / missing / invalid 三类计数互斥且合计等于五字段。
        val book = Book.of("", null, "史部", -1, "")
        assertEquals(1, book.presentFieldCount)
        assertEquals(3, book.missingFieldCount)
        assertEquals(1, book.invalidFieldCount)
        assertTrue(book.invalid)
    }
}
