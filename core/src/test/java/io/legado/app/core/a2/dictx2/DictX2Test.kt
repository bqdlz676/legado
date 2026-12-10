package io.legado.app.core.a2.dictx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词典合并去重统计单测：锁定权重排序、同权来源次序、归一去重标 merged、
 * 空词头 invalid、空释义有效词条、标点空白归一、大小写不折、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class DictX2Test {

    /** 取合并结果；Invalid 直接让断言失败，假绿即被打断。 */
    private fun mergedOf(outcome: MergeOutcome): MergeOutcome.Merged =
        requireNotNull(outcome as? MergeOutcome.Merged)

    @Test
    fun `senses ordered by weight descending`() {
        // 断言①：权重高的来源排前；三条权重 0.5 / 1.0 / 0.8 入参乱序，结果按 1.0→0.8→0.5。
        val outcome = DictMerger.merge(
            "春秋",
            listOf(
                DictSense("甲", 0.5, "春季与秋季"),
                DictSense("乙", 1.0, "年岁之称"),
                DictSense("丙", 0.8, "经书之名"),
            ),
        )
        val merged = mergedOf(outcome)
        assertEquals(listOf("乙", "丙", "甲"), merged.senses.map { it.source })
        assertFalse(merged.merged)
        assertEquals(0, merged.duplicateCount)
    }

    @Test
    fun `equal weight falls back to source ascending`() {
        // 断言②：同权重按来源标识升序；入参乱序后来源乙、丙、甲排为甲、乙、丙。
        val outcome = DictMerger.merge(
            "史记",
            listOf(
                DictSense("丙", 0.7, "史书"),
                DictSense("甲", 0.7, "纪传体"),
                DictSense("乙", 0.7, "太史公书"),
            ),
        )
        // 依生产件 KDoc 排序口径：同权重按来源标识 String 码位升序；码位 丙(4E19)<乙(4E59)<甲(7532)。
        assertEquals(listOf("丙", "乙", "甲"), mergedOf(outcome).senses.map { it.source })
    }

    @Test
    fun `duplicate sense is removed and marked merged`() {
        // 断言③：归一全等的重复释义剔除一条，merged 标 true，duplicateCount 记 1。
        val outcome = DictMerger.merge(
            "楚辞",
            listOf(
                DictSense("甲", 1.0, "诗歌总集"),
                DictSense("乙", 0.9, "诗歌总集"),
            ),
        )
        val merged = mergedOf(outcome)
        assertEquals(1, merged.senses.size)
        assertTrue(merged.merged)
        assertEquals(1, merged.duplicateCount)
        assertEquals("甲", merged.senses.first().source)
    }

    @Test
    fun `punctuation and whitespace normalized to duplicate`() {
        // 断言④：标点与空白差异不构成区分度，"诗歌，总集" 与 "诗歌 总集" 判重复。
        assertTrue(DictDedup.areDuplicates("诗歌，总集", "诗歌 总集"))
        assertTrue(DictDedup.areDuplicates("《春秋》", "春秋"))
    }

    @Test
    fun `different senses are kept separate`() {
        // 断言⑤：归一后文本不同即不重复；两条异说都保留，merged 为 false。
        val outcome = DictMerger.merge(
            "尔雅",
            listOf(
                DictSense("甲", 1.0, "训诂书"),
                DictSense("乙", 0.8, "儒家经典"),
            ),
        )
        val merged = mergedOf(outcome)
        assertEquals(2, merged.senses.size)
        assertFalse(merged.merged)
    }

    @Test
    fun `blank headword is invalid`() {
        // 断言⑥：空串词头判 Invalid；无词形可索引，不进合并表。
        assertTrue(DictMerger.merge("", listOf(DictSense("甲", 1.0, "释义"))) is MergeOutcome.Invalid)
    }

    @Test
    fun `whitespace headword is invalid`() {
        // 断言⑦：纯空白词头同判 Invalid；堵住上游用空格词头冒充有效词条。
        assertTrue(DictMerger.merge("  　", listOf(DictSense("甲", 1.0, "释义"))) is MergeOutcome.Invalid)
    }

    @Test
    fun `empty sense list stays a valid entry`() {
        // 断言⑧：词头非空白、释义为空仍是有效词条，senses 为空列表，不算 invalid。
        val merged = mergedOf(DictMerger.merge("尔雅", emptyList()))
        assertEquals("尔雅", merged.headword)
        assertTrue(merged.senses.isEmpty())
        assertFalse(merged.merged)
    }

    @Test
    fun `normalize strips punctuation and whitespace`() {
        // 断言⑨：归一结果只留文字数字；逗号、顿号、引号、空格全被剔除。
        assertEquals("春秋", DictDedup.normalize(" 春，秋。 "))
        assertEquals("abc123", DictDedup.normalize("a, b; c 123"))
    }

    @Test
    fun `dedupe keeps first occurrence`() {
        // 断言⑩：去重保首现，后续重复剔除；removed 与 duplicateCount 同值留痕。
        val report = DictDedup.dedupe(listOf("甲说", "甲 说", "乙说", "甲说"))
        assertEquals(listOf("甲说", "乙说"), report.kept)
        assertEquals(2, report.removed)
        assertEquals(2, report.duplicateCount)
    }

    @Test
    fun `case is not folded in normalization`() {
        // 断言⑪：归一步不折大小写，Spring 与 spring 不算重复；口径在注释写明，避免下游误当同义。
        assertFalse(DictDedup.areDuplicates("Spring", "spring"))
    }

    @Test
    fun `recorder reconciles counts and average`() {
        // 断言⑫：两条有效词条（其一 merged）加一条 invalid，来源去重、释义条数、均值逐项对账。
        val recorder = DictStatsRecorder()
        recorder.addValid(
            mergedOf(
                DictMerger.merge(
                    "春秋",
                    listOf(DictSense("甲", 1.0, "年岁"), DictSense("乙", 0.9, "年岁")),
                ),
            ),
        )
        recorder.addValid(
            mergedOf(
                DictMerger.merge("史记", listOf(DictSense("甲", 1.0, "史书"))),
            ),
        )
        recorder.addInvalid()
        val stats = recorder.snapshot()
        assertEquals(2, stats.entryCount)
        // 依生产件 KDoc：sourceCount 为跨词条 distinct 来源数，两条释义均为甲 → 1。
        assertEquals(1, stats.sourceCount)
        assertEquals(1, stats.mergedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.senseCount)
        assertEquals(1.0, stats.avgSensesPerEntry, 1e-9)
    }

    @Test
    fun `empty stats snapshot is zero without division`() {
        // 断言⑬：空累加器快照全归零；有效词条为零不走除法，均值为 0。
        val stats = DictStatsRecorder().snapshot()
        assertEquals(DictStats.Empty, stats)
        assertEquals(0, stats.entryCount)
        assertEquals(0.0, stats.avgSensesPerEntry, 1e-9)
    }
}
