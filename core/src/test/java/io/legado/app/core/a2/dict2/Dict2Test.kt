package io.legado.app.core.a2.dict2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dict2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言回源解析与索引口径。
 */
class Dict2Test {

    private fun row(
        head: String,
        pronunciation: String = "",
        definition: String = "释义",
        source: String = "common",
        pos: String = "",
        synonym: String = "",
        example: String = "",
        note: String = "",
    ): String = listOf(head, pronunciation, definition, source, pos, synonym, example, note).joinToString("\t")

    // 正常：合规八列行入库，字段按列序落位。
    @Test
    fun parseNormalEntries() {
        val result = DictParser.parse(listOf(row("山", "shān", "地面隆起的部分", "core")))
        assertEquals(1, result.entries.size)
        assertEquals("山", result.entries[0].headword)
        assertEquals("shān", result.entries[0].pronunciation)
        assertEquals(0, result.skippedBadLines)
    }

    // 正常：同词头多源词条被分到同一组。
    @Test
    fun groupByHeadword() {
        val index = DictIndex(DictParser.parse(listOf(row("水", source = "common"), row("水", source = "core"))).entries)
        assertEquals(2, index.exact("水").size)
    }

    // 正常：精确命中返回相等词头的词条。
    @Test
    fun exactHitReturnsEntry() {
        val index = DictIndex(DictParser.parse(listOf(row("风"), row("风季"))).entries)
        assertEquals(1, index.exact("风").size)
    }

    // 边界：精确未命中返回空列表，不抛异常。
    @Test
    fun exactMissEmpty() {
        val index = DictIndex(DictParser.parse(listOf(row("云"))).entries)
        assertTrue(index.exact("雨").isEmpty())
    }

    // 正常：忽略大小写的精确匹配兼容录入大小写差异。
    @Test
    fun exactIgnoreCaseMatchesCaseVariants() {
        val index = DictIndex(DictParser.parse(listOf(row("Apple"))).entries)
        assertEquals(1, index.exactIgnoreCase("apple").size)
    }

    // 正常：前缀命中覆盖所有以该前缀开头的词头。
    @Test
    fun prefixHitsOrdered() {
        val index = DictIndex(DictParser.parse(listOf(row("风"), row("风暴"), row("云"))).entries)
        assertEquals(2, index.prefix("风").size)
    }

    // 正常：模糊匹配命中包含查询串的词头。
    @Test
    fun fuzzySubstringHit() {
        val index = DictIndex(DictParser.parse(listOf(row("龙卷风"), row("云"))).entries)
        assertEquals(1, index.fuzzy("风").size)
    }

    // 边界：模糊未命中返回空列表。
    @Test
    fun fuzzyMissEmpty() {
        val index = DictIndex(DictParser.parse(listOf(row("云"))).entries)
        assertTrue(index.fuzzy("风").isEmpty())
    }

    // 正常：按来源代号过滤词条。
    @Test
    fun bySourceFiltersEntries() {
        val index = DictIndex(DictParser.parse(listOf(row("山", source = "core"), row("水", source = "common"))).entries)
        assertEquals(1, index.bySource("core").size)
    }

    // 正常：多源合并每个词头出一条代表词条。
    @Test
    fun mergeByHeadPicksRepresentative() {
        val index = DictIndex(DictParser.parse(listOf(row("水", source = "common"), row("水", source = "core"))).entries)
        val merged = index.mergeByHead()
        assertEquals(1, merged.size)
        assertEquals("core", merged.getValue("水").source)
    }

    // 非法：列数不足的坏行跳过并记录原因。
    @Test
    fun badLineWrongColumnCountSkipped() {
        val result = DictParser.parse(listOf("山\tshān\t释义"))
        assertEquals(0, result.entries.size)
        assertEquals(1, result.skippedBadLines)
        assertTrue(result.badReasons.first().startsWith("列数不足"))
    }

    // 非法：词头为空的坏行跳过并记录原因。
    @Test
    fun badLineEmptyHeadwordSkipped() {
        val result = DictParser.parse(listOf(row("  ")))
        assertEquals(0, result.entries.size)
        assertEquals(1, result.skippedBadLines)
        assertEquals("词头为空", result.badReasons.first())
    }

    // 正常：读音缺省回填空串，标记为 CLAMPED；空来源归一为 unknown。
    @Test
    fun missingPronunciationClampedAndSourceUnknown() {
        val result = DictParser.parse(listOf(row("石", source = "  ")))
        assertEquals(EntryTag.CLAMPED, result.entries[0].tag)
        assertEquals("unknown", result.entries[0].source)
    }

    // 正常：记录仪三路查询、入库标记与来源分布分别留痕；空表归零。
    @Test
    fun statsRecorderTracksCounts() {
        val recorder = DictStatsRecorder()
        recorder.recordEntry(EntryTag.ASSUMED, "core")
        recorder.recordBadLine("词头为空")
        recorder.recordExact()
        recorder.recordPrefix()
        recorder.recordFuzzy()
        val snap = recorder.snapshot()
        assertEquals(1, snap.totalEntries)
        assertEquals(1, snap.skippedBadLines)
        assertEquals(1, snap.queryExact)
        assertEquals(1, snap.queryPrefix)
        assertEquals(1, snap.queryFuzzy)
        assertEquals(1, snap.tagDistribution["ASSUMED"])
        assertEquals(1, snap.sourceDistribution["core"])
    }
}
