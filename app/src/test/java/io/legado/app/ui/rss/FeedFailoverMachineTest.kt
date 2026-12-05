package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedFailoverMachine] 与 [FeedFailoverState] 纯状态机单测。
 *
 * 覆盖：首次失败进待重试、连续失败间隔递增、档尾重复末档、达上限切备用、切备用后次数归零、
 * 全部地址耗尽终态、成功归零、空地址集拒绝、重试上限 0 / 负值拒绝、间隔档空拒绝、幂等、
 * 单地址、两地址切换、失败序列重放、阈值边界、确定序、事件序稳定、终态吸收、全局尝试上限、
 * 拒绝态吸收、失败原因不丢。每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，
 * 红绿只认云端 CI；断言均为可失败断言。
 */
class FeedFailoverMachineTest {

    private fun addresses(vararg refs: String): List<FeedAddress> =
        refs.mapIndexed { index, ref ->
            FeedAddress(index = index, isPrimary = index == 0, reference = ref)
        }

    private fun waiting(state: FeedFailoverState) = state as FeedFailoverState.WaitingRetry

    private fun backup(state: FeedFailoverState) = state as FeedFailoverState.SwitchedBackup

    private fun allFailed(state: FeedFailoverState) = state as FeedFailoverState.AllFailed

    private fun rejected(state: FeedFailoverState) = state as FeedFailoverState.Rejected

    private fun failure(state: FeedFailoverState, addresses: List<FeedAddress>) =
        FeedFailoverMachine.reduce(state, FeedFailoverEvent.Failure(), addresses)

    @Test
    fun `first failure enters waiting retry with one attempt and first tier interval`() {
        val sources = addresses("primary", "backup")

        val state = FeedFailoverMachine.create(sources)
        val after = failure(state, sources)

        val waiting = waiting(after)
        assertEquals(0, waiting.addressIndex)
        assertEquals(1, waiting.failedAttempts)
        assertEquals(FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS[0], waiting.nextIntervalMs)
        assertEquals(1, waiting.totalFailures)
    }

    @Test
    fun `consecutive failures increase interval along backoff tiers`() {
        val sources = addresses("primary", "backup")

        val first = failure(FeedFailoverMachine.create(sources), sources)
        val second = failure(first, sources)

        assertEquals(
            FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS[0],
            waiting(first).nextIntervalMs,
        )
        assertEquals(
            FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS[1],
            waiting(second).nextIntervalMs,
        )
        assertEquals(2, waiting(second).failedAttempts)
    }

    @Test
    fun `interval repeats last tier after tiers exhausted`() {
        val sources = addresses("primary", "backup")
        val tiers = listOf(1_000L, 3_000L)

        var state = FeedFailoverMachine.create(sources, retryLimit = 5, backoffTiers = tiers)
        repeat(2) {
            state = FeedFailoverMachine.reduce(
                state, FeedFailoverEvent.Failure(), sources,
                retryLimit = 5, backoffTiers = tiers,
            )
        }
        val third = FeedFailoverMachine.reduce(
            state, FeedFailoverEvent.Failure(), sources,
            retryLimit = 5, backoffTiers = tiers,
        )
        val fourth = FeedFailoverMachine.reduce(
            third, FeedFailoverEvent.Failure(), sources,
            retryLimit = 5, backoffTiers = tiers,
        )

        assertEquals(3_000L, waiting(third).nextIntervalMs)
        assertEquals(3_000L, waiting(fourth).nextIntervalMs)
        assertEquals(4, waiting(fourth).failedAttempts)
    }

    @Test
    fun `reach retry limit switches to backup and resets count`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        repeat(2) { state = failure(state, sources) }
        val switched = failure(state, sources)

