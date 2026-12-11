package io.legado.app.core.a2.lexicon2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lexicon2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言倒排、归并与双序口径。
 */
class Lexicon2Test {

    private fun entry(
        head: String,
        word: String,
        pinyin: String = "shan",
        strokes: Int = 3,
        variantOf: String? = null,
        tag: EntryTag = EntryTag.ASSUMED,
    ) = LexiconEntry(head, word, pinyin, strokes, variantOf, tag)

    // 正常：字头倒排到其下全部词条。
    @Test
    fun buildInvertedHeadToWords() {
        val index = LexiconIndex.build(listOf(entry("山", "高山"), entry("山", "山水")))
        assertEquals(2, index.lookup("山").size)
    }

    // 正常：异体字归并到正体，变体字头查回正体词条。
    @Test
    fun variantMergedUnderCanonical() {
        val index = LexiconIndex.build(
            listOf(entry("爲", "作为", variantOf = "为"), entry("为", "行为")),
        )
        assertEquals(1, index.lookup("为").size)
        assertEquals(1, index.variantsOf("为").size)
    }

    // 正常：音序排序按 pinyin 升序。
    @Test
    fun pinyinOrder() {
        val entries = listOf(entry("马", "马匹", pinyin = "ma"), entry("山", "高山", pinyin = "shan"))
        assertEquals("ma", LexiconOrder.byPinyin(entries)[0].pinyin)
    }

    // 正常：笔画排序按笔画数升序。
    @Test
    fun strokesOrder() {
        val entries = listOf(entry("山", "高山", strokes = 3), entry("水", "流水", strokes = 4))
        assertEquals(3, LexiconOrder.byStrokes(entries)[0].strokes)
    }

    // 边界：空索引查字头返回空列表。
    @Test
    fun emptyBuildLookupEmpty() {
        val index = LexiconIndex.empty()
        assertTrue(index.lookup("山").isEmpty())
    }

    // 正常：增量追加成功入库并计入条数。
    @Test
    fun appendAddsEntry() {
        val index = LexiconIndex.empty()
        val result = index.append(entry("石", "石头"))
        assertTrue(result.added)
        assertEquals(1, index.size())
    }

    // 非法：空字头追加被拒收。
    @Test
    fun invalidBlankHeadRejected() {
        val index = LexiconIndex.empty()
        val result = index.append(entry("  ", "词条"))
        assertFalse(result.added)
        assertEquals(0, index.size())
    }

    // 边界：同字头同词条重复追加被去重。
    @Test
    fun duplicateAppendIgnored() {
        val index = LexiconIndex.empty()
        index.append(entry("云", "白云"))
        val second = index.append(entry("云", "白云"))
        assertFalse(second.added)
        assertEquals(1, index.size())
    }

    // 正常：音序同票按字头二次排序。
    @Test
    fun pinyinTieBrokenByHead() {
        val entries = listOf(entry("b", "乙", pinyin = "a"), entry("a", "甲", pinyin = "a"))
        assertEquals("a", LexiconOrder.byPinyin(entries)[0].head)
    }

    // 正常：笔画同票按字头二次排序。
    @Test
    fun strokeTieBrokenByHead() {
        val entries = listOf(entry("b", "乙", strokes = 3), entry("a", "甲", strokes = 3))
        assertEquals("a", LexiconOrder.byStrokes(entries)[0].head)
    }

    // 正常：变体查询落回正体词条；变体链逐级解析到最终正体。
    @Test
    fun resolveCanonicalFollowsChain() {
        val index = LexiconIndex.build(
            listOf(entry("A", "甲", variantOf = "B"), entry("B", "乙", variantOf = "C"), entry("C", "丙")),
        )
        assertEquals("C", index.resolveCanonical("A"))
        assertEquals(1, index.lookup("A").size)
    }

    // 正常：笔画区间过滤与音序前缀过滤。
    @Test
    fun strokeRangeAndPinyinPrefix() {
        val entries = listOf(
            entry("山", "高山", pinyin = "shan", strokes = 3),
            entry("水", "流水", pinyin = "shui", strokes = 8),
        )
        assertEquals(1, LexiconOrder.strokeRange(entries, 1, 5).size)
        assertEquals(1, LexiconOrder.pinyinPrefix(entries, "sha").size)
    }

    // 正常：批量追加逐条入账，失败条目不影响其余；全部字头去重列出。
    @Test
    fun appendBatchSplitsAddedAndRejected() {
        val index = LexiconIndex.empty()
        val (added, rejected) = index.appendBatch(
            listOf(entry("金", "黄金"), entry("  ", "坏条目")),
        )
        assertEquals(1, added.size)
        assertEquals(1, rejected.size)
        assertEquals(1, index.allHeads().size)
    }

    // 正常：归一化钳位与记录仪分布留痕；笔画非正整数归零、空白变体归 null。
    @Test
    fun normalizerClampAndStatsTracks() {
        assertEquals(0, LexiconNormalizer.strokes(-3))
        assertEquals(null, LexiconNormalizer.variantOf("  "))
        val recorder = LexiconStatsRecorder()
        recorder.recordEntry(entry("金", "黄金"), EntryTag.ASSUMED)
        recorder.recordVariant()
        recorder.recordAppended()
        recorder.recordRejected("字头非法")
        recorder.recordBatch(2, 1)
        val snap = recorder.snapshot()
        assertEquals(1, snap.total)
        assertEquals(1, snap.variantsMerged)
        assertEquals(3, snap.appended)
        assertEquals(2, snap.rejected)
        assertEquals(1, snap.tagDistribution["ASSUMED"])
    }
}
