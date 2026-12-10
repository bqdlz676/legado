package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放队列状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：中间项下一集 / 上一集、首项上一集不循环、末项下一集不循环、列表循环末项绕回 0、
 * 列表循环首项上一集绕回末项、单集循环推进原位、单集队列上下集边界、空队列拒绝、下标越界拒绝、
 * 重复 id 拒绝、两项队列来回切换、同输入幂等、绕回态回报原下标、大队列抽样、循环模式切换后行为。
 * 断言全部针对真实裁决结果，不写恒真断言。
 */
class PlayQueueMachineTest {

    private val machine = PlayQueueMachine

    private fun episodes(vararg ids: String): List<QueueEpisode> =
        ids.mapIndexed { i, id -> QueueEpisode(id = id, index = i, title = "第${i + 1}集") }

    @Test
    fun `nextFromMiddle_advancesToNext`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.next(queue, 1, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 2, originalIndex = 1), result)
    }

    @Test
    fun `previousFromMiddle_advancesToPrevious`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.previous(queue, 1, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 0, originalIndex = 1), result)
    }

    @Test
    fun `firstPrevious_noLoop_atBoundaryZero`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.previous(queue, 0, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.AtBoundary(boundaryIndex = 0), result)
    }

    @Test
    fun `lastNext_noLoop_atBoundaryLast`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.next(queue, 2, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.AtBoundary(boundaryIndex = 2), result)
    }

    @Test
    fun `lastNext_listLoop_wrapsToZero`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.next(queue, 2, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 0, originalIndex = 2), result)
    }

    @Test
    fun `firstPrevious_listLoop_wrapsToLast`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.previous(queue, 0, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 2, originalIndex = 0), result)
    }

    @Test
    fun `singleLoopNext_staysInPlace`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.next(queue, 1, LoopMode.SINGLE_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 1, originalIndex = 1), result)
    }

    @Test
    fun `singleLoopPrevious_staysInPlace`() {
        val queue = episodes("e1", "e2", "e3")
        val result = machine.previous(queue, 2, LoopMode.SINGLE_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 2, originalIndex = 2), result)
    }

    @Test
    fun `singleItemQueue_next_isAtBoundary`() {
        val queue = episodes("only")
        val result = machine.next(queue, 0, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.AtBoundary(boundaryIndex = 0), result)
    }

    @Test
    fun `singleItemQueue_previous_isAtBoundary`() {
        val queue = episodes("only")
        val result = machine.previous(queue, 0, LoopMode.SINGLE_LOOP)
        assertEquals(PlayQueueState.AtBoundary(boundaryIndex = 0), result)
    }

    @Test
    fun `emptyQueue_next_rejectedEmpty`() {
        val result = machine.next(emptyList(), 0, LoopMode.NO_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertEquals(QueueRejectReason.EmptyQueue, (result as PlayQueueState.Rejected).reason)
    }

    @Test
    fun `emptyQueue_previous_rejectedEmpty`() {
        val result = machine.previous(emptyList(), 0, LoopMode.LIST_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertEquals(QueueRejectReason.EmptyQueue, (result as PlayQueueState.Rejected).reason)
    }

    @Test
    fun `indexOutOfBounds_rejectedWithIndexAndSize`() {
        val queue = episodes("e1", "e2")
        val result = machine.next(queue, 5, LoopMode.NO_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertEquals(
            QueueRejectReason.IndexOutOfBounds(index = 5, size = 2),
            (result as PlayQueueState.Rejected).reason,
        )
    }

    @Test
    fun `negativeIndex_rejectedOutOfBounds`() {
        val queue = episodes("e1", "e2")
        val result = machine.previous(queue, -1, LoopMode.NO_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertEquals(
            QueueRejectReason.IndexOutOfBounds(index = -1, size = 2),
            (result as PlayQueueState.Rejected).reason,
        )
    }

    @Test
    fun `duplicateId_rejectedWithId`() {
        val queue = episodes("e1", "e2", "e1")
        val result = machine.next(queue, 1, LoopMode.NO_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertEquals(
            QueueRejectReason.DuplicateEpisodeId(duplicateId = "e1"),
            (result as PlayQueueState.Rejected).reason,
        )
    }

    @Test
    fun `twoItemQueue_toggleBackAndForth`() {
        val queue = episodes("a", "b")
        val first = machine.next(queue, 0, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 1, originalIndex = 0), first)
        val back = machine.previous(queue, 1, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 0, originalIndex = 1), back)
    }

    @Test
    fun `sameInput_isIdempotent`() {
        val queue = episodes("e1", "e2", "e3", "e4")
        val first = machine.next(queue, 1, LoopMode.LIST_LOOP)
        val second = machine.next(queue, 1, LoopMode.LIST_LOOP)
        assertEquals(first, second)
    }

    @Test
    fun `wrappedState_reportsOriginalIndex`() {
        val queue = episodes("e1", "e2", "e3", "e4")
        val wrapNext = machine.next(queue, 3, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 0, originalIndex = 3), wrapNext)
        val wrapPrevious = machine.previous(queue, 0, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 3, originalIndex = 0), wrapPrevious)
    }

    @Test
    fun `largeQueue_sampleAdvanceAndWrap`() {
        val queue = episodes(*Array(30) { "ep$it" })
        val middle = machine.next(queue, 14, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 15, originalIndex = 14), middle)
        val tailWrap = machine.next(queue, 29, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 0, originalIndex = 29), tailWrap)
        val headWrap = machine.previous(queue, 0, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 29, originalIndex = 0), headWrap)
    }

    @Test
    fun `switchingLoopMode_changesBoundaryBehavior`() {
        val queue = episodes("e1", "e2", "e3")
        val noLoop = machine.next(queue, 2, LoopMode.NO_LOOP)
        assertEquals(PlayQueueState.AtBoundary(boundaryIndex = 2), noLoop)
        val listLoop = machine.next(queue, 2, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Wrapped(newIndex = 0, originalIndex = 2), listLoop)
        val singleLoop = machine.next(queue, 2, LoopMode.SINGLE_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 2, originalIndex = 2), singleLoop)
    }

    @Test
    fun `listLoopMiddleNext_doesNotWrap`() {
        val queue = episodes("e1", "e2", "e3", "e4")
        val result = machine.next(queue, 1, LoopMode.LIST_LOOP)
        assertEquals(PlayQueueState.Advanced(newIndex = 2, originalIndex = 1), result)
    }

    @Test
    fun `rejectedReason_doesNotCarryNewIndex`() {
        val queue = episodes("e1", "e2")
        val result = machine.next(queue, 9, LoopMode.NO_LOOP)
        assertTrue(result is PlayQueueState.Rejected)
        assertTrue((result as PlayQueueState.Rejected).reason is QueueRejectReason.IndexOutOfBounds)
    }
}
