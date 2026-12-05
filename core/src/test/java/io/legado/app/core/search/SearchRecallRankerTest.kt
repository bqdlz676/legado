package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchRecallRanker] 书库召回与相关度排序单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：整词精确相等、前缀、拼音首字母、形近 / 错字纠正、子序列五类命中；
 * 字段权重与原因权重、跨字段叠加、同字段不重复计分、稳定排序、上限裁剪留痕、空查询 /
 * 候选为空 / 超长 / 非法配置、大小写与全半角折叠、正则元字符按字面、emoji 与全角数字不炸、
 * 确定性、万条候选规模；每条用例标注「改坏哪条规则会红」。
 */
class SearchRecallRankerTest {

    private fun book(
        id: String,
        title: String,
        author: String = "",
        tags: List<String> = emptyList(),
        aliases: List<String> = emptyList(),
    ) = BookEntry(id = id, title = title, author = author, tags = tags, aliases = aliases)

    private fun matched(result: RecallResult): RecallResult.Matched {
        assertTrue(result is RecallResult.Matched)
        return result as RecallResult.Matched
    }

    private fun entriesOf(result: RecallResult): List<RecalledEntry> = matched(result).entries

    /** 基础夹具：A 红楼梦 / 曹雪芹，B 三国演义 / 罗贯中，C 水浒传 / 施耐庵，D 西游记 / 吴承恩，E 儒林外史 / 吴敬梓。 */
    private fun fixture(): List<BookEntry> = listOf(
        book("a", "红楼梦", "曹雪芹", tags = listOf("古典", "小说"), aliases = listOf("石头记")),
        book("b", "三国演义", "罗贯中", tags = listOf("历史")),
        book("c", "水浒传", "施耐庵"),
        book("d", "西游记", "吴承恩"),
        book("e", "儒林外史", "吴敬梓"),
    )

