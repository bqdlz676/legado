package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮规则优先级裁决状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单规则生效 / 高优先胜 / 同优先 LAST_WINS / 同优先 FIRST_WINS / 同优先 TIE_REPORT 带并列 /
 * 未启用不参与 / 作用域不匹配不参与 / 多命中处分别裁决 / 冲突处计数 / 规则集空拒绝 / 键空拒绝 /
 * 键重复拒绝 / 优先级 NaN 拒绝 / 无穷优先级拒绝 / 未知作用域拒绝 / 规则数超上限拒绝 / 冲突处超上限拒绝 /
 * 并列策略缺失拒绝 / 幂等重放 / 稳定序 / 并列处低优先仍被压制 / 事件归约回放 / 悬空规则键跳过；
 * 断言落到具体生效键、压制清单、并列清单、处数与拒绝原因。
 */
class HighlightPriorityResolverTest {

    private fun rule(
        key: String,
        priority: Double,
        scope: String = "reader_page",
        enabled: Boolean = true,
    ) = HighlightPriorityRule(key = key, priority = priority, scope = scope, enabled = enabled)

    private fun site(
        siteKey: String,
        matched: List<String>,
        scope: String = "reader_page",
    ) = HighlightPriorityHitSite(siteKey = siteKey, scope = scope, matchedRuleKeys = matched)

    private fun resolve(
        rules: List<HighlightPriorityRule>,
        sites: List<HighlightPriorityHitSite>,
        strategy: HighlightTieStrategy = HighlightTieStrategy.LAST_WINS,
    ) = HighlightPriorityResolver.resolve(rules, sites, strategy)

    // ---------- 主路径：生效裁决 ----------

    @Test
    fun `single rule reaches effective outcome`() {
        val state = resolve(
            rules = listOf(rule("r1", 1.0)),
            sites = listOf(site("s1", listOf("r1"))),
        )

        assertTrue(state is HighlightPriorityState.Adjudicated)
        val adj = state as HighlightPriorityState.Adjudicated
        assertEquals(1, adj.outcomes.size)
        assertEquals("r1", adj.outcomes[0].effectiveRuleKey)
        assertTrue(adj.outcomes[0].suppressedRuleKeys.isEmpty())
        assertFalse(adj.outcomes[0].tieReported)
        assertEquals(0, adj.conflictSiteCount)
        assertFalse(adj.hasTie)
    }

    @Test
    fun `higher priority rule wins over lower`() {
        val state = resolve(
            rules = listOf(rule("low", 2.0), rule("high", 5.0)),
            sites = listOf(site("s1", listOf("low", "high"))),
        )

        val adj = state as HighlightPriorityState.Adjudicated
        val outcome = adj.outcomes[0]
        assertEquals("high", outcome.effectiveRuleKey)
        assertEquals(listOf("low"), outcome.suppressedRuleKeys)
        assertEquals(1, adj.conflictSiteCount)
    }

