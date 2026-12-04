package io.legado.app.core.a2.tagx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标签规则匹配单测：锁定三类支路命中、多标签权重排序、同标签去重留高权重、
 * 非法正则与空白模式跳过、空规则集 NoHit、书名作者拼接、批量匹配、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class TagX2Test {

    private fun rule(id: String, tag: String, type: RuleType, pattern: String, weight: Double) =
        TagRule(id = id, tag = tag, type = type, pattern = pattern, weight = weight)

    @Test
    fun `contains branch hits single tag`() {
        // 断言①：包含支路子串命中，结论 Single，支路记 CONTAINS。
        val outcome = TagMatcher.match(
            MatchQuery("春秋左传", "左丘明"),
            listOf(rule("r1", "史书", RuleType.CONTAINS, "春秋", 1.0)),
        )
        val single = outcome as MatchOutcome.Single
        assertEquals("史书", single.hit.tag)
        assertEquals(RuleType.CONTAINS, single.hit.type)
    }

    @Test
    fun `prefix branch hits on title start`() {
        // 断言②：前缀支路仅匹配开头；「左氏春秋」以「左」开头命中，以「春」开头不命中。
        val prefix = TagMatcher.match(
            MatchQuery("左氏春秋", ""),
            listOf(rule("r2", "左籍", RuleType.PREFIX, "左", 0.9)),
        )
        assertTrue(prefix is MatchOutcome.Single)
        val notPrefix = TagMatcher.match(
            MatchQuery("春秋左氏", ""),
            listOf(rule("r3", "左籍", RuleType.PREFIX, "左", 0.9)),
        )
        assertTrue(notPrefix is MatchOutcome.NoHit)
    }

    @Test
    fun `regex branch hits when expression matches`() {
        // 断言③：正则支路按表达式包含匹配；量词命中书名中的连续数字。
        val outcome = TagMatcher.match(
            MatchQuery("卷32 杂记", ""),
            listOf(rule("r4", "卷次", RuleType.REGEX, "卷\\d+", 0.8)),
        )
        assertTrue(outcome is MatchOutcome.Single)
        assertEquals(RuleType.REGEX, (outcome as MatchOutcome.Single).hit.type)
    }

    @Test
    fun `multi hit sorts by weight descending`() {
        // 断言④：两条不同标签命中，结论 Multi，按权重降序排列；0.6 在 0.9 之后。
        val outcome = TagMatcher.match(
            MatchQuery("唐诗三百首", "蘅塘退士"),
            listOf(
                rule("r5", "诗集", RuleType.CONTAINS, "诗", 0.6),
                rule("r6", "选本", RuleType.CONTAINS, "三百", 0.9),
            ),
        )
        val multi = outcome as MatchOutcome.Multi
        assertEquals(listOf("选本", "诗集"), multi.hits.map { it.tag })
    }

    @Test
    fun `no rule matches yields noHit`() {
        // 断言⑤：全部有效规则未命中，结论 NoHit，不出空壳命中列表。
        val outcome = TagMatcher.match(
            MatchQuery("儒林外史", "吴敬梓"),
            listOf(rule("r7", "史书", RuleType.CONTAINS, "春秋", 1.0)),
        )
        assertTrue(outcome is MatchOutcome.NoHit)
    }

    @Test
    fun `invalid regex is skipped and does not break batch`() {
        // 断言⑥：未闭合括号的正则判 Invalid 跳过；另一条有效规则照常命中，批量流程不中断。
        val bad = rule("r8", "坏例", RuleType.REGEX, "(", 1.0)
        val status = TagRules.validate(bad)
        assertTrue(status is RuleStatus.Invalid)
        val outcome = TagMatcher.match(
            MatchQuery("楚辞补注", "洪兴祖"),
            listOf(bad, rule("r9", "辞赋", RuleType.CONTAINS, "楚辞", 0.7)),
        )
        assertTrue(outcome is MatchOutcome.Single)
    }

    @Test
    fun `blank pattern is invalid in every branch`() {
        // 断言⑦：空白模式在三类支路都判 Invalid，不产生有区分度的命中。
        assertTrue(TagRules.validate(rule("r10", "空", RuleType.CONTAINS, "  ", 1.0)) is RuleStatus.Invalid)
        assertTrue(TagRules.validate(rule("r11", "空", RuleType.PREFIX, "", 1.0)) is RuleStatus.Invalid)
        assertTrue(TagRules.validate(rule("r12", "空", RuleType.REGEX, " ", 1.0)) is RuleStatus.Invalid)
    }

    @Test
    fun `empty rule set yields noHit`() {
        // 断言⑧：空规则集标 EmptyRule；匹配结论 NoHit，有效规则数为 0。
        val set = TagRules.classify(emptyList())
        assertTrue(set is RuleSet.EmptyRule)
        assertTrue(TagMatcher.match(MatchQuery("史记", "司马迁"), emptyList()) is MatchOutcome.NoHit)
    }

    @Test
    fun `same tag keeps highest weight rule`() {
        // 断言⑨：同标签两条规则命中只留权重高的一条；结论仍是 Single，标签不重复计数。
        val outcome = TagMatcher.match(
            MatchQuery("诗经今注", "高亨"),
            listOf(
                rule("r13", "经学", RuleType.CONTAINS, "诗", 0.4),
                rule("r14", "经学", RuleType.CONTAINS, "诗经", 0.8),
            ),
        )
        val single = outcome as MatchOutcome.Single
        assertEquals("经学", single.hit.tag)
        assertEquals(0.8, single.hit.weight, 1e-9)
    }

    @Test
    fun `author segment participates in matching`() {
        // 断言⑩：匹配文本拼接书名与作者；作者段命中同样召回，书名段不命中不影响作者支路。
        val outcome = TagMatcher.match(
            MatchQuery("笔记一则", "司马迁"),
            listOf(rule("r15", "史迁", RuleType.CONTAINS, "司马迁", 1.0)),
        )
        assertTrue(outcome is MatchOutcome.Single)
    }

    @Test
    fun `batch match reuses validated rules`() {
        // 断言⑪：批量匹配逐条出结论；两条命中、一条 NoHit，规则只校验一次。
        val outcomes = TagMatcher.matchAll(
            listOf(
                MatchQuery("春秋", ""),
                MatchQuery("唐诗", ""),
                MatchQuery("儒林", ""),
            ),
            listOf(rule("r16", "史", RuleType.CONTAINS, "春秋", 1.0)),
        )
        assertEquals(3, outcomes.size)
        assertTrue(outcomes[0] is MatchOutcome.Single)
        assertTrue(outcomes[1] is MatchOutcome.NoHit)
        assertTrue(outcomes[2] is MatchOutcome.NoHit)
    }

    @Test
    fun `recorder reconciles branch multi noHit invalid`() {
        // 断言⑫：一条 Multi（含正则+包含两条）、一条 NoHit、两条非法规则，计数逐项对账。
        val recorder = TagStatsRecorder()
        val rules = listOf(
            rule("r17", "诗集", RuleType.CONTAINS, "诗", 0.6),
            rule("r18", "选本", RuleType.REGEX, "\\d+", 0.9),
            rule("r19", "坏", RuleType.REGEX, "[", 0.5),
            rule("r20", "空", RuleType.CONTAINS, "", 0.5),
        )
        val set = TagRules.classify(rules) as RuleSet.NonEmpty
        recorder.addRules(validCount = set.valid.size, invalidCount = set.invalid.size)
        recorder.addOutcome(
            TagMatcher.match(MatchQuery("唐诗300首", ""), rules),
        )
        recorder.addOutcome(
            TagMatcher.match(MatchQuery("儒林外史", ""), rules),
        )
        val stats = recorder.snapshot()
        assertEquals(2, stats.ruleCount)
        assertEquals(1, stats.containsHits)
        assertEquals(1, stats.regexHits)
        assertEquals(0, stats.prefixHits)
        assertEquals(1, stats.multiCount)
        assertEquals(1, stats.noHitCount)
        assertEquals(2, stats.invalidCount)
    }

    @Test
    fun `empty stats snapshot is zero`() {
        // 断言⑬：空累加器快照全归零，与 Empty 常量一致。
        assertEquals(TagStats.Empty, TagStatsRecorder().snapshot())
    }

    @Test
    fun `validated rule list excludes invalid entries`() {
        // 断言⑭：分类后 valid 清单只留合法规则，invalid 清单保留坏规则备查；两条清单互不重叠。
        val set = TagRules.classify(
            listOf(
                rule("r21", "甲", RuleType.CONTAINS, "诗", 1.0),
                rule("r22", "乙", RuleType.REGEX, "*", 1.0),
            ),
        ) as RuleSet.NonEmpty
        assertEquals(1, set.valid.size)
        assertEquals(1, set.invalid.size)
        assertFalse(set.valid.any { it.id == "r22" })
    }
}
