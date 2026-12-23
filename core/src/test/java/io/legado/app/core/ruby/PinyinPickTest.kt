package io.legado.app.core.ruby

import io.legado.app.core.ruby.pinyin.PinyinCandidate
import io.legado.app.core.ruby.pinyin.PinyinContext
import io.legado.app.core.ruby.pinyin.PinyinFallback
import io.legado.app.core.ruby.pinyin.PinyinMark
import io.legado.app.core.ruby.pinyin.PinyinPicker
import io.legado.app.core.ruby.pinyin.PinyinScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PinyinPicker] 多音字取音单测（纯 JVM，只用 org.junit；浮点断言带容差）。
 *
 * 断言回源生产件口径：词频择优、搭配命中加成、同分先出现、空候选 / 零频兜底、非汉字非法、
 * 重复候选去重、留痕非空、确定性逐位一致；每条用例标注「改坏哪条规则会让它红」。
 */
class PinyinPickTest {

    private fun cand(
        reading: String,
        weight: Double,
        collocations: List<String> = emptyList(),
        index: Int = 0,
    ) = PinyinCandidate(reading, weight, collocations, index)

    private fun ctx(vararg words: String) =
        words.mapIndexed { i, w -> PinyinContext(w, i) }

    @Test
    fun `highestWeightReadingSelectedPlain`() {
        // 红点：词频高者未被选中，或三态误标兜底 / 非法。
        val choices = listOf(
            cand("cháng", 1.0, listOf("长短"), 0),
            cand("zhǎng", 0.2, listOf("生长"), 1),
        )
        val result = PinyinPicker.pick('长', choices, ctx("长短"), 1000L)
        assertEquals("cháng", result.reading)
        assertEquals(PinyinMark.PLAIN, result.mark)
        assertEquals(1, result.contextHits)
        assertEquals(1.5, result.score, 1e-6)
    }

    @Test
    fun `collocationBonusOutranksFrequency`() {
        // 红点：搭配消歧未反超词频，或加成分量被算成与词频同级。
        val choices = listOf(
            cand("háng", 1.0, listOf("银行"), 0),
            cand("xíng", 0.6, listOf("行走"), 1),
        )
        val result = PinyinPicker.pick('行', choices, ctx("行走"), 1000L)
        assertEquals("xíng", result.reading)
        assertEquals(1, result.contextHits)
        assertEquals(1.1, result.score, 1e-6)
    }

    @Test
    fun `tieBreaksByFirstSeenIndex`() {
        // 红点：同分未取先出现者，tie-break 漂移。
        val choices = listOf(
            cand("pō", 1.0, index = 1),
            cand("bō", 1.0, index = 0),
        )
        val result = PinyinPicker.pick('泊', choices, emptyList(), 1000L)
        assertEquals("bō", result.reading)
    }

    @Test
    fun `tieEpsilonNearEqualStillBreaksByIndex`() {
        // 红点：容差区间内被当作严格高低替换，先出现者落败。
        val choices = listOf(
            cand("jiā", 1.0, index = 1),
            cand("jiá", 1.0 + 1e-12, index = 0),
        )
        val result = PinyinPicker.pick('夹', choices, emptyList(), 1000L)
        assertEquals("jiá", result.reading)
    }

    @Test
    fun `emptyCandidatesFallbackOriginalChar`() {
        // 红点：无候选时猜读音或崩，而非回落原字留痕。
        val result = PinyinPicker.pick('长', emptyList(), emptyList(), 1000L)
        assertEquals(PinyinMark.FALLBACK, result.mark)
        assertEquals("长", result.reading)
        assertEquals(0, result.contextHits)
    }

    @Test
    fun `zeroAndNegativeWeightsFallback`() {
        // 红点：零频 / 负权重脏数据被当成有效词频择优。
        val choices = listOf(
            cand("a", 0.0, index = 0),
            cand("b", -0.5, index = 1),
        )
        val result = PinyinPicker.pick('长', choices, emptyList(), 1000L)
        assertEquals(PinyinMark.FALLBACK, result.mark)
        assertEquals("长", result.reading)
    }

    @Test
    fun `nonHanCharInvalid`() {
        // 红点：拉丁字母被猜读音，或非法态留空串未标 INVALID。
        val result = PinyinPicker.pick('A', listOf(cand("a", 1.0)), emptyList(), 1000L)
        assertEquals(PinyinMark.INVALID, result.mark)
        assertEquals("", result.reading)
    }

    @Test
    fun `whitespaceCharInvalid`() {
        // 红点：空白字符进入打分链路。
        val result = PinyinPicker.pick(' ', emptyList(), emptyList(), 1000L)
        assertEquals(PinyinMark.INVALID, result.mark)
    }

    @Test
    fun `duplicateReadingsMergedBeforeScoring`() {
        // 红点：重复读音未去重，打分虚增；合并后搭配取并集仍可命中。
        val choices = listOf(
            cand("lè", 0.8, listOf("快乐"), 0),
            cand("lè", 1.0, listOf("乐意"), 1),
        )
        val result = PinyinPicker.pick('乐', choices, ctx("乐意"), 1000L)
        assertEquals("lè", result.reading)
        assertEquals(1, result.contextHits)
    }

    @Test
    fun `unrelatedContextGivesNoBonus`() {
        // 红点：搭配未命中仍被加成，或命中计数虚增。
        val choices = listOf(cand("cháng", 1.0, listOf("长短"), 0))
        val result = PinyinPicker.pick('长', choices, ctx("别的词"), 1000L)
        assertEquals(0, result.contextHits)
        assertEquals(1.0, result.score, 1e-6)
    }

    @Test
    fun `reasonTraceIsNonEmptyOnEveryBranch`() {
        // 红点：兜底 / 非法 / 正常任一分支留痕为空串，静默兜底。
        val ok = PinyinPicker.pick('长', listOf(cand("cháng", 1.0)), emptyList(), 1000L)
        val fb = PinyinPicker.pick('长', emptyList(), emptyList(), 1000L)
        val bad = PinyinPicker.pick('x', emptyList(), emptyList(), 1000L)
        assertTrue(ok.reason.isNotBlank())
        assertTrue(fb.reason.isNotBlank())
        assertTrue(bad.reason.isNotBlank())
        assertTrue(ok.reason.contains("cháng"))
    }

    @Test
    fun `deterministicSameInputTwiceIdentical`() {
        // 红点：同输入两次推演读音 / 打分 / 命中不一致（随机或序漂移）。
        val choices = listOf(
            cand("zhǎng", 0.9, listOf("生长"), 0),
            cand("cháng", 1.0, listOf("长短"), 1),
        )
        val first = PinyinPicker.pick('长', choices, ctx("生长"), 2000L)
        val second = PinyinPicker.pick('长', choices, ctx("生长"), 2000L)
        assertEquals(first.reading, second.reading)
        assertEquals(first.score, second.score, 1e-6)
        assertEquals(first.contextHits, second.contextHits)
    }

    @Test
    fun `scorerPickNullOnEmptyTable`() {
        // 红点：空候选表择优返非空，门面兜底闸被绕过。
        assertEquals(null, PinyinScorer.pick(emptyList(), emptySet()))
    }

    @Test
    fun `hanCharRangeRejectsLatinAndDigits`() {
        // 红点：汉字区间判定把字母 / 数字纳入取音范围。
        assertTrue(PinyinFallback.isHanChar('长'))
        assertTrue(PinyinFallback.isHanChar('㐀'))
        assertFalse(PinyinFallback.isHanChar('9'))
        assertFalse(PinyinFallback.isHanChar('，'))
    }
}
