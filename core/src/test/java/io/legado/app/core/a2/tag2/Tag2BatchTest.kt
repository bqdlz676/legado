package io.legado.app.core.a2.tag2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tag2 三件（TagRuleMatcher / PriorityArbiter / Tag2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：包含 / 前缀 / 正则三支路；多命中按优先级降序、同优先级 id 升序
 * 确定性取舍；坏正则跳过不打断批量；空策略集或空白文本落 invalid；得分 = 优先级折算 + 支路加成。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Tag2BatchTest {

    private fun policy(id: String, tag: String, mode: TagMatchMode, pattern: String, priority: Int) =
        TagPolicy(id = id, tag = tag, mode = mode, pattern = pattern, priority = priority)

    /** 正常：包含支路子串命中。 */
    @Test
    fun containsBranchMatches() {
        val match = TagRuleMatcher.match(
            listOf(policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5)),
            "科幻小说",
        )
        assertTrue(match.matched)
        assertEquals("a", match.policyId)
        assertEquals("科幻", match.tag)
    }

    /** 正常：前缀支路按开头命中。 */
    @Test
    fun prefixBranchMatches() {
        val match = TagRuleMatcher.match(
            listOf(policy("b", "长篇", TagMatchMode.PREFIX, "长篇", 5)),
            "长篇连载",
        )
        assertTrue(match.matched)
        assertEquals("b", match.policyId)
    }

    /** 正常：正则支路按表达式命中。 */
    @Test
    fun regexBranchMatches() {
        val match = TagRuleMatcher.match(
            listOf(policy("c", "修仙", TagMatchMode.REGEX, "^修", 8)),
            "修仙外传",
        )
        assertTrue(match.matched)
        assertEquals("c", match.policyId)
    }

    /** 无命中：策略集合法但文本不匹配，标 assumed 空结论，不是 null。 */
    @Test
    fun noMatchReturnsAssumedEmpty() {
        val match = TagRuleMatcher.match(
            listOf(policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5)),
            "历史演义",
        )
        assertFalse(match.matched)
        assertEquals("", match.policyId)
        assertEquals(Tag2Verdict.Assumed, match.verdict)
    }

    /** 仲裁：多条命中时高优先级策略胜出。 */
    @Test
    fun higherPriorityWins() {
        val policies = listOf(
            policy("low", "配角", TagMatchMode.CONTAINS, "长篇", 3),
            policy("high", "主角", TagMatchMode.CONTAINS, "长篇", 9),
        )
        val match = TagRuleMatcher.match(policies, "长篇作品")
        assertEquals("high", match.policyId)
    }

    /** 仲裁：同优先级按策略标识字典序破平，结果确定可复现。 */
    @Test
    fun tiePriorityBrokenByIdAscending() {
        val policies = listOf(
            policy("z", "后", TagMatchMode.CONTAINS, "x", 5),
            policy("a", "先", TagMatchMode.CONTAINS, "x", 5),
        )
        val match = TagRuleMatcher.match(policies, "x")
        assertEquals("a", match.policyId)
    }

    /** 冲突：多规则同时命中时结论标 clamped（走仲裁支路）。 */
    @Test
    fun multiMatchMarksClamped() {
        val policies = listOf(
            policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5),
            policy("b", "长篇", TagMatchMode.CONTAINS, "长篇", 5),
        )
        val match = TagRuleMatcher.match(policies, "科幻长篇")
        assertTrue(match.matched)
        assertEquals(Tag2Verdict.Clamped, match.verdict)
    }

    /** 健壮：坏正则跳过，其余有效策略照常命中。 */
    @Test
    fun invalidRegexSkippedButValidRuleStillMatches() {
        val policies = listOf(
            policy("bad", "坏", TagMatchMode.REGEX, "[未闭合", 1),
            policy("ok", "科幻", TagMatchMode.CONTAINS, "科幻", 5),
        )
        val match = TagRuleMatcher.match(policies, "科幻作品")
        assertTrue(match.matched)
        assertEquals("ok", match.policyId)
    }

    /** 非法输入：仅有的策略是坏正则，无命中且判 invalid。 */
    @Test
    fun onlyInvalidRegexIsInvalid() {
        val match = TagRuleMatcher.match(
            listOf(policy("bad", "坏", TagMatchMode.REGEX, "((", 1)),
            "任意文本",
        )
        assertFalse(match.matched)
        assertEquals(Tag2Verdict.Invalid, match.verdict)
    }

    /** 非法输入：策略集为空判 invalid，不抛异常。 */
    @Test
    fun emptyPolicyListIsInvalid() {
        val match = TagRuleMatcher.match(emptyList(), "文本")
        assertFalse(match.matched)
        assertEquals(Tag2Verdict.Invalid, match.verdict)
    }

    /** 非法输入：待匹配文本空白判 invalid。 */
    @Test
    fun blankTextIsInvalid() {
        val match = TagRuleMatcher.match(
            listOf(policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5)),
            "   ",
        )
        assertEquals(Tag2Verdict.Invalid, match.verdict)
    }

    /** 正常：得分 = 优先级折算 + 正则支路加成。 */
    @Test
    fun scoreCombinesPriorityAndModeBonus() {
        val match = TagRuleMatcher.match(
            listOf(policy("c", "修仙", TagMatchMode.REGEX, "^修", 8)),
            "修仙",
        )
        assertEquals(0.08 + 0.10, match.score, 1e-9)
    }

    /** 仲裁：决议给出胜出者与其余候选次序。 */
    @Test
    fun arbiterDecisionListsRunnersUp() {
        val policies = listOf(
            policy("z", "后", TagMatchMode.CONTAINS, "x", 5),
            policy("a", "先", TagMatchMode.CONTAINS, "x", 5),
            policy("m", "中", TagMatchMode.CONTAINS, "x", 5),
        )
        val decision = PriorityArbiter.decide(policies)
        assertEquals("a", decision.chosenId)
        assertEquals(listOf("m", "z"), decision.runnersUp)
        assertTrue(decision.tieBroken)
    }

    /** 正常：统计累加命中、冲突、非法计数与平均得分。 */
    @Test
    fun recorderAggregatesTagFacts() {
        val recorder = Tag2StatsRecorder()
        val hit = TagRuleMatcher.match(
            listOf(policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5)),
            "科幻",
        )
        recorder.record(hit, policyCount = 1, conflict = false)
        val conflict = TagRuleMatcher.match(
            listOf(
                policy("a", "科幻", TagMatchMode.CONTAINS, "科幻", 5),
                policy("b", "长篇", TagMatchMode.CONTAINS, "长篇", 5),
            ),
            "科幻长篇",
        )
        recorder.record(conflict, policyCount = 2, conflict = true)
        val miss = TagRuleMatcher.match(emptyList(), "文本")
        recorder.record(miss, policyCount = 0, conflict = false)

        val stats = recorder.snapshot()
        assertEquals(2, stats.matchCount)
        assertEquals(1, stats.conflictCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.avgScore > 0.0)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Tag2StatsRecorder().snapshot()
        assertEquals(Tag2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgScore, 1e-9)
    }
}
