package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 替换裁决决策表回归 pin（ReplacePin 前缀，WB235 专属）。
 *
 * 只钉既有行为，不引入新语义（W22）；既有 [ReplaceRuleArbiterTest] 为功能单测，本件按决策表
 * 角补行锚回归：每条断言注释注明被 pin 的源码行号，常量沿用既有实现，不新增口径。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/replace/ReplaceRuleArbiter.kt
 *  - app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt
 *
 * 纯 JVM，不引平台 / 视图类型；只用既有公开签名，不反射私有成员；本件不跑编译，红绿只认云端 CI。
 */
class ReplacePinArbiterContractTest {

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
    fun `单规则入无冲突态执行序与命中区间回挂`() {
        // Arbiter.kt L27 arbitrate 入口；L44 scanHits 扫描命中；L47-51 落 NoConflict。
        // ConflictState.kt L36 RuleHitInterval 携带 ruleSeq / start / end（end 不含）。
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "甲")), "甲在文中")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1), noConflict.executionOrder)
        assertEquals(1, noConflict.hits.size)
        assertEquals(1, noConflict.hits.first().ruleSeq)
        assertTrue(noConflict.cycles.isEmpty())
    }

    @Test
    fun `乱序输入两规则按序号升序稳定定序`() {
        // Arbiter.kt L41 sortStable；L108-109 sortedBy 稳定排序，同序号保留输入先后。
        val state = ReplaceRuleArbiter.arbitrate(
            listOf(rule(2, "乙"), rule(1, "甲")),
            "甲乙",
        )

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(1, 2), noConflict.executionOrder)
    }

    @Test
    fun `部分相交记冲突对小序号为优先方半开重叠段`() {
        // Arbiter.kt L164 findConflicts；L172-173 序号小者优先；L178-179 重叠段取 max 起点 / min 终点；
        // L184 冲突对按优先方序号、重叠起点排序；L188-189 半开区间相交判定。
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "abc"), rule(2, "bc")), "abc")

        val conflicted = state as ReplaceRuleConflictState.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        val conflict = conflicted.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
        assertEquals(1, conflict.overlapStart)
        assertEquals(3, conflict.overlapEnd)
    }

    @Test
    fun `禁用规则剔除出执行序与命中扫描`() {
        // Arbiter.kt L36 enabled = rules.filter { it.enabled }：禁用规则不参与序、比对与上报。
        val state = ReplaceRuleArbiter.arbitrate(
            listOf(rule(1, "ab", enabled = false), rule(2, "b")),
            "ab",
        )

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(listOf(2), noConflict.executionOrder)
        assertTrue(noConflict.hits.all { it.ruleSeq == 2 })
    }

    @Test
    fun `启用空白匹配串拒绝回传原因码与空执行序`() {
        // Arbiter.kt L37 空白判定；L39 落 Rejected(EMPTY_PATTERN)。
        // ConflictState.kt L148-152 Rejected 态执行序恒为 emptyList。
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "   ")), "任意正文")

        val rejected = state as ReplaceRuleConflictState.Rejected
        assertEquals(RuleRejectReason.EMPTY_PATTERN, rejected.reason)
        assertEquals(1, rejected.rule?.seq)
        assertTrue(rejected.executionOrder.isEmpty())
    }

    @Test
    fun `超上限落截断态记真实总数与前段保留`() {
        // Arbiter.kt L28 超 MAX_RULE_COUNT 闸门；L29 take 前段；L30-34 落 Truncated。
        // ConflictState.kt L163-167 Truncated 携带 totalCount / retained / executionOrder。
        // 常量 MAX_RULE_COUNT=50 锚 ConflictState.kt:93，沿用既有实现，不新增口径。
        val rules = (1..ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3)
            .map { rule(it, "x$it") }

        val state = ReplaceRuleArbiter.arbitrate(rules, "")

        val truncated = state as ReplaceRuleConflictState.Truncated
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3, truncated.totalCount)
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT, truncated.retained.size)
        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT, truncated.executionOrder.size)
        assertEquals(1, truncated.executionOrder.first())
    }

    @Test
    fun `成对环替换标注且成员剔除出执行序`() {
        // Arbiter.kt L42 detectCycles；L129 成对条件 a.replacement==b.pattern 且 b.replacement==a.pattern；
        // L43 executable 剔除环成员；L116-117 cycleMembers 收两条序号。
        val state = ReplaceRuleArbiter.arbitrate(
            listOf(rule(1, "甲", replacement = "乙"), rule(2, "乙", replacement = "甲")),
            "甲乙",
        )

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(1, noConflict.cycles.size)
        val cycle = noConflict.cycles.first()
        assertEquals(1, cycle.firstSeq)
        assertEquals(2, cycle.secondSeq)
        assertTrue(noConflict.executionOrder.isEmpty())
        assertTrue(noConflict.hits.isEmpty())
    }

    @Test
    fun `同规则多段命中不构成规则间冲突`() {
        // Arbiter.kt L170 同 ruleSeq 跳过自身多段；L153-156 顺序字面扫描累加命中区间。
        val state = ReplaceRuleArbiter.arbitrate(listOf(rule(1, "a")), "aa")

        val noConflict = state as ReplaceRuleConflictState.NoConflict
        assertEquals(2, noConflict.hits.size)
        assertTrue(noConflict.conflicts.isEmpty())
    }

    @Test
    fun `排序入口空白规则拒绝且不展开区间比对`() {
        // Arbiter.kt L67 order 入口；L77 空白判定；L79 落 Rejected；本入口不进 L45 findConflicts。
        val state = ReplaceRuleArbiter.order(listOf(rule(1, " ")))

        val rejected = state as ReplaceRuleConflictState.Rejected
        assertEquals(RuleRejectReason.EMPTY_PATTERN, rejected.reason)
        assertTrue(rejected.executionOrder.isEmpty())
    }

    @Test
    fun `提交事件当场裁决重置事件回空基线态`() {
        // Arbiter.kt L99 RulesSubmitted 分派 arbitrate；L100-104 Reset 回 NoConflict 空基线。
        val submitted = ReplaceRuleArbiterEvent.RulesSubmitted(
            rules = listOf(rule(1, "ab"), rule(2, "b")),
            text = "ab",
        )
        val base = ReplaceRuleConflictState.NoConflict(
            executionOrder = emptyList(),
            hits = emptyList(),
            cycles = emptyList(),
        )

        val conflicted = ReplaceRuleArbiter.reduce(base, submitted)
        assertTrue(conflicted is ReplaceRuleConflictState.Conflicted)

        val reset = ReplaceRuleArbiter.reduce(conflicted, ReplaceRuleArbiterEvent.Reset)
        val baseline = reset as ReplaceRuleConflictState.NoConflict
        assertTrue(baseline.executionOrder.isEmpty())
        assertTrue(baseline.hits.isEmpty())
        assertTrue(baseline.cycles.isEmpty())
    }

    @Test
    fun `同输入两次裁决逐字段一致幂等`() {
        // Arbiter.kt L27 纯函数出口：不读时钟、不持可变状态，同一输入两次调用结论逐字段一致。
        val rules = listOf(rule(1, "abc"), rule(2, "bc"))

        val first = ReplaceRuleArbiter.arbitrate(rules, "abc")
        val second = ReplaceRuleArbiter.arbitrate(rules, "abc")

        assertEquals(first, second)
        val firstConflict = first as ReplaceRuleConflictState.Conflicted
        val secondConflict = second as ReplaceRuleConflictState.Conflicted
        assertEquals(firstConflict.conflicts, secondConflict.conflicts)
        assertEquals(firstConflict.executionOrder, secondConflict.executionOrder)
    }
}
