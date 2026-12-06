package io.legado.app.core.sourceauth

import io.legado.app.core.sourceauth.authstate.AuthEdge
import io.legado.app.core.sourceauth.authstate.AuthEvent
import io.legado.app.core.sourceauth.authstate.AuthMachineResult
import io.legado.app.core.sourceauth.authstate.AuthReplayResult
import io.legado.app.core.sourceauth.authstate.AuthState
import io.legado.app.core.sourceauth.authstate.AuthStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourceauth/authstate 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：合法迁移边、非法跳转拒绝留痕、状态保持、时刻回传、序列回放走完与中途阻断。
 */
class AuthStateTest {

    private fun advance(state: AuthState, event: AuthEvent, nowMs: Long = 1700000000000L) =
        AuthStateMachine.advance(state, event, nowMs)

    @Test
    fun `未登录登录成功落到已登录`() {
        val result = advance(AuthState.NOT_LOGGED_IN, AuthEvent.LOGIN)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.LOGGED_IN, (result as AuthMachineResult.Success).nextState)
        assertEquals(AuthState.LOGGED_IN, result.trace.to)
    }

    @Test
    fun `已登录会话过期落到过期`() {
        val result = advance(AuthState.LOGGED_IN, AuthEvent.SESSION_EXPIRE)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.EXPIRED, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `过期续期成功回到已登录`() {
        val result = advance(AuthState.EXPIRED, AuthEvent.SESSION_REFRESH)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.LOGGED_IN, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `过期重新登录回到已登录`() {
        val result = advance(AuthState.EXPIRED, AuthEvent.LOGIN)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.LOGGED_IN, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `验证码通过落到已登录`() {
        val result = advance(AuthState.CAPTCHA_REQUIRED, AuthEvent.RESOLVE_CAPTCHA)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.LOGGED_IN, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `已登录登出回到未登录`() {
        val result = advance(AuthState.LOGGED_IN, AuthEvent.LOGOUT)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.NOT_LOGGED_IN, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `验证码态登出回到未登录`() {
        val result = advance(AuthState.CAPTCHA_REQUIRED, AuthEvent.LOGOUT)
        assertTrue(result is AuthMachineResult.Success)
        assertEquals(AuthState.NOT_LOGGED_IN, (result as AuthMachineResult.Success).nextState)
    }

    @Test
    fun `未登录提交验证码按非法跳转拒绝`() {
        val result = advance(AuthState.NOT_LOGGED_IN, AuthEvent.RESOLVE_CAPTCHA)
        assertTrue(result is AuthMachineResult.Rejected)
        val rejected = result as AuthMachineResult.Rejected
        assertEquals(AuthState.NOT_LOGGED_IN, rejected.from)
        assertNull(rejected.trace.to)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `过期态提交验证码按非法跳转拒绝`() {
        val result = advance(AuthState.EXPIRED, AuthEvent.RESOLVE_CAPTCHA)
        assertTrue(result is AuthMachineResult.Rejected)
        assertEquals(AuthState.EXPIRED, (result as AuthMachineResult.Rejected).from)
    }

    @Test
    fun `已登录重复登录按非法跳转拒绝`() {
        val result = advance(AuthState.LOGGED_IN, AuthEvent.LOGIN)
        assertTrue(result is AuthMachineResult.Rejected)
        assertEquals(AuthState.LOGGED_IN, (result as AuthMachineResult.Rejected).from)
    }

    @Test
    fun `表内无边时查表返回空目标`() {
        assertNull(AuthEdge.targetOf(AuthState.EXPIRED, AuthEvent.RESOLVE_CAPTCHA))
    }

    @Test
    fun `裁决时刻原样回传`() {
        val result = advance(AuthState.NOT_LOGGED_IN, AuthEvent.LOGIN, nowMs = 1700000000123L)
        assertEquals(1700000000123L, (result as AuthMachineResult.Success).recordedAtMs)
    }

    @Test
    fun `合法序列回放走完`() {
        val replay = AuthStateMachine.replay(
            AuthState.NOT_LOGGED_IN,
            listOf(AuthEvent.CAPTCHA_CHALLENGE, AuthEvent.RESOLVE_CAPTCHA),
            1700000000000L,
        )
        assertTrue(replay is AuthReplayResult.Complete)
        val complete = replay as AuthReplayResult.Complete
        assertEquals(AuthState.LOGGED_IN, complete.state)
        assertEquals(2, complete.traces.size)
    }

    @Test
    fun `序列遇非法跳转中途阻断并保留前序留痕`() {
        val replay = AuthStateMachine.replay(
            AuthState.NOT_LOGGED_IN,
            listOf(AuthEvent.LOGIN, AuthEvent.RESOLVE_CAPTCHA),
            1700000000000L,
        )
        assertTrue(replay is AuthReplayResult.Blocked)
        val blocked = replay as AuthReplayResult.Blocked
        assertEquals(AuthState.LOGGED_IN, blocked.state)
        assertEquals(1, blocked.traces.size)
        assertEquals(AuthEvent.RESOLVE_CAPTCHA, blocked.rejected.event)
    }

    @Test
    fun `空序列回放保持起始态`() {
        val replay = AuthStateMachine.replay(
            AuthState.EXPIRED,
            emptyList(),
            1700000000000L,
        )
        assertTrue(replay is AuthReplayResult.Complete)
        assertEquals(AuthState.EXPIRED, (replay as AuthReplayResult.Complete).state)
    }
}
