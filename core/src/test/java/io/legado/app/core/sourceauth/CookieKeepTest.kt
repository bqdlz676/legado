package io.legado.app.core.sourceauth

import io.legado.app.core.sourceauth.cookiekeep.CookieKeepEvaluator
import io.legado.app.core.sourceauth.cookiekeep.CookieKeepPlan
import io.legado.app.core.sourceauth.cookiekeep.CookieKeepRule
import io.legado.app.core.sourceauth.cookiekeep.CookieRecord
import io.legado.app.core.sourceauth.cookiekeep.KeepVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourceauth/cookiekeep 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：有效 / 临期 / 过期 / 长期四态、窗口边界、长期开关、参数非法、计数汇总、过期比较。
 */
class CookieKeepTest {

    private val nowMs = 1700000000000L
    private val rule = CookieKeepRule.default()

    private fun record(
        name: String,
        expiresAtMs: Long,
        issuedAtMs: Long = nowMs - 1_000L,
        domain: String = "src.example",
    ) = CookieRecord(name = name, domain = domain, expiresAtMs = expiresAtMs, issuedAtMs = issuedAtMs)

    private fun evaluateSuccess(records: List<CookieRecord>, r: CookieKeepRule = rule) =
        (CookieKeepEvaluator.evaluate(records, r, nowMs) as CookieKeepPlan.Success)

    @Test
    fun `剩余寿命大于窗口判有效`() {
        val plan = evaluateSuccess(listOf(record("c1", nowMs + 600_000L)))
        val entry = plan.entries[0]
        assertEquals(KeepVerdict.VALID, entry.verdict)
        assertTrue(entry.remainingMs > rule.refreshLeadMs)
    }

    @Test
    fun `剩余寿命落入窗口判临期`() {
        val plan = evaluateSuccess(listOf(record("c1", nowMs + 120_000L)))
        assertEquals(KeepVerdict.EXPIRING, plan.entries[0].verdict)
    }

    @Test
    fun `剩余寿命等于窗口边界判临期`() {
        val plan = evaluateSuccess(listOf(record("c1", nowMs + rule.refreshLeadMs)))
        assertEquals(KeepVerdict.EXPIRING, plan.entries[0].verdict)
        assertEquals(rule.refreshLeadMs, plan.entries[0].remainingMs)
    }

    @Test
    fun `余量为负判已过期`() {
        val plan = evaluateSuccess(listOf(record("c1", nowMs - 5_000L)))
        val entry = plan.entries[0]
        assertEquals(KeepVerdict.EXPIRED, entry.verdict)
        assertTrue(entry.remainingMs < 0)
    }

    @Test
    fun `无过期记录判长期有效`() {
        val plan = evaluateSuccess(listOf(record("c1", CookieRecord.LONG_LIVED)))
        val entry = plan.entries[0]
        assertEquals(KeepVerdict.LONG_LIVED, entry.verdict)
        assertEquals(Long.MAX_VALUE, entry.remainingMs)
    }

    @Test
    fun `规则关闭长期承认时无过期按保守过期`() {
        val conservative = CookieKeepRule(refreshLeadMs = 300_000L, allowLongLived = false)
        val plan = evaluateSuccess(listOf(record("c1", CookieRecord.LONG_LIVED)), conservative)
        assertEquals(KeepVerdict.EXPIRED, plan.entries[0].verdict)
    }

    @Test
    fun `空表出空回执`() {
        val plan = CookieKeepEvaluator.evaluate(emptyList(), rule, nowMs)
        assertTrue(plan is CookieKeepPlan.Empty)
    }

    @Test
    fun `空白名称出非法回执`() {
        val plan = CookieKeepEvaluator.evaluate(listOf(record("  ", nowMs + 600_000L)), rule, nowMs)
        assertTrue(plan is CookieKeepPlan.InvalidParameter)
        assertEquals(1, (plan as CookieKeepPlan.InvalidParameter).badNames.size)
    }

    @Test
    fun `过期时刻小于负一出非法回执`() {
        val plan = CookieKeepEvaluator.evaluate(listOf(record("c1", -2L)), rule, nowMs)
        assertTrue(plan is CookieKeepPlan.InvalidParameter)
        assertEquals(listOf("c1"), (plan as CookieKeepPlan.InvalidParameter).badNames)
    }

    @Test
    fun `签发时刻晚于评估时刻出非法回执`() {
        val plan = CookieKeepEvaluator.evaluate(
            listOf(record("c1", nowMs + 600_000L, issuedAtMs = nowMs + 1_000L)),
            rule,
            nowMs,
        )
        assertTrue(plan is CookieKeepPlan.InvalidParameter)
    }

    @Test
    fun `四态计数汇总`() {
        val records = listOf(
            record("long", CookieRecord.LONG_LIVED),
            record("ok", nowMs + 600_000L),
            record("soon", nowMs + 120_000L),
            record("dead", nowMs - 5_000L),
        )
        val plan = evaluateSuccess(records)
        assertEquals(1, plan.longLivedCount)
        assertEquals(1, plan.validCount)
        assertEquals(1, plan.expiringCount)
        assertEquals(1, plan.expiredCount)
    }

    @Test
    fun `评估时刻原样回传`() {
        val plan = evaluateSuccess(listOf(record("c1", nowMs + 600_000L)))
        assertEquals(nowMs, plan.evaluatedAtMs)
    }

    @Test
    fun `长期凭据排在有限寿命之前`() {
        val long = record("long", CookieRecord.LONG_LIVED)
        val finite = record("finite", nowMs + 600_000L)
        assertTrue(CookieKeepEvaluator.compareExpiry(long, finite) > 0)
        assertTrue(CookieKeepEvaluator.compareExpiry(finite, long) < 0)
    }

    @Test
    fun `有限寿命按过期时刻先后比较`() {
        val early = record("early", nowMs + 60_000L)
        val late = record("late", nowMs + 600_000L)
        assertTrue(CookieKeepEvaluator.compareExpiry(early, late) < 0)
        assertEquals(0, CookieKeepEvaluator.compareExpiry(early, early))
    }

    @Test
    fun `两条长期凭据同等`() {
        val a = record("a", CookieRecord.LONG_LIVED)
        val b = record("b", CookieRecord.LONG_LIVED)
        assertEquals(0, CookieKeepEvaluator.compareExpiry(a, b))
    }
}