    @Test
    fun `same priority last wins picks later rule in rule order`() {
        val state = resolve(
            rules = listOf(rule("a", 1.0), rule("b", 1.0)),
            sites = listOf(site("s1", listOf("a", "b"))),
            strategy = HighlightTieStrategy.LAST_WINS,
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertEquals("b", outcome.effectiveRuleKey)
        assertEquals(listOf("a"), outcome.suppressedRuleKeys)
        assertFalse(outcome.tieReported)
    }

    @Test
    fun `same priority first wins picks earlier rule in rule order`() {
        val state = resolve(
            rules = listOf(rule("a", 1.0), rule("b", 1.0)),
            sites = listOf(site("s1", listOf("a", "b"))),
            strategy = HighlightTieStrategy.FIRST_WINS,
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertEquals("a", outcome.effectiveRuleKey)
        assertEquals(listOf("b"), outcome.suppressedRuleKeys)
    }

    @Test
    fun `tie report carries both tied rules without deciding`() {
        val state = resolve(
            rules = listOf(rule("b", 1.0), rule("a", 1.0)),
            sites = listOf(site("s1", listOf("a", "b"))),
            strategy = HighlightTieStrategy.TIE_REPORT,
        )

        val adj = state as HighlightPriorityState.Adjudicated
        val outcome = adj.outcomes[0]
        assertEquals("", outcome.effectiveRuleKey)
        assertTrue(outcome.suppressedRuleKeys.isEmpty())
        assertEquals(listOf("a", "b"), outcome.tieRuleKeys)
        assertTrue(outcome.tieReported)
        assertTrue(adj.hasTie)
    }

    @Test
    fun `disabled rule does not participate and is not suppressed`() {
        val state = resolve(
            rules = listOf(rule("off", 9.0, enabled = false), rule("on", 3.0)),
            sites = listOf(site("s1", listOf("off", "on"))),
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertEquals("on", outcome.effectiveRuleKey)
        assertTrue(outcome.suppressedRuleKeys.isEmpty())
    }

    @Test
    fun `rule of mismatched scope does not participate`() {
        val state = resolve(
            rules = listOf(
                rule("search", 9.0, scope = "search_result"),
                rule("reader", 3.0, scope = "reader_page"),
            ),
            sites = listOf(site("s1", listOf("search", "reader"), scope = "reader_page")),
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertEquals("reader", outcome.effectiveRuleKey)
        assertTrue(outcome.suppressedRuleKeys.isEmpty())
    }

    @Test
    fun `multiple sites are adjudicated separately`() {
        val state = resolve(
            rules = listOf(rule("low", 2.0), rule("high", 5.0), rule("alone", 4.0)),
            sites = listOf(
                site("s-1", listOf("low", "high")),
                site("s-2", listOf("alone")),
            ),
        )

        val adj = state as HighlightPriorityState.Adjudicated
        assertEquals(2, adj.outcomes.size)
        val first = adj.outcomes.first { it.siteKey == "s-1" }
        val second = adj.outcomes.first { it.siteKey == "s-2" }
        assertEquals("high", first.effectiveRuleKey)
        assertEquals(listOf("low"), first.suppressedRuleKeys)
        assertEquals("alone", second.effectiveRuleKey)
        assertTrue(second.suppressedRuleKeys.isEmpty())
    }

    @Test
    fun `conflict site count only counts competed sites`() {
        val state = resolve(
            rules = listOf(rule("low", 2.0), rule("high", 5.0), rule("alone", 4.0)),
            sites = listOf(
                site("s-1", listOf("low", "high")),
                site("s-2", listOf("alone")),
            ),
        )

        val adj = state as HighlightPriorityState.Adjudicated
        assertEquals(1, adj.conflictSiteCount)
    }

    @Test
    fun `tie report still suppresses lower priority rules`() {
        val state = resolve(
            rules = listOf(rule("top-a", 2.0), rule("top-b", 2.0), rule("low", 1.0)),
            sites = listOf(site("s1", listOf("top-a", "top-b", "low"))),
            strategy = HighlightTieStrategy.TIE_REPORT,
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertTrue(outcome.tieReported)
        assertEquals(listOf("top-a", "top-b"), outcome.tieRuleKeys)
        assertEquals(listOf("low"), outcome.suppressedRuleKeys)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty rule set rejected`() {
        val state = resolve(rules = emptyList(), sites = listOf(site("s1", listOf("x"))))

        assertTrue(state is HighlightPriorityState.Rejected)
        assertEquals(HighlightPriorityRejectReason.EMPTY_RULE_SET, (state as HighlightPriorityState.Rejected).reason)
    }

    @Test
    fun `blank rule key rejected`() {
        val state = resolve(
            rules = listOf(rule("   ", 1.0)),
            sites = listOf(site("s1", listOf("   "))),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.EMPTY_RULE_KEY, rejected.reason)
    }

    @Test
    fun `duplicate rule key rejected`() {
        val state = resolve(
            rules = listOf(rule("dup", 1.0), rule("dup", 2.0)),
            sites = listOf(site("s1", listOf("dup"))),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.DUPLICATE_RULE_KEY, rejected.reason)
    }

    @Test
    fun `nan priority rejected`() {
        val state = resolve(
            rules = listOf(rule("nan", Double.NaN)),
            sites = listOf(site("s1", listOf("nan"))),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.NON_FINITE_PRIORITY, rejected.reason)
    }

    @Test
    fun `infinite priority rejected`() {
        val state = resolve(
            rules = listOf(rule("inf", Double.POSITIVE_INFINITY)),
            sites = listOf(site("s1", listOf("inf"))),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.NON_FINITE_PRIORITY, rejected.reason)
    }

    @Test
    fun `unknown rule scope rejected`() {
        val state = resolve(
            rules = listOf(rule("r1", 1.0, scope = "atlas_room")),
            sites = listOf(site("s1", listOf("r1"))),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.UNKNOWN_SCOPE, rejected.reason)
    }

    @Test
    fun `unknown site scope rejected`() {
        val state = resolve(
            rules = listOf(rule("r1", 1.0)),
            sites = listOf(site("s1", listOf("r1"), scope = "atlas_room")),
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.UNKNOWN_SCOPE, rejected.reason)
    }

    @Test
    fun `rule set over limit rejected`() {
        val rules = (0..HighlightPriorityLimits.MAX_RULES).map { rule("r$it", it.toDouble()) }
        val state = resolve(rules = rules, sites = listOf(site("s1", listOf("r0"))))

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.RULE_SET_TOO_LARGE, rejected.reason)
    }

    @Test
    fun `conflict sites over limit rejected`() {
        val rules = listOf(rule("r1", 1.0))
        val sites = (0..HighlightPriorityLimits.MAX_CONFLICT_SITES)
            .map { site("s$it", listOf("r1")) }
        val state = resolve(rules = rules, sites = sites)

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.TOO_MANY_CONFLICT_SITES, rejected.reason)
    }

    @Test
    fun `missing tie strategy rejected`() {
        val state = HighlightPriorityResolver.resolve(
            rules = listOf(rule("a", 1.0), rule("b", 1.0)),
            sites = listOf(site("s1", listOf("a", "b"))),
            tieStrategy = null,
        )

        val rejected = state as HighlightPriorityState.Rejected
        assertEquals(HighlightPriorityRejectReason.MISSING_TIE_STRATEGY, rejected.reason)
    }

    // ---------- 确定性与幂等 ----------

    @Test
    fun `resolve is idempotent across repeated calls`() {
        val rules = listOf(rule("low", 2.0), rule("high", 5.0), rule("mid", 3.0))
        val sites = listOf(site("s1", listOf("low", "high", "mid")))

        val first = resolve(rules, sites)
        val second = resolve(rules, sites)

        assertEquals(first, second)
    }

    @Test
    fun `outcomes are ordered by effective rule key independent of input order`() {
        val rules = listOf(rule("z", 1.0), rule("a", 1.0), rule("m", 1.0))
        val sites = listOf(
            site("s-z", listOf("z")),
            site("s-a", listOf("a")),
            site("s-m", listOf("m")),
        )

        val adj = resolve(rules, sites) as HighlightPriorityState.Adjudicated
        assertEquals(listOf("a", "m", "z"), adj.outcomes.map { it.effectiveRuleKey })
    }

    @Test
    fun `reduce event replays resolve outcome`() {
        val event = HighlightPriorityEvent.RulesetProvided(
            rules = listOf(rule("low", 2.0), rule("high", 5.0)),
            sites = listOf(site("s1", listOf("low", "high"))),
            tieStrategy = HighlightTieStrategy.LAST_WINS,
        )

        val state = HighlightPriorityResolver.reduce(event, HighlightPriorityState.Rejected(
            HighlightPriorityRejectReason.EMPTY_RULE_SET, "占位"
        ))

        val adj = state as HighlightPriorityState.Adjudicated
        assertEquals("high", adj.outcomes[0].effectiveRuleKey)
        assertEquals(listOf("low"), adj.outcomes[0].suppressedRuleKeys)
    }

    @Test
    fun `site key referencing unknown rule is skipped`() {
        val state = resolve(
            rules = listOf(rule("known", 3.0)),
            sites = listOf(site("s1", listOf("ghost", "known"))),
        )

        val outcome = (state as HighlightPriorityState.Adjudicated).outcomes[0]
        assertEquals("known", outcome.effectiveRuleKey)
        assertTrue(outcome.suppressedRuleKeys.isEmpty())
    }
}
