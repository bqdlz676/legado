package io.legado.app.ui.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DownloadRetryPlanner] 与 [DownloadRetryState] 重试退避状态机单测。
 *
 * 覆盖：建机初始台账、登记入途、空白 / 重复登记拒绝、首次退避基数、第二次翻倍、封顶后不再
 * 增长、次数达上限耗尽、上限为 0 首次失败即耗尽、负数次数拒绝、基数非正拒绝、封顶低于基数
 * 拒绝、倍率小于 1 拒绝、溢出夹取不回绕、不可重试立即放弃、成功未命中吸收、成功清零、
 * 同刻多失败确定序、拒绝终态吸收、不可重试 / 重新进入未命中、重新进入保留已试次数、幂等。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class DownloadRetryPlannerTest {

    private fun config(
        base: Long = 1_000L,
        maxDelay: Long = 8_000L,
        multiplier: Int = 2,
        maxAttempts: Int = 3,
    ): DownloadRetryConfig = DownloadRetryConfig(
        baseDelayMs = base,
        maxDelayMs = maxDelay,
        multiplier = multiplier,
        maxAttempts = maxAttempts,
    )

    private fun create(cfg: DownloadRetryConfig): DownloadRetryState =
        DownloadRetryPlanner.create(cfg)

    private fun register(
        state: DownloadRetryState,
        cfg: DownloadRetryConfig,
        taskId: String,
    ): DownloadRetryState = DownloadRetryPlanner.advance(
        state,
        DownloadRetryEvent.Register(taskId),
        cfg,
    )

    private fun reenter(
        state: DownloadRetryState,
        cfg: DownloadRetryConfig,
        taskId: String,
    ): DownloadRetryState = DownloadRetryPlanner.advance(
        state,
        DownloadRetryEvent.Reenter(taskId),
        cfg,
    )

    private fun succeed(
        state: DownloadRetryState,
        cfg: DownloadRetryConfig,
        taskId: String,
    ): DownloadRetryState = DownloadRetryPlanner.advance(
        state,
        DownloadRetryEvent.Success(taskId),
        cfg,
    )

    private fun retryableFail(
        state: DownloadRetryState,
        cfg: DownloadRetryConfig,
        taskId: String,
        reason: String = "",
    ): DownloadRetryState = DownloadRetryPlanner.advance(
        state,
        DownloadRetryEvent.RetryableFailure(taskId, reason),
        cfg,
    )

    private fun nonRetryableFail(
        state: DownloadRetryState,
        cfg: DownloadRetryConfig,
        taskId: String,
        reason: String = "",
    ): DownloadRetryState = DownloadRetryPlanner.advance(
        state,
        DownloadRetryEvent.NonRetryableFailure(taskId, reason),
        cfg,
    )

    private fun asActive(state: DownloadRetryState) = state as DownloadRetryState.Active

    private fun asScheduled(state: DownloadRetryState) = state as DownloadRetryState.RetryScheduled

    private fun asExhausted(state: DownloadRetryState) = state as DownloadRetryState.Exhausted

    private fun asDropped(state: DownloadRetryState) = state as DownloadRetryState.DroppedNonRetryable

    private fun asCleared(state: DownloadRetryState) = state as DownloadRetryState.ClearedSuccess

    private fun asAbsent(state: DownloadRetryState) = state as DownloadRetryState.AbsentNoOp

    private fun asRejected(state: DownloadRetryState) = state as DownloadRetryState.Rejected

    @Test
    fun `create enters idle state with empty ledger`() {
        val state = create(config())

        val idle = state as DownloadRetryState.Idle
        assertTrue(idle.inFlight.isEmpty())
        assertTrue(idle.parked.isEmpty())
    }

    @Test
    fun `register puts task in flight with zero attempts`() {
        val state = register(create(config()), config(), "t1")

        val active = asActive(state)
        assertEquals(1, active.inFlight.size)
        assertEquals("t1", active.inFlight[0].taskId)
        assertEquals(0, active.inFlight[0].attemptsUsed)
        assertTrue(active.parked.isEmpty())
    }

    @Test
    fun `blank task id is rejected`() {
        val state = register(create(config()), config(), "  ")

        val rejected = asRejected(state)
        assertEquals(DownloadRetryRejectReason.BLANK_TASK_ID, rejected.reason)
    }

    @Test
    fun `duplicate register is rejected`() {
        val first = register(create(config()), config(), "t1")
        val second = register(first, config(), "t1")

        val rejected = asRejected(second)
        assertEquals(DownloadRetryRejectReason.DUPLICATE_TASK_ID, rejected.reason)
    }

    @Test
    fun `first retryable failure schedules base delay with one attempt`() {
        val state = retryableFail(register(create(config()), config(), "t1"), config(), "t1")

        val scheduled = asScheduled(state)
        assertEquals("t1", scheduled.parkedTaskId)
        assertEquals(1, scheduled.attemptsUsed)
        assertEquals(1_000L, scheduled.nextDelayMs)
        assertTrue(scheduled.inFlight.isEmpty())
        assertEquals(1, scheduled.parked.size)
    }

    @Test
    fun `second failure doubles delay after reenter`() {
        val cfg = config()
        var state: DownloadRetryState = register(create(cfg), cfg, "t1")
        state = retryableFail(state, cfg, "t1")
        state = reenter(state, cfg, "t1")
        state = retryableFail(state, cfg, "t1")

        val scheduled = asScheduled(state)
        assertEquals(2, scheduled.attemptsUsed)
        assertEquals(2_000L, scheduled.nextDelayMs)
    }

    @Test
    fun `delay caps at ceiling and stops growing`() {
        val cfg = config(base = 1_000L, maxDelay = 3_000L, maxAttempts = 10)
        var state: DownloadRetryState = register(create(cfg), cfg, "t1")
        val delays = mutableListOf<Long>()
        repeat(5) {
            state = retryableFail(state, cfg, "t1")
            delays += asScheduled(state).nextDelayMs
            state = reenter(state, cfg, "t1")
        }

        assertEquals(listOf(1_000L, 2_000L, 3_000L, 3_000L, 3_000L), delays)
    }

    @Test
    fun `exhausts when attempts reach configured cap`() {
        val cfg = config(maxAttempts = 3)
        var state: DownloadRetryState = register(create(cfg), cfg, "t1")
        state = retryableFail(state, cfg, "t1")
        state = reenter(state, cfg, "t1")
        state = retryableFail(state, cfg, "t1")
        state = reenter(state, cfg, "t1")
        state = retryableFail(state, cfg, "t1")

        val exhausted = asExhausted(state)
        assertEquals("t1", exhausted.exhaustedTaskId)
        assertEquals(3, exhausted.attemptsUsed)
        assertTrue(exhausted.parked.isEmpty())
    }

    @Test
    fun `zero cap means first failure exhausts immediately`() {
        val cfg = config(maxAttempts = 0)
        val state = retryableFail(register(create(cfg), cfg, "t1"), cfg, "t1")

        val exhausted = asExhausted(state)
        assertEquals(1, exhausted.attemptsUsed)
        assertEquals("", exhausted.lastReason)
    }

    @Test
    fun `negative max attempts is rejected`() {
        val state = create(config(maxAttempts = -1))

        val rejected = asRejected(state)
        assertEquals(DownloadRetryRejectReason.NEGATIVE_MAX_ATTEMPTS, rejected.reason)
    }

    @Test
    fun `non positive base delay is rejected`() {
        val state = create(config(base = 0L))

        val rejected = asRejected(state)
        assertEquals(DownloadRetryRejectReason.NON_POSITIVE_BASE_DELAY, rejected.reason)
    }

    @Test
    fun `ceiling below base delay is rejected`() {
        val state = create(config(base = 5_000L, maxDelay = 1_000L))

        val rejected = asRejected(state)
        assertEquals(DownloadRetryRejectReason.CEILING_BELOW_BASE_DELAY, rejected.reason)
    }

    @Test
    fun `multiplier below one is rejected`() {
        val state = create(config(multiplier = 0))

        val rejected = asRejected(state)
        assertEquals(DownloadRetryRejectReason.MULTIPLIER_BELOW_ONE, rejected.reason)
    }

    @Test
    fun `overflow is clamped to ceiling without wrapping`() {
        val cfg = config(base = 1_000L, maxDelay = 8_000L, multiplier = 2_000_000_000, maxAttempts = 10)

        val delay = DownloadRetryPlanner.backoffDelayMs(5, cfg)

        assertEquals(8_000L, delay)
        assertTrue(delay in 0L..cfg.maxDelayMs)
    }

    @Test
    fun `non retryable failure drops immediately without parking`() {
        val state = nonRetryableFail(register(create(config()), config(), "t1"), config(), "t1", "鉴权失败")

        val dropped = asDropped(state)
        assertEquals("t1", dropped.taskId)
        assertEquals("鉴权失败", dropped.lastReason)
        assertTrue(dropped.inFlight.isEmpty())
        assertTrue(dropped.parked.isEmpty())
    }

    @Test
    fun `success on unknown task is absent noop and ledger unchanged`() {
        val state = succeed(create(config()), config(), "missing")

        val absent = asAbsent(state)
        assertEquals("missing", absent.taskId)
        assertTrue(absent.inFlight.isEmpty())
        assertTrue(absent.parked.isEmpty())
    }

    @Test
    fun `success clears in flight record and its attempt count`() {
        val state = succeed(register(create(config()), config(), "t1"), config(), "t1")

        val cleared = asCleared(state)
        assertEquals("t1", cleared.taskId)
        assertEquals(0, cleared.attemptsUsed)
        assertTrue(cleared.inFlight.isEmpty())
        assertTrue(cleared.parked.isEmpty())
    }

    @Test
    fun `same moment multiple failures park in deterministic delay then task id order`() {
        val cfg = config()
        var state: DownloadRetryState = register(create(cfg), cfg, "task-b")
        state = register(state, cfg, "task-a")
        state = retryableFail(state, cfg, "task-b")
        state = retryableFail(state, cfg, "task-a")

        val scheduled = asScheduled(state)
        assertEquals(listOf("task-a", "task-b"), scheduled.parked.map { it.taskId })
    }

    @Test
    fun `rejected terminal absorbs later events unchanged`() {
        val rejected = create(config(maxAttempts = -1))
        val afterEvent = DownloadRetryPlanner.advance(
            rejected,
            DownloadRetryEvent.Register("t1"),
            config(),
        )

        assertTrue(afterEvent is DownloadRetryState.Rejected)
        assertEquals(asRejected(rejected).reason, asRejected(afterEvent).reason)
    }

    @Test
    fun `non retryable failure on unknown task is absent noop`() {
        val state = nonRetryableFail(create(config()), config(), "missing")

        assertTrue(state is DownloadRetryState.AbsentNoOp)
        assertTrue(asAbsent(state).parked.isEmpty())
    }

    @Test
    fun `reenter unknown task is absent noop`() {
        val state = reenter(create(config()), config(), "missing")

        assertTrue(state is DownloadRetryState.AbsentNoOp)
        assertTrue(asAbsent(state).parked.isEmpty())
    }

    @Test
    fun `reenter restores previously used attempt count`() {
        val cfg = config()
        var state: DownloadRetryState = register(create(cfg), cfg, "t1")
        state = retryableFail(state, cfg, "t1")
        state = reenter(state, cfg, "t1")

        val active = asActive(state)
        assertEquals(1, active.inFlight[0].attemptsUsed)
        assertTrue(active.parked.isEmpty())
    }

    @Test
    fun `identical inputs produce identical transition`() {
        val cfg = config()
        val snapshot = register(create(cfg), cfg, "t1")
        val first = retryableFail(snapshot, cfg, "t1")
        val second = retryableFail(snapshot, cfg, "t1")

        assertEquals(first, second)
    }
}
