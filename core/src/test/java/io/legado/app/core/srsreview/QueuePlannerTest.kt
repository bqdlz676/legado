package io.legado.app.core.srsreview

import io.legado.app.core.srsreview.item.ReviewItem
import io.legado.app.core.srsreview.queue.QueueFallback
import io.legado.app.core.srsreview.queue.QueuePlanner
import io.legado.app.core.srsreview.queue.QueueQuota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 队列编排测试：覆盖只取到期、升序、newLimit 限制、limit 不限、
 * 新老卡拆分原序、三态文案与空输入兜底。
 */
class QueuePlannerTest {

    private val nowMs = 1_700_000_000_000L
    private val dayMs = 86_400_000L

    private fun item(id: String, dueAtMs: Long, interval: Int) =
        ReviewItem(id = id, term = "t", ease = 2.5f, intervalDays = interval, dueAtMs = dueAtMs, lapses = 0)

    // 队列只取到期卡：未到期卡不入队
    @Test
    fun `only due cards enter queue`() {
        val items = listOf(
            item("a", nowMs - dayMs, 5),
            item("b", nowMs + dayMs, 5)
        )
        val entries = QueuePlanner.plan(items, nowMs, 10, 5)
        assertEquals(1, entries.size)
        assertEquals("a", entries[0].item.id)
    }

    // 按 dueAtMs 升序：最逾期排最前
    @Test
    fun `queue sorted by dueAtMs ascending`() {
        val items = listOf(
            item("c", nowMs - 3 * dayMs, 5),
            item("a", nowMs - dayMs, 5),
            item("b", nowMs - 2 * dayMs, 5)
        )
        val entries = QueuePlanner.plan(items, nowMs, 10, 5)
        assertEquals("a", entries[0].item.id)
        assertEquals("b", entries[1].item.id)
        assertEquals("c", entries[2].item.id)
    }

    // newLimit 限制新增卡数量，老卡不受影响
    @Test
    fun `new cards limited by newLimit`() {
        val items = listOf(
            item("n1", nowMs, 0),
            item("n2", nowMs, 0),
            item("n3", nowMs, 0),
            item("o1", nowMs, 5)
        )
        val entries = QueuePlanner.plan(items, nowMs, 10, 2)
        assertEquals(3, entries.size)
        val newCount = entries.count { it.item.intervalDays == 0 }
        assertEquals(2, newCount)
    }

    // limit=0 视为不限
    @Test
    fun `limit zero means unlimited`() {
        val items = listOf(item("a", nowMs, 5), item("b", nowMs, 5), item("c", nowMs, 5))
        val entries = QueuePlanner.plan(items, nowMs, 0, 5)
        assertEquals(3, entries.size)
    }

    // limit 为负也视为不限
    @Test
    fun `negative limit means unlimited`() {
        val items = listOf(item("a", nowMs, 5), item("b", nowMs, 5))
        val entries = QueuePlanner.plan(items, nowMs, -1, 5)
        assertEquals(2, entries.size)
    }

    // 正 limit 截断总条数
    @Test
    fun `positive limit truncates queue`() {
        val items = (1..5).map { item("x$it", nowMs, 5) }
        val entries = QueuePlanner.plan(items, nowMs, 2, 5)
        assertEquals(2, entries.size)
    }

    // 逾期时长 = nowMs - dueAtMs
    @Test
    fun `overdueMs equals nowMs minus dueAtMs`() {
        val items = listOf(item("a", nowMs - 2 * dayMs, 5))
        val entries = QueuePlanner.plan(items, nowMs, 10, 5)
        assertEquals(2 * dayMs, entries[0].overdueMs)
    }

    // 配额拆分：老卡与新卡各自保持原序
    @Test
    fun `quota split keeps old and new ordered`() {
        val items = listOf(
            item("o1", nowMs, 5),
            item("n1", nowMs, 0),
            item("o2", nowMs, 5),
            item("n2", nowMs, 0)
        )
        val entries = QueuePlanner.plan(items, nowMs, 10, 5)
        val (oldCards, newCards) = QueueQuota.split(entries)
        assertEquals(2, oldCards.size)
        assertEquals(2, newCards.size)
        assertEquals("o1", oldCards[0].item.id)
        assertEquals("o2", oldCards[1].item.id)
        assertEquals("n1", newCards[0].item.id)
        assertEquals("n2", newCards[1].item.id)
    }

    // 兜底态：全库无卡
    @Test
    fun `fallback no cards state`() {
        assertEquals(QueueFallback.NO_CARDS, QueueFallback.reason(0, 0))
    }

    // 兜底态：有卡无到期
    @Test
    fun `fallback due empty state`() {
        assertEquals(QueueFallback.DUE_EMPTY, QueueFallback.reason(5, 0))
    }

    // 兜底态：队列非空
    @Test
    fun `fallback all done state`() {
        assertEquals(QueueFallback.ALL_DONE, QueueFallback.reason(5, 3))
    }

    // 空输入兜底：队列为空，不留空白态
    @Test
    fun `empty input yields empty queue`() {
        val entries = QueuePlanner.plan(emptyList(), nowMs, 10, 5)
        assertTrue(entries.isEmpty())
    }
}
