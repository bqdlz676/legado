package io.legado.app.core.text.layout.prefetch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预取调度内核单测：键合法性、稳定串、优先级因子、预算截断、取消裁决、淘汰次序逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class PrefetchKernelTest {

    private val current = PrefetchKey(0, 1)

    /** ① 章序号或页序号任一为负即非法；双非负为合法。 */
    @Test
    fun `negative either ordinal marks invalid`() {
        assertTrue(PrefetchKey(-1, 0).invalid)
        assertTrue(PrefetchKey(0, -1).invalid)
        assertTrue(PrefetchKey(-3, -2).invalid)
        assertFalse(PrefetchKey(0, 0).invalid)
    }

    /** ② 稳定串形如 "c:p"，章页各取序号原文。 */
    @Test
    fun `stableString renders chapter colon page`() {
        assertEquals("3:7", PrefetchKey(3, 7).stableString())
        assertEquals("0:0", PrefetchKey(0, 0).stableString())
    }

    /** ③ 距离越近优先级越高：同章同方向静止，近页分高于远页。 */
    @Test
    fun `closer key scores higher`() {
        val near = Priority.priority(PrefetchKey(0, 2), current, Direction.NONE, 0.0)
        val far = Priority.priority(PrefetchKey(0, 4), current, Direction.NONE, 0.0)
        assertTrue(near.score > far.score)
    }

    /** ④ 同章加成生效：同章页在距离基线之上额外加分，高于纯距离基线。 */
    @Test
    fun `same chapter adds bonus`() {
        val sameChapter = Priority.priority(PrefetchKey(0, 3), current, Direction.NONE, 0.0)
        val crossChapter = Priority.priority(PrefetchKey(1, 1), current, Direction.NONE, 0.0)

        assertTrue(sameChapter.score > crossChapter.score)
        // 距离 2 的纯邻近基线为 1/(1+2)；同章加成后应明显高于该基线。
        assertTrue(sameChapter.score > 1.0 / (1.0 + 2.0))
    }

    /** ⑤ 方向一致加成生效：正向滑动时去向页分高于回向页，两者距离与同章条件相同。 */
    @Test
    fun `aligned direction adds bonus`() {
        val ahead = Priority.priority(PrefetchKey(0, 2), current, Direction.FORWARD, 0.0)
        val behind = Priority.priority(PrefetchKey(0, 0), current, Direction.FORWARD, 0.0)
        assertTrue(ahead.score > behind.score)
    }

    /** ⑥ 负速度钳为 0 并标 clamped；钳后评分与零速度一致。 */
    @Test
    fun `negative speed clamps to zero and marks clamped`() {
        val clamped = Priority.priority(PrefetchKey(0, 2), current, Direction.NONE, -5.0)
        val zero = Priority.priority(PrefetchKey(0, 2), current, Direction.NONE, 0.0)
        assertTrue(clamped.clamped)
        assertEquals(zero.score, clamped.score, 1e-9)
    }

    /** ⑦ 按优先级降序取前 N：入选条数等于上限，首位为最高分。 */
    @Test
    fun `plan takes top N by priority`() {
        val candidates = listOf(
            PrefetchKey(0, 4),
            PrefetchKey(0, 2),
            PrefetchKey(0, 3),
        )
        val priorities = candidates.associateWith {
            Priority.priority(it, current, Direction.NONE, 0.0)
        }

        val result = BudgetPlan.plan(
            candidates = candidates,
            priorities = priorities,
            maxPages = 2,
            maxBytes = 10_000,
            pageBytes = 100,
        )

        assertEquals(2, result.selected.size)
        assertEquals(PrefetchKey(0, 2), result.selected.first())
        assertFalse(result.byteCapped)
        assertTrue(result.pageCapped)
    }

    /** ⑧ 字节预算先耗尽：按字节截断并标 byteCapped，条数闸未触到。 */
    @Test
    fun `byte budget exhausts first marks byteCapped`() {
        val candidates = listOf(PrefetchKey(0, 2), PrefetchKey(0, 3), PrefetchKey(0, 4))
        val priorities = candidates.associateWith {
            Priority.priority(it, current, Direction.NONE, 0.0)
        }

        val result = BudgetPlan.plan(
            candidates = candidates,
            priorities = priorities,
            maxPages = 100,
            maxBytes = 250,
            pageBytes = 100,
        )

        assertEquals(2, result.selected.size)
        assertEquals(200L, result.selectedBytes)
        assertTrue(result.byteCapped)
        assertFalse(result.pageCapped)
    }

    /** ⑨ maxPages ≤0 判 invalid 返空；maxBytes ≤0 同样判 invalid。 */
    @Test
    fun `non positive budget returns invalid empty`() {
        val candidates = listOf(PrefetchKey(0, 2))
        val priorities = mapOf(PrefetchKey(0, 2) to PriorityScore(1.0, false))

        val byPages = BudgetPlan.plan(candidates, priorities, maxPages = 0, maxBytes = 10_000, pageBytes = 100)
        assertTrue(byPages.invalid)
        assertTrue(byPages.selected.isEmpty())

        val byBytes = BudgetPlan.plan(candidates, priorities, maxPages = 10, maxBytes = 0, pageBytes = 100)
        assertTrue(byBytes.invalid)
        assertTrue(byBytes.selected.isEmpty())
    }

    /** ⑩ 未开始且不在保留集合的任务被取消；已开始任务保留并计 startedKept。 */
    @Test
    fun `cancel queued but keep started and retained`() {
        val a = PrefetchKey(0, 0)
        val b = PrefetchKey(0, 1)
        val c = PrefetchKey(0, 2)
        val started = setOf(PrefetchKey(1, 0))

        val result = CancelQueue.cancel(
            queued = listOf(a, b, c),
            started = started,
            keepKeys = setOf(b),
        )

        assertEquals(listOf(a, c), result.cancelled)
        assertEquals(1, result.startedKept)
    }

    /** ⑩补 保留集合为空：全部未开始任务均可取消。 */
    @Test
    fun `empty keep set cancels all queued`() {
        val a = PrefetchKey(0, 0)
        val b = PrefetchKey(0, 1)
        val result = CancelQueue.cancel(queued = listOf(a, b), started = emptySet(), keepKeys = emptySet())
        assertEquals(listOf(a, b), result.cancelled)
        assertEquals(0, result.startedKept)
    }

    /** ⑪ 淘汰次序按距离降序；当前页与钉住项不进入淘汰清单。 */
    @Test
    fun `evict order desc distance and protects current and pinned`() {
        val near = PrefetchKey(0, 2)
        val far = PrefetchKey(0, 5)
        val pinned = PrefetchKey(2, 0)

        val result = EvictOrder.evictOrder(
            cached = listOf(current, near, far, pinned),
            currentKey = current,
            pinned = setOf(pinned),
        )

        assertEquals(listOf(far, near), result.evictOrder)
        assertTrue(result.pinnedKept.contains(current))
        assertTrue(result.pinnedKept.contains(pinned))
        assertFalse(result.evictOrder.contains(current))
        assertFalse(result.evictOrder.contains(pinned))
    }

    /** ⑪补 缓存为空标 empty，淘汰清单与保护清单均为空。 */
    @Test
    fun `empty cache marks empty`() {
        val result = EvictOrder.evictOrder(cached = emptyList(), currentKey = current, pinned = emptySet())
        assertTrue(result.empty)
        assertTrue(result.evictOrder.isEmpty())
        assertTrue(result.pinnedKept.isEmpty())
    }
}