        val backup = backup(switched)
        assertEquals(1, backup.backupIndex)
        assertEquals("backup", backup.reference)
        assertEquals(3, backup.totalFailures)
        assertFalse(switched is FeedFailoverState.WaitingRetry)
    }

    @Test
    fun `after switch backup failure starts attempt count from zero`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        repeat(3) { state = failure(state, sources) }
        val onBackup = failure(state, sources)

        val waiting = waiting(onBackup)
        assertEquals(1, waiting.addressIndex)
        assertEquals(1, waiting.failedAttempts)
        assertEquals(FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS[0], waiting.nextIntervalMs)
    }

    @Test
    fun `all addresses exhausted reaches all failed terminal`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        repeat(6) { state = failure(state, sources) }

        val terminal = allFailed(state)
        assertEquals("ADDRESSES_EXHAUSTED", terminal.reason)
        assertEquals(2, terminal.exhaustedAddressCount)
        assertEquals(6, terminal.totalFailures)
    }

    @Test
    fun `success resets attempt count to zero and keeps total tally`() {
        val sources = addresses("primary", "backup")

        val failed = failure(FeedFailoverMachine.create(sources), sources)
        val recovered = FeedFailoverMachine.reduce(failed, FeedFailoverEvent.Success, sources)

        val waiting = waiting(recovered)
        assertEquals(0, waiting.failedAttempts)
        assertEquals(0L, waiting.nextIntervalMs)
        assertEquals(1, waiting.totalFailures)
        assertEquals(null, waiting.failureReason)
    }

    @Test
    fun `empty address set rejected without issuing any switch`() {
        val state = FeedFailoverMachine.create(emptyList())

        val rejected = rejected(state)
        assertEquals(FeedFailoverRejectReason.EMPTY_ADDRESSES, rejected.reason)
        assertTrue(rejected.reasonText.isNotBlank())
    }

    @Test
    fun `zero retry limit rejected`() {
        val state = FeedFailoverMachine.create(addresses("primary"), retryLimit = 0)

        val rejected = rejected(state)
        assertEquals(FeedFailoverRejectReason.NON_POSITIVE_RETRY_LIMIT, rejected.reason)
        assertTrue(rejected.reasonText.contains("0"))
    }

    @Test
    fun `negative retry limit rejected`() {
        val state = FeedFailoverMachine.create(addresses("primary"), retryLimit = -3)

        assertEquals(
            FeedFailoverRejectReason.NON_POSITIVE_RETRY_LIMIT,
            rejected(state).reason,
        )
    }

    @Test
    fun `empty backoff tiers rejected`() {
        val state = FeedFailoverMachine.create(
            addresses("primary", "backup"),
            backoffTiers = emptyList(),
        )

        val rejected = rejected(state)
        assertEquals(FeedFailoverRejectReason.EMPTY_BACKOFF_TIERS, rejected.reason)
    }

    @Test
    fun `same input twice yields identical output idempotent`() {
        val sources = addresses("a", "b", "c")

        fun run(): FeedFailoverState {
            var state = FeedFailoverMachine.create(sources)
            repeat(3) { state = failure(state, sources) }
            return state
        }

        assertEquals(run(), run())
    }

    @Test
    fun `single address fails over to all failed after its limit`() {
        val sources = addresses("only")

        var state = FeedFailoverMachine.create(sources)
        repeat(2) { state = failure(state, sources) }
        val terminal = failure(state, sources)

        val failed = allFailed(terminal)
        assertEquals("ADDRESSES_EXHAUSTED", failed.reason)
        assertEquals(1, failed.exhaustedAddressCount)
        assertEquals(3, failed.totalFailures)
    }

    @Test
    fun `two addresses switch primary to backup in declared order`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        repeat(3) { state = failure(state, sources) }

        assertEquals(1, backup(state).backupIndex)
        assertEquals("backup", backup(state).reference)
        assertFalse(backup(state).isPrimary)
    }

    @Test
    fun `three failure sequence replays to the same state`() {
        val sources = addresses("primary", "backup")

        fun replay(): List<FeedFailoverState> {
            var state = FeedFailoverMachine.create(sources)
            val trail = mutableListOf<FeedFailoverState>()
            repeat(3) {
                state = failure(state, sources)
                trail += state
            }
            return trail
        }

        assertEquals(replay(), replay())
    }

    @Test
    fun `threshold boundary last allowed retry still waits then next switches`() {
        val sources = addresses("primary", "backup")

        val first = failure(FeedFailoverMachine.create(sources), sources)
        val second = failure(first, sources)
        val third = failure(second, sources)

        assertEquals(2, waiting(second).failedAttempts)
        assertTrue(second is FeedFailoverState.WaitingRetry)
        assertTrue(third is FeedFailoverState.SwitchedBackup)
    }

    @Test
    fun `deterministic order follows declared address list not hash order`() {
        val left = addresses("alpha", "bravo", "charlie")
        val right = addresses("charlie", "bravo", "alpha")

        fun switchOf(sources: List<FeedAddress>): FeedFailoverState {
            var state = FeedFailoverMachine.create(sources)
            repeat(3) { state = failure(state, sources) }
            return state
        }

        assertEquals(1, backup(switchOf(left)).backupIndex)
        assertEquals(1, backup(switchOf(right)).backupIndex)
        assertEquals("bravo", backup(switchOf(right)).reference)
    }

    @Test
    fun `event order stable success after failures restarts backoff from first tier`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        state = failure(state, sources)
        state = failure(state, sources)
        state = FeedFailoverMachine.reduce(state, FeedFailoverEvent.Success, sources)
        val restarted = failure(state, sources)

        assertEquals(1, waiting(restarted).failedAttempts)
        assertEquals(
            FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS[0],
            waiting(restarted).nextIntervalMs,
        )
    }

    @Test
    fun `terminal all failed absorbs further failure and success events`() {
        val sources = addresses("only")

        var state = FeedFailoverMachine.create(sources)
        repeat(3) { state = failure(state, sources) }
        val terminal = state

        val afterFailure = failure(terminal, sources)
        val afterSuccess = FeedFailoverMachine.reduce(terminal, FeedFailoverEvent.Success, sources)

        assertEquals(terminal, afterFailure)
        assertEquals(terminal, afterSuccess)
    }

    @Test
    fun `global failure attempt cap reaches all failed before backup exhausts`() {
        val sources = addresses("primary", "backup", "third")

        var state = FeedFailoverMachine.create(sources, maxFailureAttempts = 4)
        repeat(4) {
            state = FeedFailoverMachine.reduce(
                state, FeedFailoverEvent.Failure(), sources,
                maxFailureAttempts = 4,
            )
        }

        val terminal = allFailed(state)
        assertEquals("ATTEMPT_CAP_REACHED", terminal.reason)
        assertEquals(4, terminal.totalFailures)
    }

    @Test
    fun `rejected state absorbs further events`() {
        val rejected = FeedFailoverMachine.create(emptyList())

        val afterFailure = FeedFailoverMachine.reduce(
            rejected,
            FeedFailoverEvent.Failure(),
            emptyList(),
        )
        val afterSuccess = FeedFailoverMachine.reduce(
            rejected,
            FeedFailoverEvent.Success,
            emptyList(),
        )

        assertEquals(rejected, afterFailure)
        assertEquals(rejected, afterSuccess)
    }

    @Test
    fun `switched backup carries backup index reference and preserved reason`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        state = FeedFailoverMachine.reduce(
            state,
            FeedFailoverEvent.Failure(reason = "连接超时"),
            sources,
        )
        state = FeedFailoverMachine.reduce(
            state,
            FeedFailoverEvent.Failure(reason = "连接超时"),
            sources,
        )
        val switched = FeedFailoverMachine.reduce(
            state,
            FeedFailoverEvent.Failure(reason = "连接超时"),
            sources,
        )

        val backup = backup(switched)
        assertEquals(1, backup.backupIndex)
        assertEquals("backup", backup.reference)
        assertEquals("连接超时", backup.failureReason)
    }

    @Test
    fun `failure reason preserved into waiting state and terminal`() {
        val sources = addresses("only")

        val first = FeedFailoverMachine.reduce(
            FeedFailoverMachine.create(sources),
            FeedFailoverEvent.Failure(reason = "鉴权拒绝"),
            sources,
        )
        var state = first
        repeat(2) { state = failure(state, sources) }

        assertEquals("鉴权拒绝", waiting(first).failureReason)
        assertEquals("鉴权拒绝", allFailed(state).failureReason)
    }

    @Test
    fun `start event resets current address to head with zero attempts`() {
        val sources = addresses("primary", "backup")

        var state = FeedFailoverMachine.create(sources)
        repeat(3) { state = failure(state, sources) }
        val restarted = FeedFailoverMachine.reduce(state, FeedFailoverEvent.Start, sources)

        val waiting = waiting(restarted)
        assertEquals(0, waiting.addressIndex)
        assertEquals(0, waiting.failedAttempts)
        assertEquals(0L, waiting.nextIntervalMs)
        assertEquals(3, waiting.totalFailures)
    }
}
