package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedRetryBackoffer] 与 [FeedRetryState] 重试退避状态机单测。
 *
 * 覆盖：首次排程延迟、第二次翻倍、封顶后不再增长、封顶后次数继续耗尽、抖动在上下界内、
 * 抖动确定性、成功终止、达上限终止、不可重试错误终止、终止后请求排程拒绝、首次延迟 0 拒绝、
 * 倍率小于 1 拒绝、最大延迟小于首次拒绝、最大次数 0 拒绝、抖动上限负拒绝、大样本抽样、
 * 幂等、拒绝态吸收。每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认
 * 云端 CI；断言均为可失败断言。
 */
class FeedRetryBackofferTest {

    private fun config(
        first: Long = 1_000L,
        multiplier: Int = 2,
        maxDelay: Long = 8_000L,
        maxAttempts: Int = 3,
        jitter: Long = 0L,
    ): FeedRetryBackoffConfig = FeedRetryBackoffConfig(
        firstDelayMs = first,
        multiplier = multiplier,
        maxDelayMs = maxDelay,
        maxAttempts = maxAttempts,
        jitterCapMs = jitter,
    )

    private fun scheduled(state: FeedRetryState) = state as FeedRetryState.Scheduled

    private fun terminated(state: FeedRetryState) = state as FeedRetryState.Terminated

    private fun rejected(state: FeedRetryState) = state as FeedRetryState.Rejected

    private fun fail(state: FeedRetryState, cfg: FeedRetryBackoffConfig, reason: String? = null) =
        FeedRetryBackoffer.next(state, FeedRetryEvent.Failure(reason), cfg)

    @Test
    fun `create enters scheduled with first delay and zero attempts`() {
        val cfg = config()

        val state = FeedRetryBackoffer.create(cfg)

        val scheduled = scheduled(state)
        assertEquals(FeedRetryBackoffLimits.DEFAULT_FIRST_DELAY_MS, scheduled.nextDelayMs)
        assertEquals(0, scheduled.attemptsUsed)
    }

    @Test
    fun `second failure doubles the base delay`() {
        val cfg = config(jitter = 0L)

        val afterFirst = fail(FeedRetryBackoffer.create(cfg), cfg)

        assertEquals(2_000L, scheduled(afterFirst).nextDelayMs)
        assertEquals(1, scheduled(afterFirst).attemptsUsed)
    }

    @Test
    fun `delay caps at max delay and stops growing`() {
        val cfg = config(maxDelay = 3_000L, maxAttempts = 5)

        var state: FeedRetryState = FeedRetryBackoffer.create(cfg)
        val delays = mutableListOf<Long>()
        while (state is FeedRetryState.Scheduled) {
            delays += state.nextDelayMs
            state = fail(state, cfg)
        }

        assertEquals(listOf(1_000L, 2_000L, 3_000L, 3_000L, 3_000L), delays)
        assertTrue(state is FeedRetryState.Terminated)
    }

    @Test
    fun `after delay cap attempts keep exhausting until limit`() {
        val cfg = config(maxDelay = 2_000L, maxAttempts = 5)

        var state: FeedRetryState = FeedRetryBackoffer.create(cfg)
        var scheduledCount = 0
        while (state is FeedRetryState.Scheduled) {
            scheduledCount++
            state = fail(state, cfg)
        }

        val terminal = terminated(state)
        assertEquals(FeedRetryTerminateReason.CAP_REACHED, terminal.reason)
        assertEquals(5, terminal.attemptsUsed)
        assertEquals(5, scheduledCount)
    }

    @Test
    fun `jitter keeps delay within base plus minus cap bounds`() {
        val cfg = config(jitter = 250L)

        val afterFirst = fail(FeedRetryBackoffer.create(cfg), cfg)
        val afterSecond = fail(afterFirst, cfg)

        val firstDelay = scheduled(afterFirst).nextDelayMs
        assertTrue(firstDelay in 1_750L..2_250L)
        val secondDelay = scheduled(afterSecond).nextDelayMs
        assertTrue(secondDelay in 3_750L..4_250L)
    }

    @Test
    fun `jitter is deterministic for same input`() {
        val cfg = config(jitter = 250L)
        val initial = FeedRetryBackoffer.create(cfg)

        val first = fail(initial, cfg)
        val second = fail(initial, cfg)

        assertEquals(scheduled(first).nextDelayMs, scheduled(second).nextDelayMs)
        assertEquals(scheduled(first).attemptsUsed, scheduled(second).attemptsUsed)
    }

    @Test
    fun `success terminates immediately without scheduling`() {
        val cfg = config()

        val state = FeedRetryBackoffer.next(
            FeedRetryBackoffer.create(cfg),
            FeedRetryEvent.Success,
            cfg,
        )

        val terminal = terminated(state)
        assertEquals(FeedRetryTerminateReason.SUCCESS, terminal.reason)
        assertEquals(0, terminal.attemptsUsed)
    }

    @Test
    fun `reaching attempt cap terminates with attempts counted`() {
        val cfg = config(maxAttempts = 3)

        var state: FeedRetryState = FeedRetryBackoffer.create(cfg)
        state = fail(state, cfg)
        state = fail(state, cfg)
        state = fail(state, cfg, "第三次失败")

        val terminal = terminated(state)
        assertEquals(FeedRetryTerminateReason.CAP_REACHED, terminal.reason)
        assertEquals(3, terminal.attemptsUsed)
        assertEquals("第三次失败", terminal.failureReason)
    }

