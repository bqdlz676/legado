package io.legado.app.ui.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DownloadPriorityPlanner] 与 [DownloadPriorityState] 纯裁决状态机单测。
 *
 * 覆盖：空快照放行、名额满排队、有名额即放行、并发上限 0 / 负值拒绝、优先级上下越界拒绝、
 * 空白标识拒绝、在队 / 在途同键合并、队列超上限拒绝、非正队列上限拒绝、在飞数为负拒绝、
 * 优先级降序、同优先级按入队序、混合次序、裁决不改台账、合并后队列长度不变、边界档位
 * 可接受、放行计数正确。每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿
 * 只认云端 CI；断言均为可失败断言。
 */
class DownloadPriorityPlannerTest {

    private fun task(id: String, priority: Int, ordinal: Long) =
        DownloadPriorityTask(taskId = id, priority = priority, ordinal = ordinal)

    private fun snapshot(
        inFlight: List<DownloadPriorityTask> = emptyList(),
        waiting: List<DownloadPriorityTask> = emptyList(),
    ) = DownloadPrioritySnapshot(inFlight = inFlight, waiting = waiting)

    @Test
    fun admitWhenSlotFreeOnEmptySnapshot() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-1", 50, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Admit)
        val admit = decision as DownloadPriorityDecision.Admit
        assertEquals("book-1", admit.startedTaskId)
        assertEquals(0, admit.queuedCount)
        assertEquals(1, admit.inFlightCount)
    }

    @Test
    fun queueWhenSlotsFull() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-2", 50, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Queue)
        val queue = decision as DownloadPriorityDecision.Queue
        assertEquals("book-2", queue.queuedTaskId)
        assertEquals(1, queue.queuedCount)
        assertEquals(DownloadPriorityLimits.DEFAULT_MAX_SLOTS, queue.inFlightCount)
    }

    @Test
    fun admitEvenWhenWaitingBacklogExists() {
        val waiting = listOf(task("backlog-1", 10, 1L), task("backlog-2", 20, 2L))
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(waiting = waiting),
            inFlightCount = 2,
            candidate = task("book-3", 50, 3L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Admit)
        val admit = decision as DownloadPriorityDecision.Admit
        assertEquals(2, admit.queuedCount)
        assertEquals(3, admit.inFlightCount)
    }

    @Test
    fun rejectWhenSlotsLimitIsZero() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-4", 50, 1L),
            maxSlots = 0,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Reject)
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.SLOT_LIMIT_ZERO, reject.reason)
    }

    @Test
    fun rejectWhenSlotsLimitIsNegative() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-5", 50, 1L),
            maxSlots = -2,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Reject)
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.SLOT_LIMIT_NEGATIVE, reject.reason)
    }

    @Test
    fun rejectPriorityAboveMax() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-6", DownloadPriorityLimits.MAX_PRIORITY + 1, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.PRIORITY_OUT_OF_RANGE, reject.reason)
    }

    @Test
    fun rejectPriorityBelowMin() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-7", DownloadPriorityLimits.MIN_PRIORITY - 1, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.PRIORITY_OUT_OF_RANGE, reject.reason)
    }

    @Test
    fun rejectBlankTaskId() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("   ", 50, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.BLANK_TASK_ID, reject.reason)
    }

    @Test
    fun mergeWaitingDuplicateKeepsCounts() {
        val waiting = listOf(task("book-8", 20, 1L))
        val before = waiting.size
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(waiting = waiting),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-8", 90, 9L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertTrue(decision is DownloadPriorityDecision.Merge)
        val merge = decision as DownloadPriorityDecision.Merge
        assertEquals("book-8", merge.mergedTaskId)
        assertEquals(20, merge.previousPriority)
        assertEquals(90, merge.newPriority)
        assertEquals(before, merge.queuedCount)
        assertEquals(0, merge.inFlightCount)
    }

    @Test
    fun mergeInFlightDuplicate() {
        val inFlight = listOf(task("book-9", 30, 1L))
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(inFlight = inFlight),
            inFlightCount = 1,
            candidate = task("book-9", 70, 2L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val merge = decision as DownloadPriorityDecision.Merge
        assertEquals(30, merge.previousPriority)
        assertEquals(70, merge.newPriority)
        assertEquals(1, merge.inFlightCount)
    }

    @Test
    fun rejectWhenQueueOverCapacity() {
        val waiting = (1..DownloadPriorityLimits.DEFAULT_MAX_QUEUED).map {
            task("queued-$it", 10, it.toLong())
        }
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(waiting = waiting),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-10", 50, 99L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.QUEUE_OVER_CAPACITY, reject.reason)
    }

    @Test
    fun rejectWhenQueuedLimitNonPositive() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-11", 50, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = 0,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.NON_POSITIVE_QUEUE_LIMIT, reject.reason)
    }

    @Test
    fun rejectWhenInFlightCountNegative() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = -1,
            candidate = task("book-12", 50, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val reject = decision as DownloadPriorityDecision.Reject
        assertEquals(DownloadPriorityRejectReason.NEGATIVE_IN_FLIGHT_COUNT, reject.reason)
    }

    @Test
    fun orderWaitingPutsHigherPriorityFirst() {
        val waiting = listOf(task("low", 30, 1L), task("high", 80, 2L))
        val ordered = DownloadPriorityPlanner.orderedWaiting(snapshot(waiting = waiting))
        assertEquals("high", ordered.first().taskId)
        assertEquals("low", ordered.last().taskId)
    }

    @Test
    fun orderSamePriorityFollowsEnqueueOrdinal() {
        val waiting = listOf(task("later", 50, 5L), task("earlier", 50, 2L))
        val ordered = DownloadPriorityPlanner.orderedWaiting(snapshot(waiting = waiting))
        assertEquals("earlier", ordered.first().taskId)
        assertEquals("later", ordered.last().taskId)
    }

    @Test
    fun orderMixedPriorityDescThenOrdinalAsc() {
        val waiting = listOf(
            task("a", 80, 9L),
            task("b", 60, 1L),
            task("c", 60, 2L),
            task("d", 80, 3L),
        )
        val ordered = DownloadPriorityPlanner.orderedWaiting(snapshot(waiting = waiting))
        assertEquals(listOf("d", "a", "b", "c"), ordered.map { it.taskId })
    }

    @Test
    fun decideDoesNotMutateInputSnapshot() {
        val waiting = mutableListOf(task("book-13", 20, 1L))
        val before = waiting.toList()
        DownloadPriorityPlanner.decide(
            snapshot = snapshot(waiting = waiting),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-14", 50, 2L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertEquals(before, waiting)
        assertEquals(1, waiting.size)
    }

    @Test
    fun boundaryPriorityValuesAreAccepted() {
        val low = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-15", DownloadPriorityLimits.MIN_PRIORITY, 1L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val high = DownloadPriorityPlanner.decide(
            snapshot = snapshot(),
            inFlightCount = 0,
            candidate = task("book-16", DownloadPriorityLimits.MAX_PRIORITY, 2L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertFalse(low is DownloadPriorityDecision.Reject)
        assertFalse(high is DownloadPriorityDecision.Reject)
    }

    @Test
    fun admitReportCountsCurrentInFlightPlusOne() {
        val decision = DownloadPriorityPlanner.decide(
            snapshot = snapshot(inFlight = listOf(task("running", 40, 1L))),
            inFlightCount = 1,
            candidate = task("book-17", 50, 2L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        val admit = decision as DownloadPriorityDecision.Admit
        assertEquals(2, admit.inFlightCount)
        assertEquals(0, admit.queuedCount)
    }

    @Test
    fun duplicateMergeDoesNotDuplicateWaitingEntry() {
        val waiting = mutableListOf(task("book-18", 40, 1L))
        DownloadPriorityPlanner.decide(
            snapshot = snapshot(waiting = waiting),
            inFlightCount = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            candidate = task("book-18", 60, 2L),
            maxSlots = DownloadPriorityLimits.DEFAULT_MAX_SLOTS,
            maxQueued = DownloadPriorityLimits.DEFAULT_MAX_QUEUED,
        )
        assertEquals(1, waiting.size)
        assertEquals("book-18", waiting.first().taskId)
    }
}
