package io.legado.app.core.searchexpand

import io.legado.app.core.searchexpand.synonym.SynonymExpander
import io.legado.app.core.searchexpand.synonym.SynonymOutcome
import io.legado.app.core.searchexpand.synonym.SynonymStatsRecorder
import io.legado.app.core.searchexpand.synonym.SynonymTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SynonymExpander] 同义词扩展单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：原样保留、繁简折叠、异体折叠、同义词挂接、别名不含主词面、
 * 空白剔除留痕、全空白落空态、空输入落空态、别名上限截断、负上限钳默认、超上限钳硬顶、
 * 按下标保序、确定性、画像累计、混合链路；每条用例标注改坏哪条规则会红。
 */
class SynonymTest {

    /** 取 Expanded 分支；非该态直接红，避免空断言。 */
    private fun expanded(result: SynonymOutcome): SynonymOutcome.Expanded {
        assertTrue(result is SynonymOutcome.Expanded)
        return result as SynonymOutcome.Expanded
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: SynonymOutcome): SynonymOutcome.Empty {
        assertTrue(result is SynonymOutcome.Empty)
        return result as SynonymOutcome.Empty
    }

    private fun term(index: Int, surface: String?, tag: String = "dict") =
        SynonymTerm(originalIndex = index, surface = surface, sourceTag = tag)

    // ---- 折叠与挂接 ----

    /** 未命中折叠表与同义词表的词面原样保留，别名为空、原因标 exact；改坏原样口径会红。 */
    @Test
    fun plainTermKeptAsExact() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "春秋"))))
        assertEquals(1, result.variants.size)
        val variant = result.variants.first()
        assertEquals("春秋", variant.normalized)
        assertTrue(variant.aliases.isEmpty())
        assertEquals(listOf("exact"), variant.reasons)
        assertEquals(1, result.trace.exactCount)
    }

    /** 繁体「書」折叠为「书」并挂同义词别名；改坏繁简折叠会红。 */
    @Test
    fun traditionalCharFoldedToSimplified() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "書"))))
        val variant = result.variants.first()
        assertEquals("书", variant.normalized)
        assertTrue(variant.reasons.contains("folded"))
        assertTrue(variant.reasons.contains("synonym"))
        assertEquals(1, result.trace.foldedCount)
    }

    /** 异体「羣」折叠为「群」；改坏异体字折叠会红。 */
    @Test
    fun variantCharFolded() {
        val result = expanded(SynonymExpander.expand(listOf(term(1, "羣"))))
        assertEquals("群", result.variants.first().normalized)
        assertTrue(result.variants.first().reasons.contains("folded"))
    }

    /** 同义词别名按内置表次序挂接；改坏同义词挂接会红。 */
    @Test
    fun synonymAliasesAttachedInTableOrder() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "梦"))))
        val variant = result.variants.first()
        assertEquals(listOf("梦境", "梦乡"), variant.aliases)
        assertTrue(variant.reasons.contains("synonym"))
        assertEquals(1, result.trace.synonymCount)
    }

    /** 别名清单不含主词面自身；改坏自指剔除会红。 */
    @Test
    fun aliasListExcludesHeadword() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "书"))))
        val variant = result.variants.first()
        assertFalse(variant.aliases.contains(variant.normalized))
    }

    // ---- 空白与空态 ----

    /** null / 全角空白词面剔入留痕并回源原始下标；改坏空白剔除会红。 */
    @Test
    fun blankTermsDroppedWithTrace() {
        val result = expanded(
            SynonymExpander.expand(listOf(term(0, "春秋"), term(2, null), term(3, "　 "))),
        )
        assertEquals(1, result.variants.size)
        assertEquals(2, result.trace.droppedBlanks.size)
        assertEquals(2, result.trace.droppedBlanks.first().originalIndex)
    }

    /** 词面全空白落空态并带回完整留痕；改坏全空白兜底会红。 */
    @Test
    fun allBlankTermsGoEmpty() {
        val result = empty(
            SynonymExpander.expand(listOf(term(0, ""), term(1, "　 "))),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 空输入落空态，空白留痕为 0；改坏空输入口径会红。 */
    @Test
    fun emptyInputGoesEmptyWithNoBlanks() {
        val result = empty(SynonymExpander.expand(emptyList()))
        assertEquals(0, result.droppedBlanks.size)
    }

    // ---- 上限截断 ----

    /** 别名超单条上限时按表内次序截断，丢弃条数计入留痕；改坏截断口径会红。 */
    @Test
    fun aliasesCappedPerTermWithTruncationTrace() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "梦")), expandLimit = 1))
        val variant = result.variants.first()
        assertEquals(1, variant.aliases.size)
        assertEquals("梦境", variant.aliases.first())
        assertEquals(1, result.trace.truncatedCount)
    }

    /** 负上限钳回默认值，不崩不空转；改坏下限钳制会红。 */
    @Test
    fun negativeLimitClampedToDefault() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "梦")), expandLimit = -5))
        assertTrue(result.variants.first().aliases.isNotEmpty())
        assertTrue(result.variants.first().aliases.size <= SynonymExpander.MAX_EXPAND_LIMIT)
    }

    /** 超硬顶上限钳到硬顶；改坏上限钳制会红。 */
    @Test
    fun overLimitClampedToMax() {
        val result = expanded(SynonymExpander.expand(listOf(term(0, "梦")), expandLimit = 99))
        assertTrue(result.variants.first().aliases.size <= SynonymExpander.MAX_EXPAND_LIMIT)
    }

    // ---- 保序、确定性与画像 ----

    /** 存活条目按原始下标升序输出；改坏确定性次序会红。 */
    @Test
    fun variantsOrderedByOriginalIndex() {
        val result = expanded(
            SynonymExpander.expand(listOf(term(4, "群"), term(1, "书"), term(2, "春秋"))),
        )
        assertEquals(listOf("书", "春秋", "群"), result.variants.map { it.normalized })
    }

    /** 同输入两次调用结论逐字段一致；改坏确定性会红。 */
    @Test
    fun repeatedExpandDeterministic() {
        val terms = listOf(term(0, "書"), term(1, "羣"), term(2, "梦"))
        val first = SynonymExpander.expand(terms)
        val second = SynonymExpander.expand(terms)
        val f = first as SynonymOutcome.Expanded
        val s = second as SynonymOutcome.Expanded
        assertEquals(f.variants.map { it.normalized }, s.variants.map { it.normalized })
        assertEquals(f.variants.map { it.aliases }, s.variants.map { it.aliases })
    }

    /** 画像累计：扩展态 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = SynonymStatsRecorder()
        recorder.record(SynonymExpander.expand(listOf(term(0, "梦"))))
        recorder.record(SynonymExpander.expand(listOf(term(0, "　 "))))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.expandedCount)
        assertEquals(2, snap.aliasCount)
        assertEquals(1, snap.blankCount)
    }

    /** 混合链路：折叠 + 挂接 + 空白剔除同一轮入账；改坏混合口径会红。 */
    @Test
    fun mixedChainCountsAllBranches() {
        val result = expanded(
            SynonymExpander.expand(listOf(term(0, "書"), term(1, "春秋"), term(2, null))),
        )
        assertEquals(2, result.variants.size)
        assertEquals(1, result.trace.foldedCount)
        assertEquals(1, result.trace.synonymCount)
        assertEquals(1, result.trace.exactCount)
        assertEquals(1, result.trace.droppedBlanks.size)
    }
}
