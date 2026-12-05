package io.legado.app.core.a2.replace2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * replace2 三件（Rule / Apply / ReplaceStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：正则 + 替换串 + 作用域三段，非法正则标 invalid 跳过且不死
 * 循环；规则按顺序链式应用，替换成空白标 emptied 并保留原文；统计规则数、命中次数、
 * emptied/invalid 计数逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Replace2Test {

    /** 正常：有效规则替换全部命中片段，命中次数按片段计。 */
    @Test
    fun validRuleReplacesAllMatches() {
        val rule = ReplaceRule("\\d+", "#", RuleScope.ALL)
        val outcome = Replacer.apply("a1b22c", listOf(rule))
        assertEquals("a#b#c", outcome.after)
        assertEquals(2, outcome.hitCount)
        assertEquals(1, outcome.appliedRuleCount)
        assertFalse(outcome.emptied)
    }

    /** 非法：括号不配平的正则编译失败，判 Invalid 不进有效序列。 */
    @Test
    fun malformedRegexMarkedInvalid() {
        val status = ReplaceRules.validate(ReplaceRule("(", "", RuleScope.ALL))
        assertTrue(status is RuleStatus.Invalid)
        assertTrue((status as RuleStatus.Invalid).reason.contains("编译失败"))
    }

    /** 非法：空白模式判 Invalid，不参与替换。 */
    @Test
    fun blankPatternMarkedInvalid() {
        val status = ReplaceRules.validate(ReplaceRule("   ", "x", RuleScope.CONTENT))
        assertTrue(status is RuleStatus.Invalid)
    }

    /** 正常：整批分类拆成 valid / invalid 两份清单。 */
    @Test
    fun classifySplitsValidAndInvalid() {
        val rules = listOf(
            ReplaceRule("a", "b", RuleScope.ALL),
            ReplaceRule("(", "b", RuleScope.ALL),
        )
        val set = ReplaceRules.classify(rules)
        assertTrue(set is RuleSet.NonEmpty)
        val nonEmpty = set as RuleSet.NonEmpty
        assertEquals(1, nonEmpty.valid.size)
        assertEquals(1, nonEmpty.invalid.size)
    }

    /** 兜底：空规则列表判 EmptyRule，不出空壳有效列表。 */
    @Test
    fun emptyRuleListIsEmptyRule() {
        assertTrue(ReplaceRules.classify(emptyList<ReplaceRule>()) is RuleSet.EmptyRule)
    }

    /** 正常：链式顺序生效，后一条规则看到前一条替换后的文本。 */
    @Test
    fun chainAppliesInOrder() {
        val rules = listOf(
            ReplaceRule("\\s+", "", RuleScope.ALL),
            ReplaceRule("ab", "X", RuleScope.ALL),
        )
        val outcome = Replacer.apply("a b", rules)
        assertEquals("X", outcome.after)
        assertEquals(2, outcome.appliedRuleCount)
    }

    /** 边界：作用域不符的规则不参与本链；ALL 规则在任何段都生效。 */
    @Test
    fun scopeRuleFilteredByCurrentSegment() {
        val titleOnly = ReplaceRule("正", "X", RuleScope.TITLE)
        val allRule = ReplaceRule("内", "Y", RuleScope.ALL)
        val titleOutcome = Replacer.apply("正文内容", listOf(titleOnly), RuleScope.CONTENT)
        assertEquals("正文内容", titleOutcome.after)
        val allOutcome = Replacer.apply("正文内容", listOf(allRule), RuleScope.CONTENT)
        assertEquals("正文Y容", allOutcome.after)
    }

    /** 非法：坏规则在链内跳过，不打断整批处理，计入 invalidCount。 */
    @Test
    fun invalidRuleSkippedInChain() {
        val outcome = Replacer.apply("abc", listOf(ReplaceRule("(", "", RuleScope.ALL)))
        assertEquals("abc", outcome.after)
        assertEquals(1, outcome.invalidCount)
        assertEquals(0, outcome.appliedRuleCount)
    }

    /** 边界：替换结果成空白时标 emptied，回退保留原文，不交付空块。 */
    @Test
    fun wipedResultKeepsOriginalAndMarksEmptied() {
        val rule = ReplaceRule(".*", "", RuleScope.ALL)
        val outcome = Replacer.apply("整段正文", listOf(rule))
        assertTrue(outcome.emptied)
        assertEquals("整段正文", outcome.after)
        assertEquals("整段正文", outcome.original)
    }

    /** 兜底：空原文直接原样返回，不进入规则遍历。 */
    @Test
    fun emptyTextReturnsOriginal() {
        val outcome = Replacer.apply("", listOf(ReplaceRule("a", "b", RuleScope.ALL)))
        assertEquals("", outcome.after)
        assertEquals(0, outcome.hitCount)
        assertFalse(outcome.emptied)
    }

    /** 边界：规则无命中不计入 appliedRuleCount。 */
    @Test
    fun nonMatchingRuleNotCountedApplied() {
        val outcome = Replacer.apply("abc", listOf(ReplaceRule("z", "q", RuleScope.ALL)))
        assertEquals(0, outcome.appliedRuleCount)
        assertEquals(0, outcome.hitCount)
    }

    /** 对账：统计器计入规则数、命中、emptied 与 invalid，快照逐项核对。 */
    @Test
    fun statsCountRulesHitsAndMarks() {
        val recorder = ReplaceStatsRecorder()
        recorder.record(Replacer.apply("a1b", listOf(ReplaceRule("\\d", "#", RuleScope.ALL))))
        recorder.record(Replacer.apply("整段", listOf(ReplaceRule(".*", "", RuleScope.ALL))))
        recorder.record(Replacer.apply("abc", listOf(ReplaceRule("(", "", RuleScope.ALL))))
        val stats = recorder.snapshot()
        // 规则数：1 有效 + 1 emptied 链内有效 + 1 非法 = 3；命中 1+2（.* 计入末尾空匹配）= 3；emptied 1；invalid 1。
        assertEquals(3L, stats.ruleCount)
        assertEquals(3L, stats.hitCount)
        assertEquals(1L, stats.emptiedCount)
        assertEquals(1L, stats.invalidCount)
    }

    /** 兜底：无记录统计快照归零，与空基线一致。 */
    @Test
    fun emptyRecorderMatchesBaseline() {
        assertEquals(ReplaceStats.Empty, ReplaceStatsRecorder().snapshot())
    }
}
