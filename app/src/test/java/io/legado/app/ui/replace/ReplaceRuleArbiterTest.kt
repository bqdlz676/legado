package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceRuleArbiter] 与 [ReplaceRuleConflictState] 纯裁决状态机单测。
 *
 * 覆盖：单规则 / 无冲突排序 / 部分相交 / 完全包含 / 冲突对记录 / 禁用跳过 / 禁用不报冲突 /
 * 空匹配串拒绝 / 上限截断 / 截断边界 / 环替换标注与剔除 / 幂等 / 三规则链 / 同序号稳定 /
 * 已排序态 / 重置基线 / 相邻不相交 / 空正文；每个 sealed 分支与每条拒绝原因码至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplaceRuleArbiterTest {

    private fun rule(
        seq: Int,
        pattern: String,
        replacement: String = "",
        enabled: Boolean = true,
    ) = ReplaceRuleCandidate(
        seq = seq,
        pattern = pattern,
        replacement = replacement,
        enabled = enabled,
    )

    @Test
    fun `single valid rule enters no conflict state carrying its order`() {
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "甲")), "甲在文中")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1), noConflict.executionOrder)
        assertEquals(1, noConflict.hits.size)
        assertTrue(noConflict.cycles.isEmpty())
    }

    @Test
    fun `non overlapping rules enter no conflict sorted by seq`() {
        val rules = listOf(rule(1, "甲"), rule(2, "乙"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "甲乙")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1, 2), noConflict.executionOrder)
        assertTrue(noConflict.hits.none { it.ruleSeq == 0 })
    }

    @Test
    fun `partial overlap records conflict with smaller seq as winner`() {
        val rules = listOf(rule(1, "abc"), rule(2, "bc"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "abc")

        val conflicted = state as ReplaceRuleConflictState.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        val conflict = conflicted.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
        assertEquals(1, conflict.overlapStart)
        assertEquals(3, conflict.overlapEnd)
    }

    @Test
    fun `fully contained interval records conflict pair with inner range`() {
        val rules = listOf(rule(1, "abc"), rule(2, "b"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "abc")

        val conflicted = state as ReplaceRuleConflictState.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        val conflict = conflicted.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
        assertEquals(1, conflict.overlapStart)
        assertEquals(2, conflict.overlapEnd)
    }

    @Test
    fun `winner is smaller seq regardless of input position`() {
        val rules = listOf(rule(2, "ab"), rule(1, "b"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "ab")

        val conflicted = state as ReplaceRuleConflictState.Conflicted
        val conflict = conflicted.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
    }

    @Test
    fun `disabled rule is skipped from execution order and hit scan`() {
        val rules = listOf(rule(1, "甲", enabled = false), rule(2, "乙"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "甲乙")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(2), noConflict.executionOrder)
        assertTrue(noConflict.hits.all { it.ruleSeq == 2 })
    }

    @Test
    fun `disabled rule overlapping enabled rule reports no conflict`() {
        val rules = listOf(rule(1, "ab", enabled = false), rule(2, "b"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "ab")

        assertTrue(state is ReplaceRuleConflictState.NoConflict)
        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(2), noConflict.executionOrder)
    }

    @Test
    fun `blank pattern enabled rule rejected as empty pattern`() {
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "   ")), "任意正文")

        val rejected = state as ReplaceRuleConflictState.Rejected
        assertEquals(RuleRejectReason.EMPTY_PATTERN, rejected.reason)
        assertEquals(1, rejected.rule?.seq)
        assertTrue(rejected.executionOrder.isEmpty())
    }

    @Test
    fun `over limit rules enter truncated state with real total count`() {
        val rules = (1..ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3)
            .map { rule(it, "x$it") }

        val state = ReplaceRuleArbiter.arbitrate(rules, "")

        val truncated = state as ReplaceRuleConflictState.Truncated
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3, truncated.totalCount)
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT, truncated.retained.size)
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT, truncated.executionOrder.size)
        assertEquals(listOf(1), truncated.executionOrder.take(1))
    }

    @Test
    fun `exactly limit rules are not truncated`() {
        val rules = (1..ReplaceRuleArbiterLimits.MAX_RULE_COUNT)
            .map { rule(it, "x$it") }

        val state = ReplaceRuleArbiter.arbitrate(rules, "")

        assertFalse(state is ReplaceRuleConflictState.Truncated)
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT,
            (state as ReplaceRuleConflictState.NoConflict).executionOrder.size)
    }

    @Test
    fun `cycle replacement pair is flagged but excluded from execution order`() {
        val rules = listOf(
            rule(1, "甲", replacement = "乙"),
            rule(2, "乙", replacement = "甲"),
        )

        val state = ReplaceRuleArbiter.arbitrate(rules, "甲乙")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(1, noConflict.cycles.size)
        val cycle = noConflict.cycles.first()
        assertEquals(1, cycle.firstSeq)
        assertEquals(2, cycle.secondSeq)
        assertEquals("甲", cycle.firstPattern)
        assertEquals("乙", cycle.secondPattern)
        assertTrue(noConflict.executionOrder.isEmpty())
        assertTrue(noConflict.hits.isEmpty())
    }

    @Test
    fun `arbitrate twice on same input yields identical state`() {
        val rules = listOf(rule(1, "abc"), rule(2, "bc"))

        val first = ReplaceRuleArbiter.arbitrate(rules, "abc")
        val second = ReplaceRuleArbiter.arbitrate(rules, "abc")

        assertEquals(first, second)
        val firstConflict = first as ReplaceRuleConflictState.Conflicted
        val secondConflict = second as ReplaceRuleConflictState.Conflicted
        assertEquals(firstConflict.conflicts, secondConflict.conflicts)
        assertEquals(firstConflict.executionOrder, secondConflict.executionOrder)
    }

    @Test
    fun `three rule chain keeps ascending order despite shuffled input`() {
        val rules = listOf(rule(3, "丙"), rule(1, "甲"), rule(2, "乙"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "甲乙丙")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1, 2, 3), noConflict.executionOrder)
    }

    @Test
    fun `same seq keeps input order as stable tiebreak`() {
        val rules = listOf(rule(1, "甲"), rule(1, "乙"))

        val state = ReplaceRuleArbiter.order(rules)

        val ordered = state as ReplaceRuleConflictState.Ordered
        assertEquals(listOf(1, 1), ordered.executionOrder)
        assertEquals("甲", ordered.retained.first().pattern)
        assertEquals("乙", ordered.retained[1].pattern)
    }

    @Test
    fun `order entry returns ordered state without conflict analysis`() {
        val rules = listOf(rule(2, "乙"), rule(1, "甲"))

        val state = ReplaceRuleArbiter.order(rules)

        val ordered = state as ReplaceRuleConflictState.Ordered
        assertEquals(listOf(1, 2), ordered.executionOrder)
        assertEquals(2, ordered.retained.size)
    }

    @Test
    fun `reset event returns empty baseline state`() {
        val busy = ReplaceRuleConflictState.Conflicted(
            executionOrder = listOf(1, 2),
            conflicts = listOf(RuleConflict(1, 2, 0, 1)),
            cycles = emptyList(),
        )

        val state = ReplaceRuleArbiter.reduce(busy, ReplaceRuleArbiterEvent.Reset)

        val baseline = state as ReplaceRuleConflictState.NoConflict
        assertTrue(baseline.executionOrder.isEmpty())
        assertTrue(baseline.hits.isEmpty())
        assertTrue(baseline.cycles.isEmpty())
    }

    @Test
    fun `adjacent non overlapping intervals are not conflicts`() {
        val rules = listOf(rule(1, "ab"), rule(2, "cd"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "abcd")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1, 2), noConflict.executionOrder)
        assertEquals(2, noConflict.hits.size)
    }

    @Test
    fun `empty text with valid rules keeps order and empty hits`() {
        val rules = listOf(rule(1, "甲"), rule(2, "乙"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1, 2), noConflict.executionOrder)
        assertTrue(noConflict.hits.isEmpty())
    }

    @Test
    fun `disabled blank pattern rule does not reject`() {
        val rules = listOf(rule(1, "", enabled = false), rule(2, "甲"))

        val state = ReplaceRuleArbiter.arbitrate(rules, "甲")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(2), noConflict.executionOrder)
    }

    @Test
    fun `submitted event arbitrates the submitted rules`() {
        val event = ReplaceRuleArbiterEvent.RulesSubmitted(
            rules = listOf(rule(1, "ab"), rule(2, "b")),
            text = "ab",
        )

        val state = ReplaceRuleArbiter.reduce(ReplaceRuleConflictState.NoConflict(
            executionOrder = emptyList(),
            hits = emptyList(),
            cycles = emptyList(),
        ), event)

        val conflicted = state as ReplaceRuleConflictState.Conflicted
        assertEquals(listOf(1, 2), conflicted.executionOrder)
        assertEquals(1, conflicted.conflicts.size)
    }
}
