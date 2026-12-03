package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceChainRunner] 与 [ReplaceChainState] 规则链串行应用 / 短路判定纯函数单测。
 *
 * 覆盖：空规则列表 / 空源串 / 单规则字面替换 / 规则串行接力 / 未命中空痕 / 短路中断 / 不短路跑完整链 /
 * 空模式拒绝 / 反斜杠结尾拒绝 / 圆括号不配对拒绝 / 方括号不配对拒绝 / 配对括号放行 / 结果超长拒绝 /
 * 结果恰为上限放行 / 串行次数超限拒绝 / 恰为上限放行 / 留痕字段回挂 / 幂等 / 非法模式整链不部分放行 /
 * 事件提交迁移 / 事件重置基线 / 空替换串删除命中；每个 sealed 分支与每条拒绝原因码至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplaceChainRunnerTest {

    private fun rule(pattern: String, replacement: String) =
        ReplaceChainRule(pattern = pattern, replacement = replacement)

    private fun applied(state: ReplaceChainState): ReplaceChainState.Applied =
        state as ReplaceChainState.Applied

    private fun rejected(state: ReplaceChainState): ReplaceChainState.Rejected =
        state as ReplaceChainState.Rejected

    @Test
    fun `empty rule list rejected with empty rule list reason`() {
        val state = ReplaceChainRunner.run(source = "abc", rules = emptyList(), maxResultLength = 100, shortCircuit = false)

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.EMPTY_RULE_LIST, rejected.reason)
        assertEquals(-1, rejected.offendingRuleIndex)
        assertEquals("", rejected.offendingPattern)
    }

    @Test
    fun `empty source returned unchanged without traces`() {
        val rules = listOf(rule("a", "x"))

        val state = ReplaceChainRunner.run(source = "", rules = rules, maxResultLength = 100, shortCircuit = false)

        assertTrue(state is ReplaceChainState.EmptySource)
    }

    @Test
    fun `single rule literal replacement applied to whole text`() {
        val state = ReplaceChainRunner.run(
            source = "abcabc",
            rules = listOf(rule("a", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val applied = applied(state)
        assertEquals("xbcxbc", applied.result)
        assertEquals(1, applied.traces.size)
        assertEquals(2, applied.traces.first().hitCount)
    }

    @Test
    fun `rules apply serially on text rewritten by predecessor`() {
        val rules = listOf(rule("a", "x"), rule("x", "y"))

        val state = ReplaceChainRunner.run(source = "a", rules = rules, maxResultLength = 100, shortCircuit = false)

        assertEquals("y", applied(state).result)
        assertEquals(2, applied(state).traces.size)
    }

    @Test
    fun `rule with no hit leaves text and records zero hit trace`() {
        val state = ReplaceChainRunner.run(
            source = "abc",
            rules = listOf(rule("z", "q")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val applied = applied(state)
        assertEquals("abc", applied.result)
        val trace = applied.traces.first()
        assertEquals(0, trace.hitCount)
        assertEquals(3, trace.lengthBefore)
        assertEquals(3, trace.lengthAfter)
    }

    @Test
    fun `short circuit stops chain after first hit and skips later rules`() {
        val rules = listOf(rule("a", "x"), rule("x", "y"))

        val state = ReplaceChainRunner.run(source = "a", rules = rules, maxResultLength = 100, shortCircuit = true)

        val applied = applied(state)
        assertEquals("x", applied.result)
        assertEquals(1, applied.traces.size)
        assertTrue(applied.shortCircuited)
        assertTrue(applied.traces.first().stoppedHere)
    }

    @Test
    fun `without short circuit all rules run to the end`() {
        val rules = listOf(rule("a", "x"), rule("x", "y"))

        val state = ReplaceChainRunner.run(source = "a", rules = rules, maxResultLength = 100, shortCircuit = false)

        val applied = applied(state)
        assertEquals("y", applied.result)
        assertEquals(2, applied.traces.size)
        assertFalse(applied.shortCircuited)
        assertFalse(applied.traces.first().stoppedHere)
    }

    @Test
    fun `empty pattern rejected with rule index`() {
        val state = ReplaceChainRunner.run(
            source = "abc",
            rules = listOf(rule("", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.EMPTY_PATTERN, rejected.reason)
        assertEquals(0, rejected.offendingRuleIndex)
    }

    @Test
    fun `pattern ending with backslash rejected as invalid`() {
        val state = ReplaceChainRunner.run(
            source = "abc",
            rules = listOf(rule("abc\\", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.INVALID_PATTERN, rejected.reason)
        assertEquals(0, rejected.offendingRuleIndex)
    }

    @Test
    fun `unbalanced parenthesis rejected as invalid`() {
        val state = ReplaceChainRunner.run(
            source = "abc",
            rules = listOf(rule("a(b", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.INVALID_PATTERN, rejected.reason)
        assertTrue(rejected.detail.contains("括号不配对"))
    }

    @Test
    fun `unbalanced square bracket rejected as invalid`() {
        val state = ReplaceChainRunner.run(
            source = "abc",
            rules = listOf(rule("a[b", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.INVALID_PATTERN, rejected.reason)
    }

    @Test
    fun `balanced parenthesis pattern accepted and matched literally`() {
        val state = ReplaceChainRunner.run(
            source = "(a)",
            rules = listOf(rule("(a)", "z")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        assertEquals("z", applied(state).result)
    }

    @Test
    fun `result over length limit rejected without partial release`() {
        val state = ReplaceChainRunner.run(
            source = "aaa",
            rules = listOf(rule("a", "bb")),
            maxResultLength = 2,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.RESULT_TOO_LONG, rejected.reason)
        assertEquals(0, rejected.offendingRuleIndex)
    }

    @Test
    fun `result exactly at length limit accepted`() {
        val state = ReplaceChainRunner.run(
            source = "aaa",
            rules = listOf(rule("a", "b")),
            maxResultLength = 3,
            shortCircuit = false,
        )

        val applied = applied(state)
        assertEquals("bbb", applied.result)
    }

    @Test
    fun `rule count over serial limit rejected`() {
        val rules = (0..ReplaceChainLimits.MAX_RULE_APPLICATIONS).map {
            rule(pattern = "r$it", replacement = "x")
        }

        val state = ReplaceChainRunner.run(
            source = "zz",
            rules = rules,
            maxResultLength = 100,
            shortCircuit = false,
        )

        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.SERIAL_COUNT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `rule count exactly at serial limit accepted`() {
        val rules = (0 until ReplaceChainLimits.MAX_RULE_APPLICATIONS).map {
            rule(pattern = "p$it", replacement = "x")
        }

        val state = ReplaceChainRunner.run(
            source = "zz",
            rules = rules,
            maxResultLength = 100,
            shortCircuit = false,
        )

        val applied = applied(state)
        assertEquals(ReplaceChainLimits.MAX_RULE_APPLICATIONS, applied.traces.size)
    }

    @Test
    fun `traces carry rule index hit count and length before after`() {
        val state = ReplaceChainRunner.run(
            source = "abab",
            rules = listOf(rule("a", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val trace = applied(state).traces.first()
        assertEquals(0, trace.ruleIndex)
        assertEquals("a", trace.pattern)
        assertEquals(2, trace.hitCount)
        assertEquals(4, trace.lengthBefore)
        assertEquals(4, trace.lengthAfter)
    }

    @Test
    fun `runner is idempotent across repeated calls`() {
        val rules = listOf(rule("a", "x"), rule("b", "y"))

        val first = ReplaceChainRunner.run(source = "abab", rules = rules, maxResultLength = 100, shortCircuit = false)
        val second = ReplaceChainRunner.run(source = "abab", rules = rules, maxResultLength = 100, shortCircuit = false)

        assertEquals(first, second)
    }

    @Test
    fun `invalid later rule rejects whole chain without partial release`() {
        val rules = listOf(rule("a", "x"), rule("(b", "y"))

        val state = ReplaceChainRunner.run(
            source = "a",
            rules = rules,
            maxResultLength = 100,
            shortCircuit = false,
        )

        assertTrue(state is ReplaceChainState.Rejected)
        val rejected = rejected(state)
        assertEquals(ReplaceChainRejectReason.INVALID_PATTERN, rejected.reason)
        assertEquals(1, rejected.offendingRuleIndex)
    }

    @Test
    fun `chain submitted event runs through reducer`() {
        val event = ReplaceChainEvent.ChainSubmitted(
            source = "a",
            rules = listOf(rule("a", "x")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        val state = ReplaceChainRunner.reduce(
            ReplaceChainState.Applied(result = "", traces = emptyList(), shortCircuited = false),
            event,
        )

        assertEquals("x", applied(state).result)
    }

    @Test
    fun `reset event returns empty baseline state`() {
        val busy = ReplaceChainState.Applied(
            result = "busy",
            traces = listOf(
                ReplaceChainTrace(
                    ruleIndex = 0,
                    pattern = "a",
                    hitCount = 1,
                    lengthBefore = 1,
                    lengthAfter = 1,
                    stoppedHere = false,
                ),
            ),
            shortCircuited = false,
        )

        val state = ReplaceChainRunner.reduce(busy, ReplaceChainEvent.Reset)

        val applied = applied(state)
        assertEquals("", applied.result)
        assertTrue(applied.traces.isEmpty())
        assertFalse(applied.shortCircuited)
    }

    @Test
    fun `empty replacement deletes all occurrences`() {
        val state = ReplaceChainRunner.run(
            source = "a1a",
            rules = listOf(rule("a", "")),
            maxResultLength = 100,
            shortCircuit = false,
        )

        assertEquals("1", applied(state).result)
    }
}
