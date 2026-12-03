package io.legado.app.ui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SettingRuleResolver] 判定单测：六类边界各 ≥1 测，每个密封分支 ≥1 测，空 / 超界 / 缺参各 ≥1 测。
 * 本类只断言规则判定结果；不落盘、不触 UI。
 */
class SettingRuleResolverTest {

    private fun edge(trigger: String, target: String) = SettingDependencyRule(trigger, target)

    private fun mutual(vararg keys: String) = SettingMutualRule(keys.toList())

    private fun rejected(outcome: SettingRuleOutcome): SettingRuleReject {
        assertTrue(outcome is SettingRuleOutcome.Rejected)
        return (outcome as SettingRuleOutcome.Rejected).reject
    }

    @Test
    fun `empty rule set rejected as empty`() {
        val outcome = SettingRuleResolver.resolve(emptyList(), emptyMap())
        val reject = rejected(outcome)
        assertTrue(reject is SettingRuleReject.Empty)
    }

    @Test
    fun `rule count above limit rejected as too many`() {
        val anchorGroup = mutual("anchor", "ancillary")
        val edges = (1..33).map { edge("t$it", "anchor") }
        val outcome = SettingRuleResolver.resolve(listOf(anchorGroup) + edges, emptyMap())
        val reject = rejected(outcome) as SettingRuleReject.TooMany
        assertEquals(34, reject.ruleCount)
        assertEquals(SettingRuleTokens.MAX_RULE_COUNT, reject.limit)
    }

    @Test
    fun `rule count at limit passes schema`() {
        val anchorGroup = mutual("anchor", "ancillary")
        val edges = (1..31).map { edge("t$it", "anchor") }
        val current = buildMap {
            put("anchor", true)
            put("ancillary", false)
            (1..31).forEach { put("t$it", true) }
        }
        val outcome = SettingRuleResolver.resolve(listOf(anchorGroup) + edges, current)
        assertTrue(outcome is SettingRuleOutcome.Accepted)
    }

    @Test
    fun `repeated member inside one mutual group rejected as duplicate`() {
        val outcome = SettingRuleResolver.resolve(listOf(mutual("a", "a")), emptyMap())
        val reject = rejected(outcome) as SettingRuleReject.DuplicateKey
        assertEquals("a", reject.key)
    }

