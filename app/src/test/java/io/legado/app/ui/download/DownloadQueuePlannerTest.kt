package io.legado.app.ui.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DownloadQueuePlanner] 与 [DownloadQueueState] 纯状态机单测。
 *
 * 覆盖：名额内直接启动、名额满入队、成功补位 FIFO、在途 / 在队重复入队拒绝、空白 id 拒绝、
 * 槽位上限 0 / 负值拒绝、队列上限 0 拒绝、重试次数为负拒绝、退避基数为零拒绝、上限低于基数
 * 拒绝、倍率小于 1 拒绝、抖动占比越界拒绝、首次失败退避排队、指数增长与封顶夹取、抖动端点、
 * 重试耗尽终态、未知失败吸收、到点回收、空队列取队确定序、队列满不改台账、拒绝态吸收、
 * 同输入确定性、零次尝试配置首败收口、退避台账重复入队拒绝。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class DownloadQueuePlannerTest {

    private fun config(
        baseDelayMs: Long = DownloadQueueLimits.DEFAULT_BASE_DELAY_MS,
        maxDelayMs: Long = DownloadQueueLimits.DEFAULT_MAX_DELAY_MS,
        multiplier: Int = DownloadQueueLimits.DEFAULT_MULTIPLIER,
        maxAttempts: Int = DownloadQueueLimits.DEFAULT_MAX_ATTEMPTS,
        jitterRatio: Double = DownloadQueueLimits.DEFAULT_JITTER_RATIO,
    ) = DownloadBackoffConfig(
        baseDelayMs = baseDelayMs,
        maxDelayMs = maxDelayMs,
        multiplier = multiplier,
        maxAttempts = maxAttempts,
        jitterRatio = jitterRatio,
    )

    private fun enqueue(
        state: DownloadQueueState,
        id: String,
        slots: Int = DownloadQueueLimits.DEFAULT_MAX_SLOTS,
        queued: Int = DownloadQueueLimits.DEFAULT_MAX_QUEUED,
    ): DownloadQueueState = DownloadQueuePlanner.reduce(
        state,
        DownloadQueueEvent.Enqueue(DownloadTask(id)),
        nowMs = 0L,
        jitterUnit = 0.0,
        maxSlots = slots,
        maxQueued = queued,
    )

    private fun succeed(state: DownloadQueueState, id: String): DownloadQueueState =
        DownloadQueuePlanner.reduce(
            state,
            DownloadQueueEvent.Succeed(id),
            nowMs = 0L,
            jitterUnit = 0.0,
        )

    private fun fail(
        state: DownloadQueueState,
        id: String,
        nowMs: Long = 1_000L,
        unit: Double = 0.0,
        reason: String? = "boom",
        backoff: DownloadBackoffConfig = config(),
    ): DownloadQueueState = DownloadQueuePlanner.reduce(
        state,
        DownloadQueueEvent.Fail(id, reason, nowMs, unit),
        nowMs = nowMs,
        jitterUnit = unit,
        config = backoff,
    )

    private fun sweep(state: DownloadQueueState, nowMs: Long): DownloadQueueState =
        DownloadQueuePlanner.reduce(
            state,
            DownloadQueueEvent.SweepDue(nowMs),
            nowMs = nowMs,
            jitterUnit = 0.0,
        )

    private fun takeNext(state: DownloadQueueState): DownloadQueueState =
        DownloadQueuePlanner.reduce(
            state,
            DownloadQueueEvent.TakeNext,
            nowMs = 0L,
            jitterUnit = 0.0,
        )

    private fun dispatched(state: DownloadQueueState) = state as DownloadQueueState.Dispatched
    private fun queued(state: DownloadQueueState) = state as DownloadQueueState.Queued
    private fun parked(state: DownloadQueueState) = state as DownloadQueueState.ParkedForRetry
    private fun exhausted(state: DownloadQueueState) = state as DownloadQueueState.Exhausted
    private fun full(state: DownloadQueueState) = state as DownloadQueueState.QueueFull
    private fun noReady(state: DownloadQueueState) = state as DownloadQueueState.NoReadyTask
    private fun rejected(state: DownloadQueueState) = state as DownloadQueueState.Rejected

    @Test
    fun `create empty ledger has zero counts`() {
        val state = DownloadQueuePlanner.create()

        val idle = state as DownloadQueueState.Idle
        assertTrue(idle.inFlight.isEmpty())
        assertTrue(idle.waiting.isEmpty())
        assertTrue(idle.parked.isEmpty())
    }

    @Test
    fun `free slot dispatches task directly without queueing`() {
        val state = DownloadQueuePlanner.create()

        val after = enqueue(state, "a")

        val dispatched = dispatched(after)
        assertEquals("a", dispatched.startedTaskId)
        assertEquals(1, dispatched.inFlightCount)
        assertEquals(0, dispatched.queuedCount)
        assertEquals(listOf("a"), dispatched.inFlight.map { it.taskId })
        assertTrue(dispatched.waiting.isEmpty())
    }

    @Test
    fun `full slots push extra task into waiting queue`() {
        var state = DownloadQueuePlanner.create(maxSlots = 2, maxQueued = 20)
        state = enqueue(state, "a", slots = 2)
        state = enqueue(state, "b", slots = 2)
        state = enqueue(state, "c", slots = 2)

        val queued = queued(state)
        assertEquals(1, queued.queuedCount)
        assertEquals(2, queued.inFlightCount)
        assertEquals(listOf("a", "b"), queued.inFlight.map { it.taskId })
        assertEquals(listOf("c"), queued.waiting.map { it.taskId })
    }

    @Test
    fun `success releases slot and admits waiting head in fifo order`() {
        var state = DownloadQueuePlanner.create(maxSlots = 2, maxQueued = 20)
        state = enqueue(state, "a", slots = 2)
        state = enqueue(state, "b", slots = 2)
        state = enqueue(state, "c", slots = 2)

        state = succeed(state, "a")

        val dispatched = dispatched(state)
        assertEquals("c", dispatched.startedTaskId)
        assertEquals(2, dispatched.inFlightCount)
        assertEquals(listOf("b", "c"), dispatched.inFlight.map { it.taskId })
        assertTrue(dispatched.waiting.isEmpty())
    }

    @Test
    fun `duplicate enqueue rejected while task in flight`() {
        var state = DownloadQueuePlanner.create()
        state = enqueue(state, "a")

        val after = enqueue(state, "a")

        val rejected = rejected(after)
        assertEquals(DownloadRejectReason.DUPLICATE_TASK_ID, rejected.reason)
        assertEquals(1, rejected.inFlight.size)
    }

    @Test
    fun `duplicate enqueue rejected while task waiting`() {
        var state = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 20)
        state = enqueue(state, "a", slots = 1)
        state = enqueue(state, "b", slots = 1)

        val after = enqueue(state, "b", slots = 1)

        val rejected = rejected(after)
        assertEquals(DownloadRejectReason.DUPLICATE_TASK_ID, rejected.reason)
        assertEquals(listOf("b"), rejected.waiting.map { it.taskId })
    }

    @Test
    fun `blank task id rejected`() {
        val state = DownloadQueuePlanner.create()

        val after = enqueue(state, "   ")

        val rejected = rejected(after)
        assertEquals(DownloadRejectReason.BLANK_TASK_ID, rejected.reason)
        assertTrue(rejected.inFlight.isEmpty())
    }

    @Test
    fun `slot limit zero rejected`() {
        val state = DownloadQueuePlanner.create(maxSlots = 0)

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.NON_POSITIVE_SLOT_LIMIT, rejected.reason)
    }

    @Test
    fun `slot limit negative rejected`() {
        val state = DownloadQueuePlanner.create(maxSlots = -3)

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.NON_POSITIVE_SLOT_LIMIT, rejected.reason)
    }

    @Test
    fun `queue limit zero rejected`() {
        val state = DownloadQueuePlanner.create(maxQueued = 0)

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.NON_POSITIVE_QUEUE_LIMIT, rejected.reason)
    }

    @Test
    fun `negative max attempts rejected`() {
        val state = DownloadQueuePlanner.create(config = config(maxAttempts = -1))

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.NEGATIVE_MAX_ATTEMPTS, rejected.reason)
    }

    @Test
    fun `zero base delay rejected`() {
        val state = DownloadQueuePlanner.create(config = config(baseDelayMs = 0L))

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.NON_POSITIVE_BASE_DELAY, rejected.reason)
    }

    @Test
    fun `ceiling below base delay rejected`() {
        val state = DownloadQueuePlanner.create(
            config = config(baseDelayMs = 2_000L, maxDelayMs = 1_000L),
        )

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.CEILING_BELOW_BASE_DELAY, rejected.reason)
    }

    @Test
    fun `multiplier below one rejected`() {
        val state = DownloadQueuePlanner.create(config = config(multiplier = 0))

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.MULTIPLIER_BELOW_ONE, rejected.reason)
    }

    @Test
    fun `jitter ratio out of range rejected`() {
        val state = DownloadQueuePlanner.create(config = config(jitterRatio = 1.5))

        val rejected = rejected(state)
        assertEquals(DownloadRejectReason.INVALID_JITTER_RATIO, rejected.reason)
    }

    @Test
    fun `first failure parks in backoff with computed delay`() {
        var state = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 20)
        state = enqueue(state, "a", slots = 1)

        val after = fail(state, "a", nowMs = 1_000L, unit = 0.0)

        val parked = parked(after)
        assertEquals("a", parked.parkedTaskId)
        assertEquals(1, parked.attemptsUsed)
        assertEquals(1_600L, parked.delayMs)
        assertEquals(2_600L, parked.nextAttemptAtMs)
        assertTrue(parked.inFlight.isEmpty())
    }

    @Test
    fun `backoff grows exponentially then clamps at ceiling`() {
        val backoff = config()

        assertEquals(1_600L, DownloadQueuePlanner.backoffDelayMs(1, backoff, 0.0))
        assertEquals(3_200L, DownloadQueuePlanner.backoffDelayMs(2, backoff, 0.0))
        assertEquals(6_400L, DownloadQueuePlanner.backoffDelayMs(3, backoff, 0.0))
        assertEquals(6_400L, DownloadQueuePlanner.backoffDelayMs(4, backoff, 0.0))
    }

    @Test
    fun `jitter endpoints stay inside ceiling bounds`() {
        val backoff = config()

        val low = DownloadQueuePlanner.backoffDelayMs(1, backoff, 0.0)
        val high = DownloadQueuePlanner.backoffDelayMs(1, backoff, 1.0)

        assertTrue(low < high)
        assertEquals(2_000L, high)
        assertTrue(high <= backoff.maxDelayMs)
    }

    @Test
    fun `retry exhausted terminal after max attempts`() {
        var state = DownloadQueuePlanner.create(
            config = config(maxAttempts = 2),
            maxSlots = 1,
            maxQueued = 20,
        )
        state = enqueue(state, "a", slots = 1)
        val backoff = config(maxAttempts = 2)
        state = fail(state, "a", nowMs = 1_000L, backoff = backoff)
        state = sweep(state, 3_000L)
        state = takeNext(state)

        val after = fail(state, "a", nowMs = 3_000L, backoff = backoff)

        val exhausted = exhausted(after)
        assertEquals("a", exhausted.exhaustedTaskId)
        assertEquals(2, exhausted.attemptsUsed)
        assertEquals("boom", exhausted.failureReason)
    }

    @Test
    fun `fail unknown task absorbed without ledger change`() {
        val state = DownloadQueuePlanner.create()

        val after = fail(state, "ghost")

        val idle = after as DownloadQueueState.Idle
        assertTrue(idle.parked.isEmpty())
    }

    @Test
    fun `sweep due recycles parked entry back to waiting`() {
        var state = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 20)
        state = enqueue(state, "a", slots = 1)
        state = fail(state, "a", nowMs = 1_000L)

        val after = sweep(state, 2_600L)

        val queued = queued(after)
        assertEquals(listOf("a"), queued.waiting.map { it.taskId })
        assertTrue(queued.parked.isEmpty())
    }

    @Test
    fun `take next on empty waiting returns no ready task`() {
        val state = DownloadQueuePlanner.create()

        val after = takeNext(state)

        val noReady = noReady(after)
        assertTrue(noReady.waiting.isEmpty())
        assertTrue(noReady.inFlight.isEmpty())
    }

    @Test
    fun `queue full rejects new task without mutating ledger`() {
        var state = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 1)
        state = enqueue(state, "a", slots = 1, queued = 1)
        state = enqueue(state, "b", slots = 1, queued = 1)

        val after = enqueue(state, "c", slots = 1, queued = 1)

        val full = full(after)
        assertEquals(1, full.queueLimit)
        assertEquals("c", full.rejectedTask.taskId)
        assertEquals(listOf("b"), full.waiting.map { it.taskId })
        assertEquals(listOf("a"), full.inFlight.map { it.taskId })
    }

    @Test
    fun `rejected state absorbs later events`() {
        val state = DownloadQueuePlanner.create(maxSlots = 0)

        val after = enqueue(state, "a")

        val rejected = rejected(after)
        assertEquals(DownloadRejectReason.NON_POSITIVE_SLOT_LIMIT, rejected.reason)
        assertTrue(rejected.inFlight.isEmpty())
    }

    @Test
    fun `same input twice migration is deterministic`() {
        fun runOnce(): DownloadQueueState {
            var s = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 20)
            s = enqueue(s, "a", slots = 1)
            return fail(s, "a", nowMs = 1_000L, unit = 0.3)
        }

        val first = runOnce()
        val second = runOnce()

        assertEquals(first, second)
    }

    @Test
    fun `zero attempt config terminates on first failure`() {
        var state = DownloadQueuePlanner.create(
            config = config(maxAttempts = 0),
            maxSlots = 1,
            maxQueued = 20,
        )
        state = enqueue(state, "a", slots = 1)

        val after = fail(state, "a", backoff = config(maxAttempts = 0))

        val exhausted = exhausted(after)
        assertEquals("a", exhausted.exhaustedTaskId)
        assertEquals(1, exhausted.attemptsUsed)
    }

    @Test
    fun `parked task cannot be enqueued again`() {
        var state = DownloadQueuePlanner.create(maxSlots = 1, maxQueued = 20)
        state = enqueue(state, "a", slots = 1)
        state = fail(state, "a", nowMs = 1_000L)

        val after = enqueue(state, "a", slots = 1)

        val rejected = rejected(after)
        assertEquals(DownloadRejectReason.DUPLICATE_TASK_ID, rejected.reason)
        assertFalse(rejected.parked.isEmpty())
    }
}
