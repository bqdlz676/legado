package io.legado.app.core.text.layout.arbiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版面规则仲裁内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：priority 降序满足、cost 升序让步、同 priority 按 cost 决胜、
 * 让步后重算冲突集、同一冲突集复现判震荡、震荡强制收口标 forced、步数上限标 oscillating、
 * 空集安全返回、统计与输入一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ArbiterTest {

    /** 夹具：一条规则；kind 默认 MIN_LINES，仲裁排序不读 kind。 */
    private fun rule(id: String, priority: Int, cost: Int, kind: RuleKind = RuleKind.MIN_LINES): Rule =
        Rule(id, kind, priority, cost)

    /** 夹具：两条及以上规则同抢行数资源。 */
    private fun conflictOf(rules: List<Rule>): Conflict =
        Conflict(rules, ResourceKind.LINE_COUNT)

    @Test
    fun `高优先级规则先满足低优先级让步`() {
        val high = rule("h", priority = 10, cost = 5)
        val low = rule("l", priority = 3, cost = 5)

        val result = Arbiter.arbitrate(listOf(high, low), maxSteps = 4) { active ->
            if (active.size >= 2) listOf(conflictOf(active)) else emptyList()
        }

        assertEquals(ArbitrationStatus.CONVERGED, result.status)
        assertEquals(listOf(high), result.satisfied)
        assertEquals(listOf(low), result.conceded)
    }

    @Test
    fun `被挤下的候选按 cost 升序先让代价小者`() {
        val anchor = rule("a", priority = 10, cost = 5)
        val cheap = rule("b", priority = 5, cost = 2)
        val dear = rule("c", priority = 5, cost = 8)

        val result = Arbiter.arbitrate(listOf(anchor, cheap, dear), maxSteps = 4) { active ->
            if (active.size >= 2) listOf(conflictOf(active)) else emptyList()
        }

        assertEquals("b", result.conceded.first().id)
        assertEquals(2, result.conceded.size)
    }

    @Test
    fun `让步一步后重算冲突清空进入收敛`() {
        val a = rule("a", priority = 8, cost = 4)
        val b = rule("b", priority = 4, cost = 4)
        var recomputed = false

        val result = Arbiter.arbitrate(listOf(a, b), maxSteps = 4) { active ->
            recomputed = true
            if (active.size >= 2) listOf(conflictOf(active)) else emptyList()
        }

        assertTrue(recomputed)
        assertEquals(ArbitrationStatus.CONVERGED, result.status)
        assertEquals(1, result.steps)
    }

    @Test
    fun `同一冲突集第二次出现判震荡复现`() {
        val recorder = Convergence.Recorder()
        val a = rule("a", priority = 5, cost = 1)
        val b = rule("b", priority = 5, cost = 1)
        val conflict = conflictOf(listOf(a, b))

        assertFalse(recorder.observe(conflict))
        assertTrue(recorder.observe(conflict))
    }

    @Test
    fun `震荡复现时强制收口只保最高优先级并标 forced`() {
        val top = rule("a", priority = 9, cost = 5)
        val second = rule("b", priority = 5, cost = 2)
        val third = rule("c", priority = 5, cost = 1)
        val fixed = conflictOf(listOf(top, second, third))

        val result = Arbiter.arbitrate(listOf(top, second, third), maxSteps = 4) {
            listOf(fixed)
        }

        assertEquals(ArbitrationStatus.FORCED, result.status)
        assertEquals(listOf(top), result.satisfied)
        assertEquals(setOf("b", "c"), result.conceded.map { it.id }.toSet())
    }

    @Test
    fun `达到步数上限仍有冲突标 oscillating`() {
        val a = rule("a", priority = 6, cost = 5)
        val b = rule("b", priority = 4, cost = 5)
        val c = rule("c", priority = 2, cost = 5)

        val result = Arbiter.arbitrate(listOf(a, b, c), maxSteps = 1) { active ->
            if (active.size >= 2) listOf(conflictOf(active)) else emptyList()
        }

        assertEquals(ArbitrationStatus.OSCILLATING, result.status)
        assertEquals(1, result.steps)
    }

    @Test
    fun `单条规则直接满足零让步`() {
        val sole = rule("s", priority = 7, cost = 3)

        val result = Arbiter.arbitrate(listOf(sole), maxSteps = 4) { emptyList() }

        assertEquals(ArbitrationStatus.CONVERGED, result.status)
        assertEquals(listOf(sole), result.satisfied)
        assertTrue(result.conceded.isEmpty())
    }

    @Test
    fun `无冲突时零让步直接收敛`() {
        val a = rule("a", priority = 5, cost = 5)
        val b = rule("b", priority = 5, cost = 5)

        val result = Arbiter.arbitrate(listOf(a, b), maxSteps = 4) { emptyList() }

        assertEquals(ArbitrationStatus.CONVERGED, result.status)
        assertEquals(0, result.steps)
        assertTrue(result.conceded.isEmpty())
        assertEquals(listOf(a, b), result.satisfied)
    }

    @Test
    fun `同优先级按 cost 决胜 cost 大者保住`() {
        val dear = rule("dear", priority = 5, cost = 9)
        val cheap = rule("cheap", priority = 5, cost = 2)

        val result = Arbiter.arbitrate(listOf(dear, cheap), maxSteps = 4) { active ->
            if (active.size >= 2) listOf(conflictOf(active)) else emptyList()
        }

        assertEquals(listOf(dear), result.satisfied)
        assertEquals(listOf(cheap), result.conceded)
    }

    @Test
    fun `空规则集安全返回收敛零让步`() {
        var called = false

        val result = Arbiter.arbitrate(emptyList(), maxSteps = 4) {
            called = true
            emptyList()
        }

        assertTrue(called)
        assertEquals(ArbitrationStatus.CONVERGED, result.status)
        assertTrue(result.satisfied.isEmpty())
        assertTrue(result.conceded.isEmpty())
        assertEquals(0, result.steps)
    }

    @Test
    fun `汇总统计与输入结果一致`() {
        val converged = ArbitrationResult(
            ArbitrationStatus.CONVERGED,
            listOf(rule("x", 1, 1)),
            emptyList(),
            steps = 0,
            emptyList(),
        )
        val forced = ArbitrationResult(
            ArbitrationStatus.FORCED,
            listOf(rule("y", 1, 1)),
            listOf(rule("z", 1, 1)),
            steps = 2,
            emptyList(),
        )
        val oscillating = ArbitrationResult(
            ArbitrationStatus.OSCILLATING,
            listOf(rule("w", 1, 1)),
            listOf(rule("v", 1, 1), rule("u", 1, 1)),
            steps = 3,
            emptyList(),
        )

        val stats = ArbiterStatsFactory.summarize(listOf(converged, forced, oscillating))

        assertEquals(3, stats.arbitrationCount)
        assertEquals(3, stats.concessionCount)
        assertEquals(1, stats.forcedCount)
        assertEquals(1, stats.oscillatingCount)
        assertEquals(5f / 3f, stats.averageSteps, 0.001f)

        val empty = ArbiterStatsFactory.summarize(emptyList())
        assertEquals(0, empty.arbitrationCount)
        assertEquals(0f, empty.averageSteps, 0.001f)
    }
}
