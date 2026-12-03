package io.legado.app.ui.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AccountAuthPlanner] 纯函数单测：逐 sealed 分支与六类边界推演登录态闸、令牌闸、
 * 迁移进行中闸、已迁移闸、空库 / 非法数 / 超上限闸与三档提示分档。纯 JVM，不引平台 /
 * 视图类型；断言都打到状态类型、原因码、档位、回带的本地标记与条目数，可失败。
 */
class AccountAuthPlannerTest {

    private fun decide(
        loginState: AuthLoginState = AuthLoginState.LOGGED_IN,
        localEntryCount: Int = 5,
        phase: MigrationPhase = MigrationPhase.IDLE,
        migratedAlready: Boolean = false,
        token: String = "session-token",
    ): AccountAuthDecision = AccountAuthPlanner.decide(
        loginState = loginState,
        localEntryCount = localEntryCount,
        phase = phase,
        migratedAlready = migratedAlready,
        token = token,
    )

    private fun rejected(decision: AccountAuthDecision): AccountAuthDecision.Rejected =
        decision as AccountAuthDecision.Rejected

    private fun prompted(decision: AccountAuthDecision): AccountAuthDecision.PromptMigration =
        decision as AccountAuthDecision.PromptMigration

    @Test
    fun `unknown login state rejects before any migration branch`() {
        val decision = decide(loginState = AuthLoginState.UNKNOWN)

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.LOGIN_STATE_UNKNOWN, rejected.reason)
    }

    @Test
    fun `not logged in does not trigger migration`() {
        val decision = decide(loginState = AuthLoginState.NOT_LOGGED_IN, localEntryCount = 30)

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.NOT_LOGGED_IN, rejected.reason)
    }

    @Test
    fun `login failed keeps local entry count and migrated mark`() {
        val decision = decide(
            loginState = AuthLoginState.LOGIN_FAILED,
            localEntryCount = 12,
            migratedAlready = true,
        )

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.LOGIN_FAILED_CONFLICT, rejected.reason)
        assertEquals(12, rejected.retainedEntryCount)
        assertTrue(rejected.retainedMigrated)
    }

    @Test
    fun `blank token rejects as empty token`() {
        val decision = decide(token = "")

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.EMPTY_TOKEN, rejected.reason)
    }

    @Test
    fun `whitespace only token rejects as empty token`() {
        val decision = decide(token = "   ")

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.EMPTY_TOKEN, rejected.reason)
    }

    @Test
    fun `migration in progress blocks repeat trigger`() {
        val decision = decide(phase = MigrationPhase.IN_PROGRESS, localEntryCount = 40)

        assertTrue(decision is AccountAuthDecision.MigrationRunning)
    }

    @Test
    fun `in progress blocks even when logged in with entries`() {
        val decision = decide(
            loginState = AuthLoginState.LOGGED_IN,
            localEntryCount = 40,
            phase = MigrationPhase.IN_PROGRESS,
        )

        assertTrue(decision is AccountAuthDecision.MigrationRunning)
        assertTrue(decision !is AccountAuthDecision.PromptMigration)
    }

    @Test
    fun `already migrated flag returns already migrated`() {
        val decision = decide(migratedAlready = true, localEntryCount = 40)

        assertTrue(decision is AccountAuthDecision.AlreadyMigrated)
    }

    @Test
    fun `phase done returns already migrated`() {
        val decision = decide(phase = MigrationPhase.DONE, localEntryCount = 40)

        assertTrue(decision is AccountAuthDecision.AlreadyMigrated)
    }

    @Test
    fun `zero local entries is no local data`() {
        val decision = decide(localEntryCount = 0)

        assertTrue(decision is AccountAuthDecision.NoLocalData)
    }

    @Test
    fun `negative entry count rejects invalid count`() {
        val decision = decide(localEntryCount = -3)

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.INVALID_ENTRY_COUNT, rejected.reason)
    }

    @Test
    fun `entries over cap rejects and keeps local mark`() {
        // 按 KDoc 闸序：已迁移标记闸（第 6 闸）先于超上限闸（第 9 闸）；命中超上限拒绝须未带已迁移标记。
        val decision = decide(localEntryCount = AccountAuthLimits.MAX_ENTRIES + 1)

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.ENTRY_COUNT_OVER_CAP, rejected.reason)
        assertEquals(AccountAuthLimits.MAX_ENTRIES + 1, rejected.retainedEntryCount)
        assertFalse(rejected.retainedMigrated)
    }

    @Test
    fun `max entries boundary allowed as large tier`() {
        val decision = decide(localEntryCount = AccountAuthLimits.MAX_ENTRIES)

        val prompted = prompted(decision)
        assertEquals(PromptTier.LARGE, prompted.tier)
        assertEquals(AccountAuthLimits.MAX_ENTRIES, prompted.entryCount)
    }

    @Test
    fun `small boundary at small max is small tier`() {
        val decision = decide(localEntryCount = AccountAuthLimits.SMALL_MAX)

        assertEquals(PromptTier.SMALL, prompted(decision).tier)
    }

    @Test
    fun `medium boundary at medium max is medium tier`() {
        val decision = decide(localEntryCount = AccountAuthLimits.MEDIUM_MAX)

        assertEquals(PromptTier.MEDIUM, prompted(decision).tier)
    }

    @Test
    fun `above medium max is large tier`() {
        val decision = decide(localEntryCount = AccountAuthLimits.MEDIUM_MAX + 1)

        assertEquals(PromptTier.LARGE, prompted(decision).tier)
    }

    @Test
    fun `happy path small echoes entry count`() {
        val decision = decide(localEntryCount = 5)

        val prompted = prompted(decision)
        assertEquals(PromptTier.SMALL, prompted.tier)
        assertEquals(5, prompted.entryCount)
    }

    @Test
    fun `happy path medium echoes entry count`() {
        val decision = decide(localEntryCount = 60)

        val prompted = prompted(decision)
        assertEquals(PromptTier.MEDIUM, prompted.tier)
        assertEquals(60, prompted.entryCount)
    }

    @Test
    fun `happy path large echoes entry count`() {
        val decision = decide(localEntryCount = 300)

        val prompted = prompted(decision)
        assertEquals(PromptTier.LARGE, prompted.tier)
        assertEquals(300, prompted.entryCount)
    }

    @Test
    fun `same input decides deterministically`() {
        val first = decide(localEntryCount = 60)
        val second = decide(localEntryCount = 60)

        assertEquals(first, second)
    }

    @Test
    fun `done phase overrides empty local entries`() {
        val decision = decide(phase = MigrationPhase.DONE, localEntryCount = 0)

        assertTrue(decision is AccountAuthDecision.AlreadyMigrated)
    }

    @Test
    fun `empty token rejection preserves migrated mark`() {
        val decision = decide(token = "", migratedAlready = true)

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.EMPTY_TOKEN, rejected.reason)
        assertTrue(rejected.retainedMigrated)
    }

    @Test
    fun `failed login with empty local data keeps retained mark`() {
        val decision = decide(
            loginState = AuthLoginState.LOGIN_FAILED,
            localEntryCount = 0,
            migratedAlready = false,
        )

        val rejected = rejected(decision)
        assertEquals(AuthRejectReason.LOGIN_FAILED_CONFLICT, rejected.reason)
        assertEquals(0, rejected.retainedEntryCount)
    }

    @Test
    fun `idle not migrated in range reaches prompt branch`() {
        val decision = decide(
            loginState = AuthLoginState.LOGGED_IN,
            localEntryCount = 18,
            phase = MigrationPhase.IDLE,
            migratedAlready = false,
        )

        assertTrue(decision is AccountAuthDecision.PromptMigration)
    }
}
