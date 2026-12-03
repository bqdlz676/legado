package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冲突裁决模型与密封态回归 pin（ReplacePin 前缀，WB235 专属）。
 *
 * 只钉既有行为，不引入新语义（W22）；本件直接钉 [ReplaceRuleConflictState] 五态、数据镜像、
 * 原因码枚举与集中阈值的字段回挂，每条断言注释注明被 pin 的源码行号；常量沿用既有实现，不新增口径。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt
 *
 * 纯 JVM，不引平台 / 视图类型；只用既有公开签名，不反射私有成员；本件不跑编译，红绿只认云端 CI。
 */
class ReplacePinConflictContractTest {

    private fun candidate(seq: Int, pattern: String) = ReplaceRuleCandidate(
        seq = seq,
        pattern = pattern,
        replacement = "",
        enabled = true,
    )

    @Test
    fun `规则数上限常量沿用既有取值五十`() {
        // ConflictState.kt L83 阈值对象；L93 MAX_RULE_COUNT=50（沿用既有实现，不新增口径）。
        assertEquals(50, ReplaceRuleArbiterLimits.MAX_RULE_COUNT)
    }

    @Test
    fun `拒绝态携带规则与原因码执行序恒空`() {
        // ConflictState.kt L148 Rejected；L149 rule 回挂触发规则；L150 reason 原因码；L152 执行序 emptyList。
        val rejected = ReplaceRuleConflictState.Rejected(
            rule = candidate(1, "x"),
            reason = RuleRejectReason.EMPTY_PATTERN,
        )

        assertEquals(RuleRejectReason.EMPTY_PATTERN, rejected.reason)
        assertEquals(1, rejected.rule?.seq)
        assertTrue(rejected.executionOrder.isEmpty())
    }

    @Test
    fun `拒绝态规则可空表示规则尚不可知`() {
        // ConflictState.kt L149 rule: ReplaceRuleCandidate? —— 规则尚不可知时为 null，禁 null 兜底转空态。
        val rejected = ReplaceRuleConflictState.Rejected(
            rule = null,
            reason = RuleRejectReason.EMPTY_PATTERN,
        )

        assertNull(rejected.rule)
        assertTrue(rejected.executionOrder.isEmpty())
    }

    @Test
    fun `无冲突态回挂执行序命中区间与环标注`() {
        // ConflictState.kt L123 NoConflict；L124 executionOrder；L125 hits；L126 cycles。
        // L36 RuleHitInterval(ruleSeq, start, end)。
        val noConflict = ReplaceRuleConflictState.NoConflict(
            executionOrder = listOf(1),
            hits = listOf(RuleHitInterval(ruleSeq = 1, start = 0, end = 1)),
            cycles = emptyList(),
        )

        assertEquals(listOf(1), noConflict.executionOrder)
        assertEquals(1, noConflict.hits.size)
        assertEquals(0, noConflict.hits.first().start)
        assertEquals(1, noConflict.hits.first().end)
        assertTrue(noConflict.cycles.isEmpty())
    }

    @Test
    fun `有冲突态回挂执行序与冲突对清单`() {
        // ConflictState.kt L136 Conflicted；L137 executionOrder；L138 conflicts；L139 cycles。
        // L50 RuleConflict(winnerSeq, loserSeq, overlapStart, overlapEnd)。
        val conflicted = ReplaceRuleConflictState.Conflicted(
            executionOrder = listOf(1, 2),
            conflicts = listOf(RuleConflict(winnerSeq = 1, loserSeq = 2, overlapStart = 0, overlapEnd = 1)),
            cycles = emptyList(),
        )

        assertEquals(listOf(1, 2), conflicted.executionOrder)
        assertEquals(1, conflicted.conflicts.size)
        assertEquals(1, conflicted.conflicts.first().winnerSeq)
        assertEquals(2, conflicted.conflicts.first().loserSeq)
        assertTrue(conflicted.cycles.isEmpty())
    }

    @Test
    fun `已排序态回挂执行序与保留规则镜像`() {
        // ConflictState.kt L111 Ordered；L112 executionOrder；L113 retained 按执行序排列。
        val retained = listOf(candidate(1, "甲"), candidate(2, "乙"))
        val ordered = ReplaceRuleConflictState.Ordered(
            executionOrder = listOf(1, 2),
            retained = retained,
        )

        assertEquals(listOf(1, 2), ordered.executionOrder)
        assertEquals(2, ordered.retained.size)
        assertEquals("甲", ordered.retained.first().pattern)
    }

    @Test
    fun `截断态回挂真实总数前段与执行序`() {
        // ConflictState.kt L163 Truncated；L164 totalCount 真实总数；L165 retained 前段；L166 executionOrder。
        val retained = listOf(candidate(1, "x1"))
        val truncated = ReplaceRuleConflictState.Truncated(
            totalCount = ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3,
            retained = retained,
            executionOrder = listOf(1),
        )

        assertEquals(ReplaceRuleArbiterLimits.MAX_RULE_COUNT + 3, truncated.totalCount)
        assertEquals(1, truncated.retained.size)
        assertEquals(listOf(1), truncated.executionOrder)
    }

    @Test
    fun `拒绝原因码仅空白匹配串一项`() {
        // ConflictState.kt L75 enum RuleRejectReason；L77 EMPTY_PATTERN；当前密封仅此一码。
        assertEquals(1, RuleRejectReason.entries.size)
        assertEquals(RuleRejectReason.EMPTY_PATTERN, RuleRejectReason.entries.first())
    }

    @Test
    fun `五态同属裁决链路密封接口`() {
        // ConflictState.kt L99 sealed interface ReplaceRuleConflictState：Ordered / NoConflict /
        // Conflicted / Rejected / Truncated 五分支均可按态穷尽，禁 null 兜底。
        val states: List<ReplaceRuleConflictState> = listOf(
            ReplaceRuleConflictState.Ordered(executionOrder = listOf(1), retained = listOf(candidate(1, "甲"))),
            ReplaceRuleConflictState.NoConflict(executionOrder = listOf(1), hits = emptyList(), cycles = emptyList()),
            ReplaceRuleConflictState.Conflicted(executionOrder = listOf(1), conflicts = emptyList(), cycles = emptyList()),
            ReplaceRuleConflictState.Rejected(rule = null, reason = RuleRejectReason.EMPTY_PATTERN),
            ReplaceRuleConflictState.Truncated(
                totalCount = 1,
                retained = listOf(candidate(1, "甲")),
                executionOrder = listOf(1),
            ),
        )

        assertEquals(5, states.size)
        assertTrue(states.all { it is ReplaceRuleConflictState })
    }
}
