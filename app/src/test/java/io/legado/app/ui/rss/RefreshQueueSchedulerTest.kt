package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RefreshQueueScheduler] 与 [RefreshQueueState] 纯状态机单测。
 *
 * 覆盖：名额内直接启动、名额满入队、完成后补位、同源重复入队拒绝（在途 / 在队两路径）、
 * 优先级高者先出、同优先级先入先出、队列满拒绝并回报未入队源、源 id 空白拒绝、
 * 并发上限 0 / 负值拒绝、队列上限 0 / 负值拒绝、幂等、单源、三源两并发、队列满后释放再入队、
 * 大样本优先级与 FIFO 次序、确定序不依赖 hash 序、完成未知源吸收、拒绝态吸收、队列满态可推进。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class RefreshQueueSchedulerTest {

    private fun task(
        id: String,
        tier: RefreshPriorityTier = RefreshPriorityTier.NORMAL,
    ): RefreshTask = RefreshTask(id, tier)

    private fun dispatched(state: RefreshQueueState) = state as RefreshQueueState.Dispatched

    private fun queued(state: RefreshQueueState) = state as RefreshQueueState.Queued

    private fun full(state: RefreshQueueState) = state as RefreshQueueState.QueueFull

    private fun rejected(state: RefreshQueueState) = state as RefreshQueueState.Rejected

    private fun enqueue(
        state: RefreshQueueState,
        id: String,
        tier: RefreshPriorityTier = RefreshPriorityTier.NORMAL,
        conc: Int = RefreshQueueLimits.DEFAULT_MAX_CONCURRENT,
        queue: Int = RefreshQueueLimits.DEFAULT_MAX_QUEUED,
    ): RefreshQueueState = RefreshQueueScheduler.reduce(
        state,
        RefreshQueueEvent.Enqueue(task(id, tier)),
        conc,
        queue,
    )

    private fun complete(
        state: RefreshQueueState,
        id: String,
        conc: Int = RefreshQueueLimits.DEFAULT_MAX_CONCURRENT,
        queue: Int = RefreshQueueLimits.DEFAULT_MAX_QUEUED,
    ): RefreshQueueState = RefreshQueueScheduler.reduce(
        state,
        RefreshQueueEvent.Complete(id),
        conc,
        queue,
    )

    @Test
    fun `free slot dispatches task directly without queueing`() {
        val state = RefreshQueueScheduler.create()

        val after = enqueue(state, "a")

        val dispatched = dispatched(after)
        assertEquals("a", dispatched.startedSourceId)
        assertEquals(1, dispatched.inFlightCount)
        assertEquals(0, dispatched.queuedCount)
        assertEquals(listOf("a"), dispatched.inFlight)
        assertTrue(dispatched.waiting.isEmpty())
    }

    @Test
    fun `full slots push extra task into waiting queue`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 2, maxQueued = 20)
        state = enqueue(state, "a", conc = 2)
        state = enqueue(state, "b", conc = 2)
        state = enqueue(state, "c", conc = 2)

        val queued = queued(state)
        assertEquals(1, queued.queuedCount)
        assertEquals(2, queued.inFlightCount)
        assertEquals(listOf("a", "b"), queued.inFlight)
        assertEquals(listOf("c"), queued.waiting.map { it.sourceId })
    }

    @Test
    fun `completion releases slot and refills head of queue`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 2)
        state = enqueue(state, "a", conc = 2)
        state = enqueue(state, "b", conc = 2)
        state = enqueue(state, "c", conc = 2)
        state = complete(state, "a", conc = 2)

        val dispatched = dispatched(state)
        assertEquals("c", dispatched.startedSourceId)
        assertEquals(2, dispatched.inFlightCount)
        assertEquals(0, dispatched.queuedCount)
        assertEquals(listOf("b", "c"), dispatched.inFlight)
    }

    @Test
    fun `duplicate source already in flight rejected`() {
        var state = RefreshQueueScheduler.create()
        state = enqueue(state, "a")

        val again = enqueue(state, "a")

        val rejected = rejected(again)
        assertEquals(RefreshRejectReason.DUPLICATE_SOURCE_ID, rejected.reason)
        assertEquals(listOf("a"), rejected.inFlight)
        assertTrue(rejected.reasonText.contains("a"))
    }

    @Test
    fun `duplicate source already queued rejected`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1)
        state = enqueue(state, "a", conc = 1)
        state = enqueue(state, "b", conc = 1)

        val again = enqueue(state, "b", conc = 1)

        val rejected = rejected(again)
        assertEquals(RefreshRejectReason.DUPLICATE_SOURCE_ID, rejected.reason)
        assertEquals(listOf("b"), rejected.waiting.map { it.sourceId })
    }

    @Test
    fun `higher priority dequeued before lower priority`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1)
        state = enqueue(state, "normal-a", RefreshPriorityTier.NORMAL, conc = 1)
        state = enqueue(state, "high-b", RefreshPriorityTier.HIGH, conc = 1)
        state = enqueue(state, "low-c", RefreshPriorityTier.LOW, conc = 1)

        state = complete(state, "normal-a", conc = 1)
        assertEquals("high-b", dispatched(state).startedSourceId)

        state = complete(state, "high-b", conc = 1)
        assertEquals("low-c", dispatched(state).startedSourceId)
    }

    @Test
    fun `same priority first in first out`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1)
        state = enqueue(state, "a", conc = 1)
        state = enqueue(state, "b", conc = 1)
        state = enqueue(state, "c", conc = 1)

        state = complete(state, "a", conc = 1)
        assertEquals("b", dispatched(state).startedSourceId)

        state = complete(state, "b", conc = 1)
        assertEquals("c", dispatched(state).startedSourceId)
    }

    @Test
    fun `queue full rejected and reports unqueued source without touching queue`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 2)
        state = enqueue(state, "a", conc = 1, queue = 2)
        state = enqueue(state, "b", conc = 1, queue = 2)
        state = enqueue(state, "c", conc = 1, queue = 2)

        val blocked = enqueue(state, "d", conc = 1, queue = 2)

        val full = full(blocked)
        assertEquals(2, full.queueLimit)
        assertEquals("d", full.rejectedSource.sourceId)
        assertEquals(2, full.queuedCount)
        assertEquals(1, full.inFlightCount)
        assertEquals(listOf("b", "c"), full.waiting.map { it.sourceId })
    }

    @Test
    fun `blank source id rejected`() {
        val state = RefreshQueueScheduler.create()

        val blank = RefreshQueueScheduler.reduce(
            state,
            RefreshQueueEvent.Enqueue(task("   ")),
        )
        val empty = RefreshQueueScheduler.reduce(
            state,
            RefreshQueueEvent.Enqueue(task("")),
        )

        assertEquals(RefreshRejectReason.BLANK_SOURCE_ID, rejected(blank).reason)
        assertEquals(RefreshRejectReason.BLANK_SOURCE_ID, rejected(empty).reason)
        assertTrue(rejected(blank).reasonText.isNotBlank())
    }

    @Test
    fun `zero concurrent limit rejected`() {
        val state = RefreshQueueScheduler.create(maxConcurrent = 0)

        val rejected = rejected(state)
        assertEquals(RefreshRejectReason.NON_POSITIVE_CONCURRENCY_LIMIT, rejected.reason)
        assertTrue(rejected.reasonText.contains("0"))
    }

    @Test
    fun `zero queue limit rejected`() {
        val state = RefreshQueueScheduler.create(maxQueued = 0)

        assertEquals(
            RefreshRejectReason.NON_POSITIVE_QUEUE_LIMIT,
            rejected(state).reason,
        )
    }

    @Test
    fun `same input twice yields identical state idempotent`() {
        fun run(): RefreshQueueState {
            var state = RefreshQueueScheduler.create(maxConcurrent = 2, maxQueued = 5)
            state = enqueue(state, "a", conc = 2, queue = 5)
            state = enqueue(state, "b", RefreshPriorityTier.HIGH, conc = 2, queue = 5)
            state = enqueue(state, "c", conc = 2, queue = 5)
            return complete(state, "a", conc = 2, queue = 5)
        }

        assertEquals(run(), run())
    }

    @Test
    fun `single source dispatches then completion leaves empty ledger`() {
        var state = RefreshQueueScheduler.create()

        state = enqueue(state, "only")
        assertEquals("only", dispatched(state).startedSourceId)

        state = complete(state, "only")
        val queued = queued(state)
        assertEquals(0, queued.inFlightCount)
        assertEquals(0, queued.queuedCount)
        assertTrue(queued.inFlight.isEmpty())
        assertTrue(queued.waiting.isEmpty())
    }

    @Test
    fun `three sources two concurrent keep two in flight and one queued`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 2)
        state = enqueue(state, "a", conc = 2)
        state = enqueue(state, "b", conc = 2)
        state = enqueue(state, "c", conc = 2)

        val queued = queued(state)
        assertEquals(2, queued.inFlightCount)
        assertEquals(1, queued.queuedCount)
        assertEquals(listOf("a", "b"), queued.inFlight)
    }

    @Test
    fun `after queue full a release frees room and source re-enters queue`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 1)
        state = enqueue(state, "a", conc = 1, queue = 1)
        state = enqueue(state, "b", conc = 1, queue = 1)
        val blocked = enqueue(state, "c", conc = 1, queue = 1)
        assertEquals("c", full(blocked).rejectedSource.sourceId)

        state = complete(blocked, "a", conc = 1, queue = 1)
        state = enqueue(state, "c", conc = 1, queue = 1)

        val queued = queued(state)
        assertEquals(1, queued.inFlightCount)
        assertEquals(1, queued.queuedCount)
        assertEquals(listOf("b"), queued.inFlight)
        assertEquals(listOf("c"), queued.waiting.map { it.sourceId })
    }

    @Test
    fun `large sample keeps tier order and within tier fifo`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 20)
        state = enqueue(state, "n1", RefreshPriorityTier.NORMAL, conc = 1, queue = 20)
        state = enqueue(state, "h1", RefreshPriorityTier.HIGH, conc = 1, queue = 20)
        state = enqueue(state, "l1", RefreshPriorityTier.LOW, conc = 1, queue = 20)
        state = enqueue(state, "n2", RefreshPriorityTier.NORMAL, conc = 1, queue = 20)
        state = enqueue(state, "h2", RefreshPriorityTier.HIGH, conc = 1, queue = 20)
        state = enqueue(state, "n3", RefreshPriorityTier.NORMAL, conc = 1, queue = 20)
        state = enqueue(state, "l2", RefreshPriorityTier.LOW, conc = 1, queue = 20)
        state = enqueue(state, "n4", RefreshPriorityTier.NORMAL, conc = 1, queue = 20)

        val waiting = queued(state).waiting.map { it.sourceId }
        assertEquals(listOf("h1", "h2", "n2", "n3", "n4", "l1", "l2"), waiting)
    }

    @Test
    fun `deterministic tier sequence does not depend on input hash order`() {
        fun build(ids: List<String>): RefreshQueueState {
            var state = RefreshQueueScheduler.create(maxConcurrent = 1)
            state = enqueue(state, ids[0], RefreshPriorityTier.NORMAL, conc = 1)
            ids.drop(1).forEachIndexed { index, id ->
                val tier = if (index % 2 == 0) RefreshPriorityTier.HIGH else RefreshPriorityTier.LOW
                state = enqueue(state, id, tier, conc = 1)
            }
            return state
        }

        val left = build(listOf("a", "b", "c", "d"))
        val right = build(listOf("d", "c", "b", "a"))

        assertEquals(
            queued(left).waiting.map { it.priority.rank },
            queued(right).waiting.map { it.priority.rank },
        )
        assertEquals(listOf(0, 0, 2), queued(left).waiting.map { it.priority.rank })
    }

    @Test
    fun `negative concurrent limit rejected`() {
        val state = RefreshQueueScheduler.create(maxConcurrent = -2)

        assertEquals(
            RefreshRejectReason.NON_POSITIVE_CONCURRENCY_LIMIT,
            rejected(state).reason,
        )
    }

    @Test
    fun `negative queue limit rejected`() {
        val state = RefreshQueueScheduler.create(maxQueued = -1)

        assertEquals(
            RefreshRejectReason.NON_POSITIVE_QUEUE_LIMIT,
            rejected(state).reason,
        )
    }

    @Test
    fun `complete unknown source absorbs event unchanged`() {
        var state = RefreshQueueScheduler.create()
        state = enqueue(state, "a")
        val before = state

        val after = complete(state, "ghost")

        assertEquals(before, after)
    }

    @Test
    fun `rejected state absorbs further enqueue and complete events`() {
        val rejected = RefreshQueueScheduler.create(maxConcurrent = 0)

        val afterEnqueue = RefreshQueueScheduler.reduce(
            rejected,
            RefreshQueueEvent.Enqueue(task("x")),
        )
        val afterComplete = RefreshQueueScheduler.reduce(
            rejected,
            RefreshQueueEvent.Complete("x"),
        )

        assertEquals(rejected, afterEnqueue)
        assertEquals(rejected, afterComplete)
    }

    @Test
    fun `queue full state still advances on completion release`() {
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 1)
        state = enqueue(state, "a", conc = 1, queue = 1)
        state = enqueue(state, "b", conc = 1, queue = 1)
        val blocked = enqueue(state, "c", conc = 1, queue = 1)

        val advanced = complete(blocked, "a", conc = 1, queue = 1)

        assertEquals("b", dispatched(advanced).startedSourceId)
        assertEquals(1, dispatched(advanced).inFlightCount)
    }
}