    @Test
    fun exactContain_title_scoreAndReason() {
        val result = SearchRecallRanker.recall("红楼梦", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(1.0f, entry.totalScore, 1e-6f)
        assertEquals(1.0f, entry.dimensionScores[MatchField.TITLE]!!, 1e-6f)
        assertEquals(setOf(MatchReason.EXACT_CONTAIN), entry.reasons)
        assertFalse(entry.corrected)
    }

    @Test
    fun prefix_title_score() {
        val result = SearchRecallRanker.recall("红楼", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(0.85f, entry.totalScore, 1e-6f)
        assertEquals(MatchReason.PREFIX, entry.reasons.single())
    }

    @Test
    fun pinyinInitial_hit() {
        val result = SearchRecallRanker.recall("hlm", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(0.7f, entry.totalScore, 1e-6f)
        assertEquals(MatchReason.PINYIN_INITIAL, entry.reasons.single())
        assertFalse(entry.corrected)
    }

    @Test
    fun glyphCorrection_hitAndCorrectedFlag() {
        val result = SearchRecallRanker.recall("红搂梦", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(0.6f, entry.totalScore, 1e-6f)
        assertEquals(MatchReason.GLYPH_CORRECTION, entry.reasons.single())
        assertTrue(entry.corrected)
    }

    @Test
    fun subsequence_hit() {
        val result = SearchRecallRanker.recall("红梦", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(0.35f, entry.totalScore, 1e-6f)
        assertEquals(MatchReason.SUBSEQUENCE, entry.reasons.single())
    }

    @Test
    fun authorAndTitle_bothDimensions() {
        val result = SearchRecallRanker.recall("红楼 雪芹", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertTrue(entry.dimensionScores.containsKey(MatchField.TITLE))
        assertTrue(entry.dimensionScores.containsKey(MatchField.AUTHOR))
        assertEquals(setOf(MatchReason.PREFIX, MatchReason.SUBSEQUENCE), entry.reasons)
    }

    @Test
    fun tag_hit() {
        val books = listOf(book("t", "某书", tags = listOf("神话")))
        val result = SearchRecallRanker.recall("神话", books)
        val entry = entriesOf(result).single()
        assertEquals("t", entry.candidate.id)
        assertEquals(0.5f, entry.totalScore, 1e-6f)
        assertEquals(MatchField.TAG, entry.dimensionScores.keys.single())
    }

    @Test
    fun alias_hit() {
        val result = SearchRecallRanker.recall("石头记", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(0.7f, entry.totalScore, 1e-6f)
        assertEquals(MatchField.ALIAS, entry.dimensionScores.keys.single())
    }

    @Test
    fun exactRanksAbovePrefix() {
        val books = listOf(
            book("exact", "三国"),
            book("prefix", "三国演义"),
        )
        val result = SearchRecallRanker.recall("三国", books)
        assertEquals(listOf("exact", "prefix"), entriesOf(result).map { it.candidate.id })
    }

    @Test
    fun pinyinRanksAboveSubsequence() {
        // 注：夹具不带标签 / 作者形近噪声项，避免等长编辑距离 1 的纠错命中串扰排序口径。
        val books = listOf(
            book("a", "红楼梦", "曹雪芹", tags = listOf("古典", "小说"), aliases = listOf("石头记")),
            book("e", "儒林外史", "吴敬梓"),
        )
        val result = SearchRecallRanker.recall("hlm 林史", books)
        val ids = entriesOf(result).map { it.candidate.id }
        assertEquals(listOf("a", "e"), ids)
    }

    @Test
    fun stableTie_keepsOriginalOrder() {
        val books = listOf(
            book("first", "甲书", "同人"),
            book("second", "乙书", "同人"),
        )
        val result = SearchRecallRanker.recall("同人", books)
        val ids = entriesOf(result).map { it.candidate.id }
        assertEquals(listOf("first", "second"), ids)
    }

    @Test
    fun limitTruncation_leavesExceededDropped() {
        val books = listOf(
            book("t1", "春秋笔记一"),
            book("t2", "春秋笔记二"),
            book("t3", "春秋笔记三"),
            book("t4", "春秋笔记四"),
            book("t5", "春秋笔记五"),
        )
        val result = matched(SearchRecallRanker.recall("春秋", books, maxResults = 2))
        assertEquals(2, result.entries.size)
        val exceeded = result.dropped.filter { it.reason == DropReason.EXCEEDS_LIMIT }
        assertEquals(3, exceeded.size)
        assertEquals(5, result.totalScanned)
    }

    @Test
    fun maxResultsZero_allMatchedDropped() {
        val only = listOf(book("a", "红楼梦", "曹雪芹", tags = listOf("古典", "小说"), aliases = listOf("石头记")))
        val result = matched(SearchRecallRanker.recall("红楼梦", only, maxResults = 0))
        assertTrue(result.entries.isEmpty())
        assertTrue(result.dropped.all { it.reason == DropReason.EXCEEDS_LIMIT })
        assertEquals(1, result.dropped.size)
    }

    @Test
    fun negativeMaxResults_unacceptable() {
        val result = SearchRecallRanker.recall("红楼梦", fixture(), maxResults = -1)
        assertTrue(result is RecallResult.Unacceptable)
    }

    @Test
    fun emptyQuery_emptyQueryState() {
        val result = SearchRecallRanker.recall("", fixture())
        assertTrue(result is RecallResult.EmptyQuery)
    }

    @Test
    fun blankQuery_emptyQueryState() {
        val result = SearchRecallRanker.recall("   　 ", fixture())
        assertTrue(result is RecallResult.EmptyQuery)
    }

    @Test
    fun nullQuery_emptyQueryState() {
        val result = SearchRecallRanker.recall(null, fixture())
        assertTrue(result is RecallResult.EmptyQuery)
    }

    @Test
    fun emptyCandidates_emptyCandidatesState() {
        val result = SearchRecallRanker.recall("红楼梦", emptyList())
        assertTrue(result is RecallResult.EmptyCandidates)
    }

    @Test
    fun overlongQuery_unacceptable() {
        val longQuery = "红".repeat(SearchRecallRanker.MAX_QUERY_LENGTH + 1)
        val result = SearchRecallRanker.recall(longQuery, fixture())
        assertTrue(result is RecallResult.Unacceptable)
    }

    @Test
    fun uppercaseQuery_normalizesToPinyin() {
        val result = SearchRecallRanker.recall("HLM", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(MatchReason.PINYIN_INITIAL, entry.reasons.single())
    }

    @Test
    fun fullWidthLetters_normalizeToPinyin() {
        val result = SearchRecallRanker.recall("ｈｌｍ", fixture())
        val entry = entriesOf(result).single()
        assertEquals("a", entry.candidate.id)
        assertEquals(MatchReason.PINYIN_INITIAL, entry.reasons.single())
    }

    @Test
    fun regexMetacharacters_treatedLiterally_noCrash() {
        val result = SearchRecallRanker.recall("红楼梦(.+)*", fixture())
        assertTrue(result is RecallResult.Matched)
        assertTrue(entriesOf(result).isEmpty())
    }

    @Test
    fun emoji_queryAndCandidate_noCrash() {
        val books = listOf(book("emo", "西游📖记", "吴承恩"))
        val result = SearchRecallRanker.recall("西游记📖", books)
        assertTrue(result is RecallResult.Matched)
    }

    @Test
    fun fullWidthDigits_normalize_noCrash() {
        val result = SearchRecallRanker.recall("１２３４５", fixture())
        assertTrue(result is RecallResult.Matched)
        assertTrue(entriesOf(result).isEmpty())
    }

    @Test
    fun noMatch_droppedNoMatch() {
        val result = matched(SearchRecallRanker.recall("不存在的孤本", fixture()))
        assertTrue(result.entries.isEmpty())
        assertEquals(5, result.dropped.size)
        assertTrue(result.dropped.all { it.reason == DropReason.NO_MATCH })
    }

    @Test
    fun deterministic_twoCallsEqual() {
        val first = SearchRecallRanker.recall("hlm 林史", fixture())
        val second = SearchRecallRanker.recall("hlm 林史", fixture())
        assertEquals(
            matched(first).entries.map { it.totalScore },
            matched(second).entries.map { it.totalScore },
        )
    }

    @Test
    fun sameField_singleReason_noDoubleCount() {
        val result = SearchRecallRanker.recall("红楼", fixture())
        val entry = entriesOf(result).single()
        assertEquals(1, entry.dimensionScores.size)
        assertEquals(setOf(MatchReason.PREFIX), entry.reasons)
    }

    @Test
    fun largeCandidateSet_scaleCorrectness() {
        val books = buildList {
            repeat(10_000) { index -> add(book("n$index", "无关书$index", "无名氏")) }
            add(book("hit", "红楼梦", "曹雪芹"))
        }
        val result = matched(SearchRecallRanker.recall("红楼梦", books))
        assertEquals("hit", result.entries.single().candidate.id)
        assertEquals(10_000, result.dropped.size)
        assertTrue(result.dropped.all { it.reason == DropReason.NO_MATCH })
    }

    @Test
    fun authorOnly_score() {
        val result = SearchRecallRanker.recall("吴承恩", fixture())
        val entry = entriesOf(result).single()
        assertEquals("d", entry.candidate.id)
        assertEquals(0.8f, entry.totalScore, 1e-6f)
        assertEquals(MatchField.AUTHOR, entry.dimensionScores.keys.single())
    }

    @Test
    fun mixedPinyinHanzi_noCrash() {
        val result = SearchRecallRanker.recall("红hlm", fixture())
        assertTrue(result is RecallResult.Matched)
    }

    @Test
    fun correctedFlagFalseOnLiteralHit() {
        val result = SearchRecallRanker.recall("石头记", fixture())
        assertFalse(entriesOf(result).single().corrected)
    }

    @Test
    fun droppedDetailNonEmpty() {
        val result = matched(SearchRecallRanker.recall("红楼梦", fixture(), maxResults = 0))
        assertTrue(result.dropped.all { it.detail.isNotBlank() })
    }
}
