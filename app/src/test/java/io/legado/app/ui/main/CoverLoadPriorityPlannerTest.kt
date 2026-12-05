package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CoverLoadPriorityPlanner] 与 [CoverLoadPriorityState] 纯状态机单测。
 *
 * 覆盖：可见区优先于区外、可见区高失败仍先于区外零失败、同档失败少者先、同权按入队序稳定
 * 决胜（入参逆序）、容量淘汰与淘汰清单次序、容量零 / 负值拒绝、失败次数为负拒绝、窗口负端点 /
 * 越末位 / 倒置拒绝、重复 id 拒绝、已淘汰回潮拒绝、空白 id 拒绝、空表空序列、全区外按失败与
 * 入队序排、重复规划幂等、淘汰项不回流队列、淘汰集合只挡回潮条目。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class CoverLoadPriorityPlannerTest {

    private fun item(
        id: String,
        index: Int,
        seq: Int,
        failures: Int = 0,
    ) = CoverLoadItem(id = id, tableIndex = index, enqueueSeq = seq, failureCount = failures)

    private fun window(first: Int, last: Int) = CoverLoadVisibleWindow(first, last)

    private fun schedule(
        items: List<CoverLoadItem>,
        win: CoverLoadVisibleWindow = window(0, 3),
        capacity: Int = CoverLoadPriorityLimits.DEFAULT_CAPACITY,
        evicted: Set<String> = emptySet(),
    ): CoverLoadPriorityState.Scheduled = CoverLoadPriorityPlanner.plan(
        items = items,
        window = win,
        capacity = capacity,
        previouslyEvicted = evicted,
    ) as CoverLoadPriorityState.Scheduled

    private fun reject(
        items: List<CoverLoadItem>,
        win: CoverLoadVisibleWindow = window(0, 3),
        capacity: Int = CoverLoadPriorityLimits.DEFAULT_CAPACITY,
        evicted: Set<String> = emptySet(),
    ): CoverLoadPriorityState.Rejected = CoverLoadPriorityPlanner.plan(
        items = items,
        window = win,
        capacity = capacity,
        previouslyEvicted = evicted,
    ) as CoverLoadPriorityState.Rejected

    @Test
    fun `可见区条目先于区外条目出队`() {
        val outside = item("outside", index = 3, seq = 1)
        val visible = item("visible", index = 1, seq = 2)
        val result = schedule(listOf(outside, visible), window(0, 2))
        assertEquals(listOf("visible", "outside"), result.queue.map { it.id })
        assertTrue(result.evicted.isEmpty())
    }

    @Test
    fun `可见区多次失败仍先于区外零失败`() {
        val visible = item("vis-bad", index = 0, seq = 1, failures = 5)
        val outside = item("out-clean", index = 3, seq = 2)
        val result = schedule(listOf(visible, outside), window(0, 2))
        assertEquals(listOf("vis-bad", "out-clean"), result.queue.map { it.id })
    }

    @Test
    fun `同档内失败次数少者先出队`() {
        val clean = item("clean", index = 0, seq = 2)
        val flakyItem = item("flaky", index = 1, seq = 1, failures = 2)
        val result = schedule(listOf(flakyItem, clean), window(0, 1))
        assertEquals(listOf("clean", "flaky"), result.queue.map { it.id })
    }

    @Test
    fun `同权重按入队序升序决胜 入参逆序不影响确定序`() {
        val late = item("late", index = 0, seq = 5)
        val early = item("early", index = 1, seq = 1)
        val result = schedule(listOf(late, early), window(0, 1))
        assertEquals(listOf("early", "late"), result.queue.map { it.id })
    }

    @Test
    fun `容量上限内取前序 超出部分进淘汰清单`() {
        val items = (0 until 4).map { item("it$it", index = it, seq = it) }
        val result = schedule(items, window(0, 3), capacity = 2)
        assertEquals(listOf("it0", "it1"), result.queue.map { it.id })
        assertEquals(listOf("it2", "it3"), result.evicted.map { it.id })
    }

    @Test
    fun `淘汰清单次序跟随排序确定序`() {
        val failOne = item("f1", index = 0, seq = 1, failures = 1)
        val clean = item("clean", index = 1, seq = 2)
        val failTwo = item("f2", index = 2, seq = 3, failures = 2)
        val result = schedule(listOf(failOne, clean, failTwo), window(0, 2), capacity = 1)
        assertEquals(listOf("clean"), result.queue.map { it.id })
        assertEquals(listOf("f1", "f2"), result.evicted.map { it.id })
    }

    @Test
    fun `淘汰条目不回流进存活队列`() {
        val items = (0 until 3).map { item("it$it", index = it, seq = it) }
        val result = schedule(items, window(0, 2), capacity = 1)
        assertFalse(result.queue.any { it.id in result.evicted.map { e -> e.id } })
        assertEquals(1, result.queue.size)
        assertEquals(2, result.evicted.size)
    }

    @Test
    fun `容量为零整批拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1))
        val result = reject(items, capacity = 0)
        assertEquals(CoverLoadRejectReason.NON_POSITIVE_CAPACITY, result.reason)
        assertTrue(result.queue.isEmpty())
        assertTrue(result.evicted.isEmpty())
    }

    @Test
    fun `容量为负整批拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1))
        val result = reject(items, capacity = -3)
        assertEquals(CoverLoadRejectReason.NON_POSITIVE_CAPACITY, result.reason)
    }

    @Test
    fun `失败次数为负整批拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1, failures = -1))
        val result = reject(items, window(0, 0))
        assertEquals(CoverLoadRejectReason.NEGATIVE_FAILURE_COUNT, result.reason)
        assertEquals(listOf("a"), result.rejectedItemIds)
    }

    @Test
    fun `窗口首端点为负越界拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1))
        val result = reject(items, window(-1, 0))
        assertEquals(CoverLoadRejectReason.VISIBLE_WINDOW_OUT_OF_BOUNDS, result.reason)
    }

    @Test
    fun `窗口末位超出条目表拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1))
        val result = reject(items, window(0, 1))
        assertEquals(CoverLoadRejectReason.VISIBLE_WINDOW_OUT_OF_BOUNDS, result.reason)
    }

    @Test
    fun `窗口起点大于终点拒绝`() {
        val items = listOf(item("a", index = 0, seq = 1), item("b", index = 1, seq = 2))
        val result = reject(items, window(2, 1))
        assertEquals(CoverLoadRejectReason.VISIBLE_WINDOW_OUT_OF_BOUNDS, result.reason)
    }

    @Test
    fun `重复条目 id 拒绝二次占位`() {
        val items = listOf(
            item("dup", index = 0, seq = 1),
            item("dup", index = 1, seq = 2),
        )
        val result = reject(items, window(0, 1))
        assertEquals(CoverLoadRejectReason.DUPLICATE_ITEM_ID, result.reason)
        assertEquals(listOf("dup"), result.rejectedItemIds)
    }

    @Test
    fun `已淘汰条目再请求拒绝回潮`() {
        val items = listOf(item("old", index = 0, seq = 1), item("new", index = 1, seq = 2))
        val result = reject(items, window(0, 1), evicted = setOf("old"))
        assertEquals(CoverLoadRejectReason.EVICTED_RE_REQUESTED, result.reason)
        assertEquals(listOf("old"), result.rejectedItemIds)
    }

    @Test
    fun `淘汰集合只挡回潮条目 其余条目照常排程`() {
        val items = listOf(item("keep", index = 0, seq = 1))
        val result = schedule(items, window(0, 0), evicted = setOf("gone"))
        assertEquals(listOf("keep"), result.queue.map { it.id })
    }

    @Test
    fun `空白条目 id 拒绝`() {
        val items = listOf(item("   ", index = 0, seq = 1))
        val result = reject(items, window(0, 0))
        assertEquals(CoverLoadRejectReason.BLANK_ITEM_ID, result.reason)
    }

    @Test
    fun `空条目表出确定序空序列`() {
        val result = schedule(emptyList(), window(0, -1))
        assertTrue(result.queue.isEmpty())
        assertTrue(result.evicted.isEmpty())
        assertEquals(CoverLoadPriorityLimits.DEFAULT_CAPACITY, result.capacity)
    }

    @Test
    fun `全在区外时按失败次数再按入队序排`() {
        val items = listOf(
            item("late-bad", index = 5, seq = 2, failures = 1),
            item("early-clean", index = 4, seq = 1),
            item("late-clean", index = 6, seq = 3),
        )
        val result = schedule(items, window(0, 2))
        assertEquals(
            listOf("early-clean", "late-clean", "late-bad"),
            result.queue.map { it.id },
        )
    }

    @Test
    fun `混合批次完整出队序列逐键决胜`() {
        val items = listOf(
            item("out2", index = 5, seq = 6),
            item("vis2", index = 1, seq = 4, failures = 1),
            item("vis1", index = 0, seq = 2),
            item("out1", index = 4, seq = 1),
            item("vis3", index = 2, seq = 5, failures = 1),
        )
        val result = schedule(items, window(0, 2))
        assertEquals(
            listOf("vis1", "vis2", "vis3", "out1", "out2"),
            result.queue.map { it.id },
        )
    }

    @Test
    fun `同输入重复规划结果逐项一致`() {
        val items = listOf(
            item("a", index = 0, seq = 2),
            item("b", index = 3, seq = 1),
            item("c", index = 1, seq = 3, failures = 1),
        )
        val first = schedule(items, window(0, 2), capacity = 2)
        val second = schedule(items, window(0, 2), capacity = 2)
        assertEquals(first.queue.map { it.id }, second.queue.map { it.id })
        assertEquals(first.evicted.map { it.id }, second.evicted.map { it.id })
    }

    @Test
    fun `默认容量回源集中常量`() {
        val items = (0 until CoverLoadPriorityLimits.DEFAULT_CAPACITY + 2)
            .map { item("it$it", index = it, seq = it) }
        val result = schedule(items, window(0, items.size - 1))
        assertEquals(CoverLoadPriorityLimits.DEFAULT_CAPACITY, result.queue.size)
        assertEquals(2, result.evicted.size)
    }
}
