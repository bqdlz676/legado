package io.legado.app.core.dict.entry

import io.legado.app.core.dict.entry.lookup.DictRecord
import io.legado.app.core.dict.entry.lookup.DictionaryLookup
import io.legado.app.core.dict.entry.lookup.LookupOutcome
import io.legado.app.core.dict.entry.lookup.LookupQuery
import io.legado.app.core.dict.entry.lookup.LookupStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictionaryLookup] 条目检索单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：精确命中跨字典合并、前缀命中标记、精确组先于前缀组、来源去重保序、
 * 同首字近词兜底、近词上限截断、空白查询落空态、空白语料剔除留痕、全空白落空态、无候选空态、
 * 负近词上限钳默认、确定性、画像累计、组内来源优先级排序；每条用例标注改坏哪条规则会红。
 */
class LookupTest {

    /** 取 Hit 分支；非该态直接红，避免空断言。 */
    private fun hit(result: LookupOutcome): LookupOutcome.Hit {
        assertEquals(true, result is LookupOutcome.Hit)
        return result as LookupOutcome.Hit
    }

    /** 取 Suggested 分支；非该态直接红。 */
    private fun suggested(result: LookupOutcome): LookupOutcome.Suggested {
        assertEquals(true, result is LookupOutcome.Suggested)
        return result as LookupOutcome.Suggested
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: LookupOutcome): LookupOutcome.Empty {
        assertEquals(true, result is LookupOutcome.Empty)
        return result as LookupOutcome.Empty
    }

    private fun rec(index: Int, dict: String, word: String?, text: String = "释义", rank: Int = 1) =
        DictRecord(originalIndex = index, dictId = dict, word = word, text = text, sourceRank = rank)

    private fun query(index: Int, word: String?, at: Long = 100L) =
        LookupQuery(originalIndex = index, rawWord = word, queriedAt = at)

    // ---- 精确命中与跨字典合并 ----

