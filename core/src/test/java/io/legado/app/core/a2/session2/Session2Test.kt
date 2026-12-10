package io.legado.app.core.a2.session2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * session2 三包件（StateMachine / Rotator / SessionStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四态只放行登记边，非法跃迁标 illegal 拒绝并保持原态；
 * 到期前 N 分钟刷新，刷新失败标 refreshFailed 保留旧凭据；N ≤0 判 invalid；
 * 平均会话时长按已完成会话计，空集不除零。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Session2Test {

    // —— 状态机合法跃迁 ——

    /** 正常：未登录跃迁到有效，放行且状态落定。 */
    @Test
    fun anonymousToActiveAllowed() {
        val machine = StateMachine()
        val result = machine.transition(SessionState.ACTIVE, nowMs = 0L)
        assertTrue(result.ok)
        assertFalse(result.illegal)
        assertEquals(SessionState.ACTIVE, machine.current)
    }

    /** 正常：有效跃迁到过期，放行。 */
    @Test
    fun activeToExpiredAllowed() {
        val machine = StateMachine(SessionState.ACTIVE)
        val result = machine.transition(SessionState.EXPIRED, 0L)
        assertTrue(result.ok)
        assertEquals(SessionState.EXPIRED, machine.current)
    }

    /** 正常：有效跃迁到注销，放行。 */
    @Test
    fun activeToLoggedOutAllowed() {
        val machine = StateMachine(SessionState.ACTIVE)
        val result = machine.transition(SessionState.LOGGED_OUT, 0L)
        assertTrue(result.ok)
        assertEquals(SessionState.LOGGED_OUT, machine.current)
    }

    /** 正常：过期重新登录回有效，放行。 */
    @Test
    fun expiredToActiveAllowed() {
        val machine = StateMachine(SessionState.EXPIRED)
        val result = machine.transition(SessionState.ACTIVE, 0L)
        assertTrue(result.ok)
        assertEquals(SessionState.ACTIVE, machine.current)
    }

    /** 正常：过期跃迁到注销，放行。 */
    @Test
    fun expiredToLoggedOutAllowed() {
        val machine = StateMachine(SessionState.EXPIRED)
        val result = machine.transition(SessionState.LOGGED_OUT, 0L)
        assertTrue(result.ok)
        assertEquals(SessionState.LOGGED_OUT, machine.current)
    }

    /** 正常：注销后再次登录回有效，放行。 */
    @Test
    fun loggedOutToActiveAllowed() {
        val machine = StateMachine(SessionState.LOGGED_OUT)
        val result = machine.transition(SessionState.ACTIVE, 0L)
        assertTrue(result.ok)
        assertEquals(SessionState.ACTIVE, machine.current)
    }

    // —— 状态机非法跃迁 ——

    /** 非法：未登录不能直接跳过期，拒绝并保持未登录，illegal 计数 +1。 */
    @Test
    fun anonymousToExpiredRejected() {
        val machine = StateMachine()
        val result = machine.transition(SessionState.EXPIRED, 0L)
        assertFalse(result.ok)
        assertTrue(result.illegal)
        assertEquals(SessionState.ANONYMOUS, machine.current)
        assertEquals(1L, machine.illegalCount())
    }

    /** 非法：有效不能退回未登录，拒绝并保持有效。 */
    @Test
    fun activeToAnonymousRejected() {
        val machine = StateMachine(SessionState.ACTIVE)
        val result = machine.transition(SessionState.ANONYMOUS, 0L)
        assertTrue(result.illegal)
        assertEquals(SessionState.ACTIVE, machine.current)
    }

    /** 非法：自环（目标即当前态）按非法处理，不记一次有效跃迁。 */
    @Test
    fun selfLoopIsIllegal() {
        val machine = StateMachine()
        val result = machine.transition(SessionState.ANONYMOUS, 0L)
        assertTrue(result.illegal)
        assertEquals(1L, machine.illegalCount())
    }

    /** 统计：一段有效会话闭合后，完成会话数与净时长入账。 */
    @Test
    fun sessionDurationRecorded() {
        val machine = StateMachine()
        machine.transition(SessionState.ACTIVE, 100L)
        machine.transition(SessionState.EXPIRED, 400L)
        assertEquals(1L, machine.completedSessions())
        assertEquals(300L, machine.totalSessionMs())
    }

    // —— 凭据轮换 ——

    /** 正常：远离到期不进刷新窗口，原样保留凭据，不触发刷新通道。 */
    @Test
    fun farFromExpirySkipsRefresh() {
        val rotator = Rotator(leadMinutes = 5L)
        val credential = Credential("tok", expiresAtMs = 1_000_000L)
        val result = rotator.rotate(0L, credential) { throw AssertionError("不应触发刷新") }
        assertFalse(result.refreshed)
        assertEquals("tok", result.credential.token)
    }

    /** 正常：进入提前量窗口，刷新成功带出换新凭据。 */
    @Test
    fun refreshSucceedsWithinWindow() {
        val rotator = Rotator(leadMinutes = 5L)
        val credential = Credential("tok", expiresAtMs = 10_000L)
        val result = rotator.rotate(9_000L, credential) { Credential("new", 20_000L) }
        assertTrue(result.refreshed)
        assertEquals("new", result.credential.token)
        assertFalse(result.refreshFailed)
    }

    /** 边界：刷新返回 null 判失败，refreshFailed 计数 +1，旧凭据原样保留。 */
    @Test
    fun refreshFailureKeepsOldCredential() {
        val rotator = Rotator(leadMinutes = 5L)
        val credential = Credential("tok", expiresAtMs = 10_000L)
        val result = rotator.rotate(9_000L, credential) { null }
        assertTrue(result.refreshFailed)
        assertEquals("tok", result.credential.token)
        assertEquals(1L, rotator.refreshFailed)
    }

    /** 边界：刷新通道抛异常同样判失败，不把异常炸出内核，旧凭据保留。 */
    @Test
    fun refreshExceptionIsFailure() {
        val rotator = Rotator(leadMinutes = 5L)
        val credential = Credential("tok", expiresAtMs = 10_000L)
        val result = rotator.rotate(9_000L, credential) { throw IllegalStateException("down") }
        assertTrue(result.refreshFailed)
        assertEquals("tok", result.credential.token)
    }

    /** 非法：leadMinutes ≤0 判 invalid，轮换不触发并记 invalid 账。 */
    @Test
    fun nonPositiveLeadIsInvalid() {
        val rotator = Rotator(leadMinutes = 0L)
        assertTrue(rotator.invalid)
        val result = rotator.rotate(0L, Credential("tok", 10_000L)) { null }
        assertTrue(result.invalid)
        assertEquals(1L, rotator.invalidCalls)
    }

    // —— 统计累加器 ——

    /** 统计：跃迁非法、轮换失败、配置非法三路分账；平均时长空集不除零。 */
    @Test
    fun recorderKeepsSeparateCounters() {
        val recorder = SessionStatsRecorder()
        recorder.recordTransition(legal = false)
        recorder.recordRotation(refreshFailed = true, invalid = false)
        recorder.recordRotation(refreshFailed = false, invalid = true)
        val stats = recorder.snapshot()
        assertEquals(1L, stats.illegal)
        assertEquals(1L, stats.refreshFailed)
        assertEquals(1L, stats.invalid)
        assertEquals(0.0, stats.avgSessionMs, 1e-9)
    }

    /** 统计：空基线六项归零。 */
    @Test
    fun emptyStatsAreZeroed() {
        val stats = SessionStats.Empty
        assertEquals(0L, stats.transitions)
        assertEquals(0L, stats.completedSessions)
        assertEquals(0.0, stats.avgSessionMs, 1e-9)
    }
}
