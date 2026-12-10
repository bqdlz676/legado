package io.legado.app.core.a2.heap2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * heap2 三件（BinaryHeap2 / Model / HeapStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：小顶堆键小先出；同键按入堆次序保序；批量建堆 O(n)；
 * 空堆弹出 / 查看标 INVALID；超容量建堆标 CLAMPED；空白占位标 ASSUMED。
 */
class Heap2Test {

    /** 正例：入堆 5、3、4，堆顶为键 3。 */
    @Test
    fun pushPeekMin() {
        val heap = BinaryHeap2()
        heap.push(5, "五")
        heap.push(3, "三")
        heap.push(4, "四")
        assertEquals(3, heap.peek()?.key)
        assertEquals("三", heap.peek()?.value)
    }

    /** 正例：逐条弹出按键升序 1、2、3。 */
    @Test
    fun popAscending() {
        val heap = BinaryHeap2()
        heap.push(3, "c")
        heap.push(1, "a")
        heap.push(2, "b")
        assertEquals(listOf(1, 2, 3), generateSequence { heap.pop() }.map { it.key }.toList())
        assertTrue(heap.isEmpty)
    }

    /** 保序：同键三条按入堆先后 a、b、c 弹出，不被堆序打乱。 */
    @Test
    fun sameKeyStableOrder() {
        val heap = BinaryHeap2()
        heap.push(2, "a")
        heap.push(2, "b")
        heap.push(2, "c")
        assertEquals(listOf("a", "b", "c"), generateSequence { heap.pop() }.map { it.value }.toList())
    }

    /** 上浮：逆序入堆 9、8、7、6、1，上浮后堆顶为 1。 */
    @Test
    fun siftUpRestoresHeap() {
        val heap = BinaryHeap2()
        listOf(9, 8, 7, 6, 1).forEach { heap.push(it, it.toString()) }
        assertEquals(1, heap.peek()?.key)
    }

    /** 下沉：入堆 3、1、2，弹出 1 后末条目补根下沉，堆顶为 2。 */
    @Test
    fun siftDownAfterPop() {
        val heap = BinaryHeap2()
        heap.push(3, "c")
        heap.push(1, "a")
        heap.push(2, "b")
        assertEquals(1, heap.pop()?.key)
        assertEquals(2, heap.peek()?.key)
    }

    /** 非法：空堆查看返回 null，标 INVALID。 */
    @Test
    fun emptyPeekInvalid() {
        val heap = BinaryHeap2()
        assertNull(heap.peek())
        assertEquals(HeapMark2.INVALID, heap.lastMark)
    }

    /** 非法：空堆弹出返回 null，标 INVALID。 */
    @Test
    fun emptyPopInvalid() {
        val heap = BinaryHeap2()
        assertNull(heap.pop())
        assertEquals(HeapMark2.INVALID, heap.lastMark)
    }

    /** 正例：批量建堆 heapify 后逐条弹出按键升序 1、2、3、4、5。 */
    @Test
    fun bulkBuildHeapify() {
        val heap = BinaryHeap2()
        heap.bulkBuild(listOf(5 to "e", 1 to "a", 3 to "c", 2 to "b", 4 to "d"))
        assertEquals(listOf(1, 2, 3, 4, 5), generateSequence { heap.pop() }.map { it.key }.toList())
    }

    /** 钳制：5 条入容量 3 的堆，只取前 3 条，标 CLAMPED，弹出 1、3、5。 */
    @Test
    fun bulkBuildCapacityClamped() {
        val heap = BinaryHeap2()
        heap.bulkBuild(
            listOf(5 to "e", 1 to "a", 3 to "c", 2 to "b", 4 to "d"),
            capacity = 3,
        )
        assertEquals(3, heap.size)
        assertEquals(HeapMark2.CLAMPED, heap.lastMark)
        assertEquals(listOf(1, 3, 5), generateSequence { heap.pop() }.map { it.key }.toList())
    }

    /** 非法：容量上限 ≤0，清堆标 INVALID，条目数 0。 */
    @Test
    fun bulkBuildCapacityZeroInvalid() {
        val heap = BinaryHeap2()
        heap.push(9, "x")
        heap.bulkBuild(emptyList(), capacity = 0)
        assertEquals(0, heap.size)
        assertEquals(HeapMark2.INVALID, heap.lastMark)
    }

    /** 边界：size 与 isEmpty 随入出堆同步变化。 */
    @Test
    fun sizeAndIsEmpty() {
        val heap = BinaryHeap2()
        assertTrue(heap.isEmpty)
        heap.push(1, "a")
        heap.push(2, "b")
        assertEquals(2, heap.size)
        assertTrue(!heap.isEmpty)
        heap.pop()
        assertEquals(1, heap.size)
        heap.pop()
        assertTrue(heap.isEmpty)
    }

    /** 峰值：入堆 5 条再弹出 2 条，当前 size 3，历史峰值 5。 */
    @Test
    fun peakSizeTracking() {
        val heap = BinaryHeap2()
        repeat(5) { heap.push(it, it.toString()) }
        heap.pop()
        heap.pop()
        val state = heap.state()
        assertEquals(3, state.size)
        assertEquals(5, state.peakSize)
    }

    /** 推定：空白载荷入堆标 ASSUMED，键序仍正常参与堆序。 */
    @Test
    fun blankValuePushAssumed() {
        val heap = BinaryHeap2()
        heap.push(1, "   ")
        assertEquals(HeapMark2.ASSUMED, heap.lastMark)
        assertEquals(1, heap.peek()?.key)
    }

    /** 正例：混合键 7、3、9、1、5 排空后严格升序 1、3、5、7、9。 */
    @Test
    fun drainMixedSequenceSorted() {
        val heap = BinaryHeap2()
        listOf(7, 3, 9, 1, 5).forEach { heap.push(it, it.toString()) }
        assertEquals(listOf(1, 3, 5, 7, 9), generateSequence { heap.pop() }.map { it.key }.toList())
    }

    /** 统计快照三态分桶对账：push 3、pop 3、peek 1、build 2，峰值 3，invalid 2。 */
    @Test
    fun snapshotBuckets() {
        val recorder = HeapStats2Recorder()
        val heap = BinaryHeap2()
        heap.push(5, "五")
        recorder.recordPush(heap.peek()!!)
        heap.push(3, "三")
        recorder.recordPush(heap.peek()!!)
        heap.push(1, "   ")
        recorder.recordPush(heap.peek()!!)
        recorder.recordPop(heap.pop())
        recorder.recordPop(heap.pop())
        recorder.recordPeek(heap.peek())
        heap.bulkBuild(listOf(2 to "x"))
        recorder.recordBuild(heap.state())
        heap.bulkBuild(emptyList(), capacity = 0)
        recorder.recordBuild(heap.state())
        recorder.recordPop(heap.pop())
        val snap = recorder.snapshot()
        assertEquals(9, snap.rounds)
        assertEquals(3, snap.pushCount)
        assertEquals(3, snap.popCount)
        assertEquals(1, snap.peekCount)
        assertEquals(2, snap.buildCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(2, snap.invalidCount)
        assertEquals(3, snap.peakSize)
    }
}