    @Test
    fun `member shared across two mutual groups rejected as duplicate`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(mutual("a", "b"), mutual("a", "c")),
            emptyMap(),
        )
        val reject = rejected(outcome) as SettingRuleReject.DuplicateKey
        assertEquals("a", reject.key)
    }

    @Test
    fun `same trigger with two targets rejected as duplicate`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(edge("a", "b"), edge("a", "c")),
            emptyMap(),
        )
        val reject = rejected(outcome) as SettingRuleReject.DuplicateKey
        assertEquals("a", reject.key)
    }

    @Test
    fun `identical dependency edge declared twice rejected as duplicate`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(edge("a", "b"), edge("a", "b")),
            emptyMap(),
        )
        val reject = rejected(outcome) as SettingRuleReject.DuplicateKey
        assertEquals("a", reject.key)
    }

    @Test
    fun `dependency target not declared rejected as missing target`() {
        val outcome = SettingRuleResolver.resolve(listOf(edge("a", "ghost")), emptyMap())
        val reject = rejected(outcome) as SettingRuleReject.MissingTarget
        assertEquals("a", reject.trigger)
        assertEquals("ghost", reject.target)
    }

    @Test
    fun `two node cycle rejected with cycle path`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(edge("a", "b"), edge("b", "a")),
            emptyMap(),
        )
        val reject = rejected(outcome) as SettingRuleReject.Cycle
        assertTrue(reject.path.first() == "a" || reject.path.first() == "b")
        assertEquals(reject.path.first(), reject.path.last())
        assertTrue(reject.path.contains("a"))
        assertTrue(reject.path.contains("b"))
    }

    @Test
    fun `three node cycle rejected with cycle path`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(edge("a", "b"), edge("b", "c"), edge("c", "a")),
            emptyMap(),
        )
        val reject = rejected(outcome) as SettingRuleReject.Cycle
        assertEquals(reject.path.first(), reject.path.last())
        assertTrue(reject.path.contains("b"))
        assertTrue(reject.path.contains("c"))
    }

    @Test
    fun `acyclic dag passes schema`() {
        val rules = listOf(edge("a", "b"), edge("b", "c"))
        val current = mapOf("a" to true, "b" to true, "c" to true)
        val outcome = SettingRuleResolver.resolve(rules, current)
        assertTrue(outcome is SettingRuleOutcome.Accepted)
    }

    @Test
    fun `mutual group with single member rejected as malformed`() {
        val outcome = SettingRuleResolver.resolve(listOf(mutual("only")), emptyMap())
        val reject = rejected(outcome)
        assertTrue(reject is SettingRuleReject.Malformed)
    }

    @Test
    fun `blank key rejected as malformed`() {
        val outcome = SettingRuleResolver.resolve(listOf(mutual("a", "  ")), emptyMap())
        val reject = rejected(outcome)
        assertTrue(reject is SettingRuleReject.Malformed)
    }

    @Test
    fun `mutual group both on rejected as conflict`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(mutual("a", "b")),
            mapOf("a" to true, "b" to true),
        )
        val reject = rejected(outcome) as SettingRuleReject.Conflict
        assertEquals(listOf("a", "b"), reject.onKeys)
    }

    @Test
    fun `mutual group single on accepted`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(mutual("a", "b")),
            mapOf("a" to true, "b" to false),
        )
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertEquals(setOf("a"), accepted.enabled)
        assertEquals(setOf("b"), accepted.disabled)
    }

    @Test
    fun `mutual group none on accepted`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(mutual("a", "b")),
            mapOf("a" to false, "b" to false),
        )
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertTrue(accepted.enabled.isEmpty())
        assertEquals(setOf("a", "b"), accepted.disabled)
    }

    @Test
    fun `trigger on target off rejected as dependency broken`() {
        val outcome = SettingRuleResolver.resolve(
            listOf(edge("a", "b")),
            mapOf("a" to true, "b" to false),
        )
        val reject = rejected(outcome) as SettingRuleReject.DependencyBroken
        assertEquals("a", reject.trigger)
        assertEquals("b", reject.target)
    }

    @Test
    fun `dependency chain all on accepted`() {
        val rules = listOf(edge("a", "b"), edge("b", "c"))
        val outcome = SettingRuleResolver.resolve(rules, mapOf("a" to true, "b" to true, "c" to true))
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertEquals(setOf("a", "b", "c"), accepted.requiredOn)
    }

    @Test
    fun `chain middle off rejected as dependency broken`() {
        val rules = listOf(edge("a", "b"), edge("b", "c"))
        val outcome = SettingRuleResolver.resolve(
            rules,
            mapOf("a" to true, "b" to false, "c" to true),
        )
        val reject = rejected(outcome) as SettingRuleReject.DependencyBroken
        assertEquals("a", reject.trigger)
        assertEquals("b", reject.target)
    }

    @Test
    fun `chain tail off rejected as dependency broken`() {
        val rules = listOf(edge("a", "b"), edge("b", "c"))
        val outcome = SettingRuleResolver.resolve(
            rules,
            mapOf("a" to true, "b" to true, "c" to false),
        )
        val reject = rejected(outcome) as SettingRuleReject.DependencyBroken
        assertEquals("b", reject.trigger)
        assertEquals("c", reject.target)
    }

    @Test
    fun `accepted required on closure follows transitive edges`() {
        val rules = listOf(edge("a", "b"), edge("b", "c"))
        val outcome = SettingRuleResolver.resolve(
            rules,
            mapOf("a" to false, "b" to true, "c" to true),
        )
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertEquals(setOf("b", "c"), accepted.requiredOn)
        assertEquals(setOf("a"), accepted.disabled)
    }

    @Test
    fun `accepted disabled set lists declared keys currently off`() {
        val rules = listOf(mutual("x", "y"), edge("x", "y"))
        val outcome = SettingRuleResolver.resolve(rules, mapOf("x" to false, "y" to false))
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertEquals(setOf("x", "y"), accepted.disabled)
        assertTrue(accepted.enabled.isEmpty())
    }

    @Test
    fun `undeclared current keys are excluded from outcome sets`() {
        val rules = listOf(mutual("a", "b"))
        val outcome = SettingRuleResolver.resolve(
            rules,
            mapOf("a" to false, "b" to false, "ghost" to true),
        )
        val accepted = outcome as SettingRuleOutcome.Accepted
        assertTrue("ghost" !in accepted.enabled)
        assertTrue("ghost" !in accepted.disabled)
    }
}
