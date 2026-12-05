package io.legado.app.core.a2.lock2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lock2 三包件（AttemptBookkeeper / Pin / LockStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：定长数字/字母两型，长度与字符型不符判 invalid；
 * 成功清零、失败累加、窗口外失败标 expired；连续失败达阈值标 lockedOut 并给冷却时长。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Lock2Test {

    private fun pin(maxFailures: Int = 3, cooldownMs: Long = 1000L, windowMs: Long = 5000L) =
        Pin(PinKind.DIGITS, length = 4, expected = "1234", maxFailures, cooldownMs, windowMs)

    /** 正常：正确口令放行，回执 accepted 且不锁定、不非法。 */
    @Test
    fun correctPinAccepted() {
        val verdict = pin().verify("1234", nowMs = 0L)
        assertTrue(verdict.accepted)
        assertFalse(verdict.invalid)
        assertFalse(verdict.lockedOut)
    }

    /** 非法：长度不符判 invalid，不进入失败 streak，回执不锁定。 */
    @Test
    fun wrongLengthIsInvalid() {
        val verdict = pin().verify("123", nowMs = 0L)
        assertFalse(verdict.accepted)
        assertTrue(verdict.invalid)
        assertFalse(verdict.lockedOut)
    }

    /** 非法：数字型口令混入字母判 invalid，字符型不符不被当成口令错误累加。 */
    @Test
    fun wrongCharClassIsInvalid() {
        val verdict = pin().verify("12a4", nowMs = 0L)
        assertTrue(verdict.invalid)
        assertEquals("shape", verdict.reason)
    }

    /** 正常：错误口令失败累加，未达阈值不锁定。 */
    @Test
    fun wrongPinAccumulatesFailure() {
        val p = pin(maxFailures = 3)
        val first = p.verify("9999", 0L)
        assertFalse(first.accepted)
        assertFalse(first.lockedOut)
        assertEquals(1L, p.snapshot().failures)
    }

    /** 边界：连续失败达阈值标 lockedOut，回执给出整段冷却时长。 */
    @Test
    fun thresholdReachesLockedOut() {
        val p = pin(maxFailures = 2, cooldownMs = 1000L)
        p.verify("9999", 0L)
        val locked = p.verify("8888", 0L)
        assertFalse(locked.accepted)
        assertTrue(locked.lockedOut)
        assertEquals(1000L, locked.cooldownMs)
        assertEquals(1L, p.snapshot().lockedOut)
    }

    /** 边界：冷却期内再次校验仍锁定，回执剩余冷却随时刻递减，不再比对口令。 */
    @Test
    fun stillLockedWithinCooldown() {
        val p = pin(maxFailures = 1, cooldownMs = 1000L)
        p.verify("9999", 0L)
        val remain = p.verify("1234", 400L)
        assertTrue(remain.lockedOut)
        assertEquals(600L, remain.cooldownMs)
    }

    /** 正常：冷却结束后解锁，旧 streak 清空，正确口令可再次放行。 */
    @Test
    fun unlocksAfterCooldown() {
        val p = pin(maxFailures = 1, cooldownMs = 1000L)
        p.verify("9999", 0L)
        p.verify("9999", 400L) // 冷却内
        val after = p.verify("1234", 1200L)
        assertTrue(after.accepted)
        assertFalse(after.lockedOut)
    }

    /** 正常：一次成功把此前连续失败清零，之后单次错误不致锁定。 */
    @Test
    fun successResetsStreak() {
        val p = pin(maxFailures = 2)
        p.verify("9999", 0L)
        p.verify("1234", 0L) // 成功清零
        val again = p.verify("8888", 0L)
        assertFalse(again.lockedOut)
        // KDoc：failures 为失败总账（含历史），成功只清连续段不清总账。
        assertEquals(2L, p.snapshot().failures)
    }

    /** 边界：窗口外失败被标记 expired，不计入窗口内连续失败。 */
    @Test
    fun staleFailuresExpire() {
        val bookkeeper = AttemptBookkeeper(windowMs = 1000L)
        bookkeeper.recordFailure(0L)
        bookkeeper.recordFailure(2000L)
        assertEquals(1, bookkeeper.activeFailures(2000L))
        assertEquals(1L, bookkeeper.expired)
    }

    /** 非法：长度 ≤0 判 invalid，校验不抛异常并记 invalid 账。 */
    @Test
    fun invalidConfigRejected() {
        val p = Pin(PinKind.DIGITS, length = 0, expected = "", maxFailures = 3, cooldownMs = 1000L, windowMs = 1000L)
        assertTrue(p.invalid)
        val verdict = p.verify("1234", 0L)
        assertTrue(verdict.invalid)
        assertEquals(1L, p.snapshot().invalid)
    }

    /** 统计：校验次数、lockedOut、invalid 三路计数各自入账，互不串账。 */
    @Test
    fun countersAreSeparate() {
        val p = pin(maxFailures = 1)
        p.verify("123", 0L) // invalid 长度
        p.verify("9999", 0L) // 失败并锁定
        val stats = p.snapshot()
        assertEquals(2L, stats.verifications)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.lockedOut)
        assertEquals(1L, stats.failures)
    }

    /** 统计：空基线归零，平均失败次数不除零。 */
    @Test
    fun emptyStatsAreZeroed() {
        val stats = LockStats.Empty
        assertEquals(0L, stats.verifications)
        assertEquals(0.0, stats.avgFailures, 1e-9)
        assertEquals(0.0, stats.invalidRatio, 1e-9)
    }

    /** 边界：过期失败不参与达阈判定，窗口外旧账不能把新会话顶到锁定。 */
    @Test
    fun expiredFailuresDoNotTriggerLockout() {
        val p = pin(maxFailures = 3, windowMs = 1000L)
        p.verify("9999", 0L)
        p.verify("8888", 0L)
        val fresh = p.verify("7777", 2000L)
        assertFalse(fresh.lockedOut)
        assertEquals(2L, p.snapshot().expired)
    }
}