    @Test
    fun `non retryable failure terminates without scheduling`() {
        val cfg = config()

        val state = FeedRetryBackoffer.next(
            FeedRetryBackoffer.create(cfg),
            FeedRetryEvent.NonRetryableFailure("鉴权失败"),
            cfg,
        )

        val terminal = terminated(state)
        assertEquals(FeedRetryTerminateReason.NON_RETRYABLE_ERROR, terminal.reason)
        assertEquals("鉴权失败", terminal.failureReason)
    }

    @Test
    fun `schedule request after termination is rejected`() {
        val cfg = config()
        val success = FeedRetryBackoffer.next(
            FeedRetryBackoffer.create(cfg),
            FeedRetryEvent.Success,
            cfg,
        )

        val rejectedAfterSuccess = fail(success, cfg)

        assertEquals(
            FeedRetryRejectReason.SCHEDULE_AFTER_TERMINATED,
            rejected(rejectedAfterSuccess).reason,
        )

        var capped: FeedRetryState = FeedRetryBackoffer.create(cfg)
        repeat(3) { capped = fail(capped, cfg) }
        val rejectedAfterCap = fail(capped, cfg)

        assertEquals(
            FeedRetryRejectReason.SCHEDULE_AFTER_TERMINATED,
            rejected(rejectedAfterCap).reason,
        )
    }

    @Test
    fun `zero first delay is rejected`() {
        val cfg = config(first = 0L)

        val state = FeedRetryBackoffer.create(cfg)

        assertEquals(
            FeedRetryRejectReason.FIRST_DELAY_NON_POSITIVE,
            rejected(state).reason,
        )
    }

    @Test
    fun `multiplier below one is rejected`() {
        val cfg = config(multiplier = 0)

        val state = FeedRetryBackoffer.create(cfg)

        assertEquals(
            FeedRetryRejectReason.MULTIPLIER_BELOW_ONE,
            rejected(state).reason,
        )
    }

    @Test
    fun `max delay below first delay is rejected`() {
        val cfg = config(first = 5_000L, maxDelay = 3_000L)

        val state = FeedRetryBackoffer.create(cfg)

        assertEquals(
            FeedRetryRejectReason.MAX_DELAY_BELOW_FIRST,
            rejected(state).reason,
        )
    }

    @Test
    fun `zero max attempts is rejected`() {
        val cfg = config(maxAttempts = 0)

        val state = FeedRetryBackoffer.create(cfg)

        assertEquals(
            FeedRetryRejectReason.MAX_ATTEMPTS_NON_POSITIVE,
            rejected(state).reason,
        )
    }

    @Test
    fun `negative jitter cap is rejected`() {
        val cfg = config(jitter = -1L)

        val state = FeedRetryBackoffer.create(cfg)

        assertEquals(
            FeedRetryRejectReason.JITTER_CAP_NEGATIVE,
            rejected(state).reason,
        )
    }

    @Test
    fun `large sample sweep keeps delay in bounds and terminates at cap`() {
        val samples = listOf(
            config(first = 500L, multiplier = 2, maxDelay = 4_000L, maxAttempts = 6, jitter = 100L),
            config(first = 1_000L, multiplier = 3, maxDelay = 8_000L, maxAttempts = 4, jitter = 300L),
            config(first = 200L, multiplier = 2, maxDelay = 1_600L, maxAttempts = 8, jitter = 50L),
            config(first = 1_200L, multiplier = 1, maxDelay = 1_200L, maxAttempts = 3, jitter = 0L),
        )

        for (cfg in samples) {
            var state: FeedRetryState = FeedRetryBackoffer.create(cfg)
            var guard = 0
            while (state is FeedRetryState.Scheduled) {
                guard++
                assertTrue(guard <= cfg.maxAttempts + 1)
                assertTrue(state.nextDelayMs in 0L..cfg.maxDelayMs)
                assertTrue(state.attemptsUsed <= cfg.maxAttempts)
                state = fail(state, cfg)
            }
            val terminal = terminated(state)
            assertTrue(
                terminal.reason == FeedRetryTerminateReason.CAP_REACHED ||
                    terminal.reason == FeedRetryTerminateReason.NON_RETRYABLE_ERROR,
            )
            assertFalse(terminal.attemptsUsed > cfg.maxAttempts)
        }
    }

    @Test
    fun `next is idempotent for same input`() {
        val cfg = config(jitter = 250L)
        val initial = FeedRetryBackoffer.create(cfg)

        val first = FeedRetryBackoffer.next(initial, FeedRetryEvent.Failure(), cfg)
        val second = FeedRetryBackoffer.next(initial, FeedRetryEvent.Failure(), cfg)

        assertEquals(first, second)
    }

    @Test
    fun `rejected state absorbs later events without reviving`() {
        val cfg = config(first = -1L)
        val rejected = FeedRetryBackoffer.create(cfg)

        val afterSuccess = FeedRetryBackoffer.next(rejected, FeedRetryEvent.Success, cfg)
        val afterFailure = FeedRetryBackoffer.next(rejected, FeedRetryEvent.Failure(), cfg)

        assertEquals(FeedRetryState.Rejected::class.java, afterSuccess::class.java)
        assertEquals(FeedRetryState.Rejected::class.java, afterFailure::class.java)
        assertEquals(
            FeedRetryRejectReason.FIRST_DELAY_NON_POSITIVE,
            rejected(afterFailure).reason,
        )
    }
}
