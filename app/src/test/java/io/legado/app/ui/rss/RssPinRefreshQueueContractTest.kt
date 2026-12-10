package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · RSS 刷新并发排队决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：既有 [RefreshQueueSchedulerTest] 已覆盖名额内直启、
 * 名额满入队、完成补位、在途 / 在队重复拒绝、优先级与 FIFO、队列满回报、空白源、零 / 负阈值、
 * 幂等、未知完成吸收、拒绝态吸收主路径，本件补钉双非法阈值先后序、reduce 路径阈值闸、完成后
 * 空队列留台账、队列满任务优先级原样保留、满态重复拒绝与容量边界；阈值沿用既有实现，不新增口径。
 * 断言逐条回源 RefreshQueueScheduler.kt / RefreshQueueState.kt 行号。
 */
class RssPinRefreshQueueContractTest {

    private fun task(id: String, tier: RefreshPriorityTier = RefreshPriorityTier.NORMAL) =
        RefreshTask(id, tier)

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

    // ---------- 正常路径基线 ----------

    @Test
    fun `free slot dispatches task directly baseline`() {
        // 被 pin：RefreshQueueScheduler.kt:122-131 在途数小于并发上限直接出队启动
        val after = enqueue(RefreshQueueScheduler.create(), "a")

        val dispatched = after as RefreshQueueState.Dispatched
        assertEquals("a", dispatched.startedSourceId)
        assertEquals(1, dispatched.inFlightCount)
        assertEquals(0, dispatched.queuedCount)
    }

    // ---------- 阈值守卫：先后序与 reduce 路径 ----------

    @Test
    fun `both limits non positive concurrency reason wins precedence`() {
        // 被 pin：RefreshQueueScheduler.kt:73-80 并发上限闸先于 :81-88 队列上限闸；双非法落并发拒绝码
        val state = RefreshQueueScheduler.create(maxConcurrent = 0, maxQueued = 0)

        val rejected = state as RefreshQueueState.Rejected
        assertEquals(RefreshRejectReason.NON_POSITIVE_CONCURRENCY_LIMIT, rejected.reason)
        assertTrue(rejected.inFlight.isEmpty())
        assertTrue(rejected.waiting.isEmpty())
    }

    @Test
    fun `reduce rejects invalid limits on a valid queued state`() {
        // 被 pin：RefreshQueueScheduler.kt:58 reduce 路径同样先走 validateLimits，不沿用既有台账结论
        val valid = enqueue(RefreshQueueScheduler.create(), "a")

        val rejected = RefreshQueueScheduler.reduce(
            valid,
            RefreshQueueEvent.Enqueue(task("b")),
            maxConcurrent = -1,
            maxQueued = 20,
        ) as RefreshQueueState.Rejected

        assertEquals(RefreshRejectReason.NON_POSITIVE_CONCURRENCY_LIMIT, rejected.reason)
    }

    // ---------- 默认台账与阈值常量 ----------

    @Test
    fun `create defaults to empty ledger and frozen limits`() {
        // 被 pin：RefreshQueueScheduler.kt:32-37 空台账零在途零等待；RefreshQueueState.kt:32/:43 默认并发 3 / 队列 20
        val state = RefreshQueueScheduler.create() as RefreshQueueState.Queued

        assertEquals(0, state.queuedCount)
        assertEquals(0, state.inFlightCount)
        assertTrue(state.inFlight.isEmpty())
        assertTrue(state.waiting.isEmpty())
        assertEquals(3, RefreshQueueLimits.DEFAULT_MAX_CONCURRENT)
        assertEquals(20, RefreshQueueLimits.DEFAULT_MAX_QUEUED)
    }

    // ---------- 完成补位：空队列留台账 ----------

