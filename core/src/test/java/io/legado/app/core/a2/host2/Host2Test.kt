package io.legado.app.core.a2.host2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * host2 三包件（AllowList / TokenBucketRateLimiter / HostStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：精确 + 前缀后缀两型匹配；中缀通配与空白规则判 invalid 跳过；
 * 令牌桶容量内放行、桶空标 throttled 不阻塞、按时间回补；策略非法返 INVALID_POLICY；
 * 统计四类支路对账。
 */
class Host2Test {

    /** 正常：精确名单内主机放行。 */
    @Test
    fun exactMatchAllowed() {
        val list = AllowList(listOf("example.com"))
        assertEquals(AllowOutcome.ALLOWED, list.check("example.com"))
        assertEquals(1, list.ruleCount())
    }

    /** 正常：名单外主机拒绝。 */
    @Test
    fun nonMatchDenied() {
        val list = AllowList(listOf("example.com"))
        assertEquals(AllowOutcome.DENIED, list.check("other.com"))
    }

    /** 正常：后缀通配命中被通配的根域名本身。 */
    @Test
    fun suffixMatchesRootDomain() {
        val list = AllowList(listOf("*.example.com"))
        assertEquals(AllowOutcome.ALLOWED, list.check("example.com"))
    }

    /** 正常：后缀通配命中各级子域名。 */
    @Test
    fun suffixMatchesSubdomain() {
        val list = AllowList(listOf("*.example.com"))
        assertEquals(AllowOutcome.ALLOWED, list.check("a.example.com"))
        assertEquals(AllowOutcome.ALLOWED, list.check("b.a.example.com"))
    }

    /** 边界：后缀通配不共享字符串后缀的邻域不命中。 */
    @Test
    fun suffixDoesNotMatchLookalikeDomain() {
        val list = AllowList(listOf("*.example.com"))
        assertEquals(AllowOutcome.DENIED, list.check("notexample.com"))
    }

    /** 非法输入：中缀通配规则判非法并跳过，不参与比对。 */
    @Test
    fun infixWildcardIsInvalidRule() {
        val list = AllowList(listOf("a.*.com", "example.com"))
        assertEquals(1, list.invalidRules)
        assertEquals(1, list.ruleCount())
        assertEquals(AllowOutcome.DENIED, list.check("a.b.com"))
        assertEquals(AllowOutcome.ALLOWED, list.check("example.com"))
    }

    /** 非法输入：空白规则判非法计数；有效规则照常生效。 */
    @Test
    fun blankRuleIsInvalidRule() {
        val list = AllowList(listOf("   ", "site.org"))
        assertEquals(1, list.invalidRules)
        assertEquals(AllowOutcome.ALLOWED, list.check("site.org"))
    }

    /** 非法输入：空主机直接拒绝，不为空键建名单匹配。 */
    @Test
    fun blankHostDenied() {
        val list = AllowList(listOf("example.com"))
        assertEquals(AllowOutcome.DENIED, list.check(null))
        assertEquals(AllowOutcome.DENIED, list.check("  "))
    }

    /** 正常：比对前统一小写，大写主机同样命中。 */
    @Test
    fun matchIsCaseInsensitive() {
        val list = AllowList(listOf("Example.COM"))
        assertEquals(AllowOutcome.ALLOWED, list.check("EXAMPLE.com"))
    }

    /** 正常：容量内连续放行；桶空后申请标 throttled，不阻塞等待。 */
    @Test
    fun bucketGrantsUntilEmptyThenThrottles() {
        val limiter = TokenBucketRateLimiter(capacity = 2, refillPerSec = 1)
        assertEquals(RateOutcome.GRANTED, limiter.acquire("a.com", 0).outcome)
        assertEquals(RateOutcome.GRANTED, limiter.acquire("a.com", 0).outcome)
        val denied = limiter.acquire("a.com", 0)
        assertEquals(RateOutcome.THROTTLED, denied.outcome)
        assertTrue(denied.remaining < 1.0)
    }

    /** 边界：流逝时间后令牌回补，可再次放行；闲置回补不超过容量。 */
    @Test
    fun refillOverTimeGrantsAgain() {
        val limiter = TokenBucketRateLimiter(capacity = 2, refillPerSec = 1)
        limiter.acquire("a.com", 0)
        limiter.acquire("a.com", 0)
        assertEquals(RateOutcome.THROTTLED, limiter.acquire("a.com", 0).outcome)
        val later = limiter.acquire("a.com", 2000)
        assertEquals(RateOutcome.GRANTED, later.outcome)
        assertTrue(later.remaining <= 2.0)
    }

    /** 非法输入：容量 ≤0 策略非法，任何申请返 INVALID_POLICY。 */
    @Test
    fun invalidPolicyRejectsEverything() {
        val limiter = TokenBucketRateLimiter(capacity = 0, refillPerSec = 1)
        assertTrue(limiter.invalid)
        assertEquals(RateOutcome.INVALID_POLICY, limiter.acquire("a.com", 0).outcome)
    }

    /** 对账：allowed / denied / throttled / invalid 四类计数与逐条登记一致；Empty 归零。 */
    @Test
    fun statsRecorderMatchesBranches() {
        val recorder = HostStatsRecorder()
        recorder.recordAllowed()
        recorder.recordDenied()
        recorder.recordThrottled()
        recorder.recordInvalidRule()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.checks)
        assertEquals(1L, stats.allowed)
        assertEquals(1L, stats.denied)
        assertEquals(1L, stats.throttled)
        assertEquals(1L, stats.invalid)
        assertFalse(HostStats.Empty === stats)
        assertEquals(0L, HostStats.Empty.checks)
    }
}