    /** 同词面两字典合并为一条，来源保首见顺序、释义对齐；改坏跨字典合并会红。 */
    @Test
    fun exactHitMergedAcrossDicts() {
        val result = hit(
            DictionaryLookup.lookup(
                listOf(
                    rec(0, "dictA", "春秋", "释义甲", 1),
                    rec(1, "dictB", "春秋", "释义乙", 2),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(1, result.entries.size)
        val entry = result.entries.first()
        assertEquals(listOf("dictA", "dictB"), entry.sources)
        assertEquals(true, entry.exact)
        assertNull(entry.prefixOf)
        assertEquals(listOf("释义甲", "释义乙"), entry.texts)
        assertEquals(1, result.trace.exactCount)
        assertEquals(0, result.trace.prefixCount)
    }

    /** 前缀命中标 exact=false 并回记查询前缀；改坏前缀分流会红。 */
    @Test
    fun prefixHitFlaggedWithPrefixOf() {
        val result = hit(
            DictionaryLookup.lookup(
                listOf(rec(0, "dictA", "春秋左传", "释义")),
                query(0, "春秋"),
            ),
        )
        assertEquals(1, result.entries.size)
        val entry = result.entries.first()
        assertEquals(false, entry.exact)
        assertEquals("春秋", entry.prefixOf)
        assertEquals(0, result.trace.exactCount)
        assertEquals(1, result.trace.prefixCount)
    }

    /** 精确组排在前缀组之前；改坏组间次序会红。 */
    @Test
    fun exactEntriesBeforePrefixEntries() {
        val result = hit(
            DictionaryLookup.lookup(
                listOf(
                    rec(0, "dictA", "春秋左传", "释义"),
                    rec(1, "dictB", "春秋", "释义"),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(listOf("春秋", "春秋左传"), result.entries.map { it.word })
    }

    /** 同字典重复收录同词面，来源去重只留首见；改坏来源去重会红。 */
    @Test
    fun sourcesDedupPreserveFirstOrder() {
        val result = hit(
            DictionaryLookup.lookup(
                listOf(
                    rec(0, "dictA", "春秋", "释义甲"),
                    rec(1, "dictA", "春秋", "释义乙"),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(1, result.entries.first().sources.size)
        assertEquals("dictA", result.entries.first().sources.first())
        assertEquals("释义甲", result.entries.first().texts.first())
    }

    /** 前缀组内按来源优先级升序；改坏确定性排序键会红。 */
    @Test
    fun prefixGroupSortedBySourceRank() {
        val result = hit(
            DictionaryLookup.lookup(
                listOf(
                    rec(0, "dictA", "春秋甲", "释义", 5),
                    rec(1, "dictB", "春秋乙", "释义", 1),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(listOf("dictB", "dictA"), result.entries.map { it.sources.first() })
    }

    // ---- 近词兜底 ----

    /** 无精确 / 前缀命中时，同首字词面进近词建议并标 sameFirstChar；改坏兜底口径会红。 */
    @Test
    fun suggestedFallsBackToSameFirstChar() {
        val result = suggested(
            DictionaryLookup.lookup(
                listOf(rec(0, "dictA", "春秋", "释义"), rec(1, "dictB", "左传", "释义")),
                query(0, "春天"),
            ),
        )
        assertEquals(1, result.suggestions.size)
        assertEquals("春秋", result.suggestions.first().word)
        assertEquals("sameFirstChar", result.suggestions.first().reason)
        assertEquals(1, result.trace.nearCount)
    }

    /** 近词建议按条数上限截断；改坏 nearLimit 钳制会红。 */
    @Test
    fun suggestionsCappedAtNearLimit() {
        val records = listOf("甲", "乙", "丙", "丁", "戊").mapIndexed { i, ch ->
            rec(i, "dictA", "春$ch", "释义")
        }
        val result = suggested(DictionaryLookup.lookup(records, query(0, "春末"), nearLimit = 3))
        assertEquals(3, result.suggestions.size)
    }

    /** 负近词上限钳回默认值，不崩不空转；改坏下限钳制会红。 */
    @Test
    fun negativeNearLimitClampedToDefault() {
        val records = listOf("甲", "乙", "丙", "丁", "戊").mapIndexed { i, ch -> rec(i, "dictA", "春$ch", "释义") }
        val result = suggested(DictionaryLookup.lookup(records, query(0, "春末"), nearLimit = -5))
        assertTrue(result.suggestions.isNotEmpty())
        assertTrue(result.suggestions.size <= DictionaryLookup.MAX_NEAR_LIMIT)
    }

    // ---- 空态与留痕 ----

    /** 空白查询直接落空态并回源原始下标；改坏空白拦截会红。 */
    @Test
    fun blankQueryGoesEmptyWithTrace() {
        val result = empty(
            DictionaryLookup.lookup(listOf(rec(0, "dictA", "春秋", "释义")), query(2, "　 ")),
        )
        assertEquals(1, result.droppedBlanks.size)
        assertEquals(2, result.droppedBlanks.first().originalIndex)
    }

    /** 空白 / null 语料条目剔入留痕、不占位；改坏语料空白剔除会红。 */
    @Test
    fun blankRecordsDroppedWithTrace() {
        val result = empty(
            DictionaryLookup.lookup(
                listOf(rec(0, "dictA", null), rec(1, "dictB", "　 ")),
                query(0, "春秋"),
            ),
        )
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 语料全空白落空态并带回完整留痕；改坏全空白兜底会红。 */
    @Test
    fun allBlankRecordsGoEmpty() {
        val result = empty(
            DictionaryLookup.lookup(listOf(rec(0, "dictA", "")), query(0, "春秋")),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(1, result.droppedBlanks.size)
    }

    /** 无任何候选落空态，空白留痕为 0；改坏无候选口径会红。 */
    @Test
    fun noCandidateGoesEmptyWithNoBlanks() {
        val result = empty(
            DictionaryLookup.lookup(listOf(rec(0, "dictA", "左传", "释义")), query(0, "春秋")),
        )
        assertEquals(0, result.droppedBlanks.size)
    }

    // ---- 确定性与画像 ----

    /** 同输入两次调用结论逐字段一致；改坏确定性排序会红。 */
    @Test
    fun repeatedLookupDeterministic() {
        val records = listOf(rec(0, "dictA", "春秋", "释义"), rec(1, "dictB", "春秋左传", "释义"))
        val first = DictionaryLookup.lookup(records, query(0, "春秋"))
        val second = DictionaryLookup.lookup(records, query(0, "春秋"))
        assertEquals(
            (first as LookupOutcome.Hit).entries.map { it.word },
            (second as LookupOutcome.Hit).entries.map { it.word },
        )
    }

    /** 画像累计：命中 / 建议 / 空态三轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = LookupStatsRecorder()
        recorder.record(
            DictionaryLookup.lookup(listOf(rec(0, "dictA", "春秋", "释义")), query(0, "春秋")),
        )
        recorder.record(
            DictionaryLookup.lookup(listOf(rec(0, "dictA", "春秋", "释义")), query(0, "春天")),
        )
        recorder.record(
            DictionaryLookup.lookup(emptyList(), query(0, "春秋")),
        )
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(1, snap.hitCount)
        assertEquals(1, snap.nearCount)
        assertEquals(1, snap.blankCount)
    }
}