    @Test
    fun `completion with empty waiting leaves remaining in flight as queued ledger`() {
        // 被 pin：RefreshQueueScheduler.kt:166-173 释放名额后队列空，留在空闲台账并带出剩余在途
        var state = RefreshQueueScheduler.create(maxConcurrent = 2)
        state = enqueue(state, "a", conc = 2)
        state = enqueue(state, "b", conc = 2)

        val after = complete(state, "a", conc = 2)

        val queued = after as RefreshQueueState.Queued
        assertEquals(1, queued.inFlightCount)
        assertEquals(0, queued.queuedCount)
        assertEquals(listOf("b"), queued.inFlight)
        assertTrue(queued.waiting.isEmpty())
    }

    // ---------- 队列满：原值保留与满态重复拒绝 ----------

    @Test
    fun `queue full keeps rejected source priority and waiting unchanged`() {
        // 被 pin：RefreshQueueScheduler.kt:133-142 等待队列达上限回报未入队源；:141-148 既有等待台账原样带出
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 1)
        state = enqueue(state, "a", conc = 1, queue = 1)
        state = enqueue(state, "b", conc = 1, queue = 1)

        val blocked = enqueue(state, "c", RefreshPriorityTier.LOW, conc = 1, queue = 1)

        val full = blocked as RefreshQueueState.QueueFull
        assertEquals(1, full.queueLimit)
        assertEquals("c", full.rejectedSource.sourceId)
        assertEquals(RefreshPriorityTier.LOW, full.rejectedSource.priority)
        assertEquals(listOf("b"), full.waiting.map { it.sourceId })
    }

    @Test
    fun `duplicate of queued source rejected from queue full state`() {
        // 被 pin：RefreshQueueScheduler.kt:113-120 在途 / 在队重复拒绝；:209 QueueFull 台账经 snapshotOf 原样带出
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 1)
        state = enqueue(state, "a", conc = 1, queue = 1)
        state = enqueue(state, "b", conc = 1, queue = 1)
        val blocked = enqueue(state, "c", conc = 1, queue = 1)

        val again = enqueue(blocked, "b", conc = 1, queue = 1)

        val rejected = again as RefreshQueueState.Rejected
        assertEquals(RefreshRejectReason.DUPLICATE_SOURCE_ID, rejected.reason)
        assertEquals(listOf("b"), rejected.waiting.map { it.sourceId })
    }

    @Test
    fun `capacity boundary enqueues at limit minus one and rejects at limit`() {
        // 被 pin：RefreshQueueScheduler.kt:133 waiting.size >= maxQueued 判满；:144 未满按优先级插入等待
        var state = RefreshQueueScheduler.create(maxConcurrent = 1, maxQueued = 1)
        state = enqueue(state, "a", conc = 1, queue = 1)
        state = enqueue(state, "b", conc = 1, queue = 1)

        val atLimit = state as RefreshQueueState.Queued
        assertEquals(1, atLimit.queuedCount)

        val blocked = enqueue(state, "c", conc = 1, queue = 1)
        val full = blocked as RefreshQueueState.QueueFull
        assertEquals(1, full.queuedCount)
        assertEquals("c", full.rejectedSource.sourceId)
    }

    // ---------- 确定序与档位秩表 ----------

    @Test
    fun `same sequence twice yields identical state determinism`() {
        // 被 pin：RefreshQueueScheduler.kt:15-16 同一输入两次调用逐项一致，不依赖 Set / Map hash 序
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
    fun `priority tier rank table pins frozen order`() {
        // 被 pin：RefreshQueueState.kt:58/:61/:64 HIGH rank 0、NORMAL rank 1、LOW rank 2，沿用既有实现，不新增口径
        assertEquals(
            listOf(RefreshPriorityTier.HIGH, RefreshPriorityTier.NORMAL, RefreshPriorityTier.LOW),
            RefreshPriorityTier.entries.toList(),
        )
        assertEquals(0, RefreshPriorityTier.HIGH.rank)
        assertEquals(1, RefreshPriorityTier.NORMAL.rank)
        assertEquals(2, RefreshPriorityTier.LOW.rank)
    }
}
