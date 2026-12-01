package io.legado.app.core.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PriorityTaskQueue] 优先级编排单测（纯 JVM，并发上限构造注入）。
 *
 * 断言回源生产件 KDoc：deadline 升序 → 权重降序 → id 升序、去重键覆盖、取消幂等、
 * 并发上限构造参数归一；每条标注改坏推演。
 */
class PriorityTaskQueueTest {

    private fun task(id: String, deadline: Long, weight: Int, dedupKey: String? = null) =
        QueueTask(id = id, dedupKey = dedupKey, deadline = deadline, weight = weight, payload = "p-$id")

    @Test
    fun `空队列调度出队与排队均为空`() {
        // 红点：空队列兜底造出任务条目，isEmpty 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val plan = queue.dispatch(emptyList(), activeCount = 0)
        assertTrue(plan.ready.isEmpty())
        assertTrue(plan.queued.isEmpty())
    }

    @Test
    fun `同截止时刻按权重降序排列`() {
        // 红点：权重排序方向写反（升序），id 顺序断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 3)
        val pending = listOf(
            task("a", deadline = 100L, weight = 1),
            task("b", deadline = 100L, weight = 5),
            task("c", deadline = 100L, weight = 3),
        )
        val plan = queue.dispatch(pending, activeCount = 0)
        assertEquals(listOf("b", "c", "a"), plan.ready.map { it.id })
    }

    @Test
    fun `截止时刻不同按 deadline 升序优先于权重`() {
        // 红点：排序只看权重不看 deadline，早截止的低权重任务被压后，顺序断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 3)
        val pending = listOf(
            task("a", deadline = 200L, weight = 9),
            task("b", deadline = 100L, weight = 1),
        )
        val plan = queue.dispatch(pending, activeCount = 0)
        assertEquals(listOf("b", "a"), plan.ready.map { it.id })
    }

    @Test
    fun `取消不存在的任务原样返回幂等`() {
        // 红点：取消未知 id 抛错或误删首条，列表断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val pending = listOf(task("a", 100L, 1))
        assertEquals(pending, queue.cancel(pending, "ghost"))
    }

    @Test
    fun `取消已知任务后剩余任务按优先级重排`() {
        // 红点：取消只标记不移除、或取消后未重排，ready 顺序 / 数量断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 3)
        val pending = listOf(
            task("a", deadline = 100L, weight = 3),
            task("b", deadline = 100L, weight = 2),
            task("c", deadline = 200L, weight = 9),
        )
        val next = queue.cancel(pending, "a")
        val plan = queue.dispatch(next, activeCount = 0)
        assertEquals(listOf("b", "c"), plan.ready.map { it.id })
    }

    @Test
    fun `去重键命中旧任务被新任务整体替换`() {
        // 红点：去重键未覆盖、新旧两条堆叠，size / id 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val pending = queue.enqueue(emptyList(), task("a", 100L, 1, dedupKey = "k1"))
        val next = queue.enqueue(pending, task("b", 120L, 2, dedupKey = "k1"))
        assertEquals(1, next.size)
        assertEquals("b", next.first().id)
    }

    @Test
    fun `同 id 重复入队替换旧条目`() {
        // 红点：同 id 未按 id 替换，两条同 id 堆叠，size 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val pending = queue.enqueue(emptyList(), task("a", 100L, 1))
        val next = queue.enqueue(pending, task("a", 120L, 2))
        assertEquals(1, next.size)
        assertEquals(120L, next.first().deadline)
    }

    @Test
    fun `并发上限压满后其余任务进入排队槽`() {
        // 红点：限流额度算错（未扣在跑数 / 上限写死），ready 数量与 queued 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val pending = listOf(
            task("a", 100L, 3),
            task("b", 100L, 2),
            task("c", 100L, 1),
        )
        val plan = queue.dispatch(pending, activeCount = 0)
        assertEquals(2, plan.ready.size)
        assertEquals(1, plan.queued.size)
        assertEquals(listOf("a", "b"), plan.ready.map { it.id })
        assertEquals(listOf("c"), plan.queued.map { it.id })
    }

    @Test
    fun `在跑数已占满额度本批 ready 为空`() {
        // 红点：activeCount 未扣额度，满在跑仍放行新任务，ready 空断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val pending = listOf(task("a", 100L, 3), task("b", 100L, 2))
        val plan = queue.dispatch(pending, activeCount = 2)
        assertTrue(plan.ready.isEmpty())
        assertEquals(2, plan.queued.size)
    }

    @Test
    fun `边界一构造上限非正兜底为一`() {
        // 红点：上限 ≤0 未兜底成 0 并发，dispatch 全部压住，ready 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 0)
        val pending = listOf(task("a", 100L, 1), task("b", 100L, 1))
        val plan = queue.dispatch(pending, activeCount = 0)
        assertEquals(1, plan.ready.size)
        assertEquals(1, plan.queued.size)
    }

    @Test
    fun `边界二同截止同权重按 id 升序兜底`() {
        // 反例必失败用例：若排序缺 id 兜底，同刻同权重顺序不稳定，本用例红。
        val queue = PriorityTaskQueue(maxConcurrency = 3)
        val pending = listOf(task("b", 100L, 1), task("a", 100L, 1))
        val plan = queue.dispatch(pending, activeCount = 0)
        assertEquals(listOf("a", "b"), plan.ready.map { it.id })
    }

    @Test
    fun `边界三在跑数超过上限按上限夹取`() {
        // 红点：activeCount 超上限未夹取导致负额度，ready 空 / activeCount 断言会红。
        val queue = PriorityTaskQueue(maxConcurrency = 2)
        val plan = queue.dispatch(listOf(task("a", 100L, 1)), activeCount = 9)
        assertEquals(2, plan.activeCount)
        assertTrue(plan.ready.isEmpty())
    }
}
