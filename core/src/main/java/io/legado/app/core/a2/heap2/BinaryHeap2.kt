package io.legado.app.core.a2.heap2

/**
 * 二叉小顶堆内核：上浮（siftUp）、下沉（siftDown）、同权重保序、批量建堆（heapify）、
 * 越界标注。
 *
 * 纯算口径：可变状态全部封装在实例内部，不读系统时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一实例按调用序列逐次可复现。堆序比较：键小者优先；键相等时
 * [HeapEntry2.insertSeq] 小者优先，保证同权重入堆先后次序不被打乱。
 */
class BinaryHeap2 {

    private val buf = ArrayList<HeapEntry2>()
    private var seq = 0L
    private var peak = 0

    /** 最近一次操作的回执标记；初始基线 PLAIN。 */
    var lastMark: HeapMark2 = HeapMark2.PLAIN
        private set

    /** 当前条目数。 */
    val size: Int get() = buf.size

    /** 是否为空堆。 */
    val isEmpty: Boolean get() = buf.isEmpty()

    /**
     * 入堆：追加到末尾后上浮到堆序位置。
     * 载荷为纯空白时标 [HeapMark2.ASSUMED]（占位条目推定留痕），其余 PLAIN。
     */
    fun push(key: Int, value: String) {
        val entry = HeapEntry2(key, value, seq++)
        buf.add(entry)
        siftUp(buf.lastIndex)
        peak = maxOf(peak, buf.size)
        lastMark = if (value.isBlank()) HeapMark2.ASSUMED else HeapMark2.PLAIN
    }

    /** 查看堆顶（不移除）；空堆越界返回 null 并标 [HeapMark2.INVALID]。 */
    fun peek(): HeapEntry2? {
        if (buf.isEmpty()) {
            lastMark = HeapMark2.INVALID
            return null
        }
        lastMark = HeapMark2.PLAIN
        return buf[0]
    }

    /** 弹出堆顶：末条目补到根后下沉；空堆越界返回 null 并标 [HeapMark2.INVALID]。 */
    fun pop(): HeapEntry2? {
        if (buf.isEmpty()) {
            lastMark = HeapMark2.INVALID
            return null
        }
        val root = buf[0]
        val last = buf.removeAt(buf.lastIndex)
        if (buf.isNotEmpty()) {
            buf[0] = last
            siftDown(0)
        }
        lastMark = HeapMark2.PLAIN
        return root
    }

    /**
     * 批量建堆：以给定条目一次 heapify 成堆，复杂度 O(n)，逐条上浮为 O(n log n)。
     *
     * @param entries 键值对列表；入堆次序按列表顺序分配
     * @param capacity 容量上限；≤0 视为非法，清堆并标 [HeapMark2.INVALID]
     *
     * 条目数超过容量时只取前 [capacity] 条，标 [HeapMark2.CLAMPED]；否则 PLAIN。
     */
    fun bulkBuild(entries: List<Pair<Int, String>>, capacity: Int = Int.MAX_VALUE) {
        if (capacity <= 0) {
            buf.clear()
            seq = 0L
            lastMark = HeapMark2.INVALID
            return
        }
        val clamped = entries.size > capacity
        val take = if (clamped) entries.take(capacity) else entries
        buf.clear()
        take.forEachIndexed { i, (key, value) -> buf.add(HeapEntry2(key, value, i.toLong())) }
        for (i in (buf.lastIndex - 1) / 2 downTo 0) siftDown(i)
        seq = buf.size.toLong()
        peak = maxOf(peak, buf.size)
        lastMark = if (clamped) HeapMark2.CLAMPED else HeapMark2.PLAIN
    }

    /** 取当前状态只读快照。 */
    fun state(): HeapState2 = HeapState2(buf.size, peak, lastMark)

    /** 上浮：条目比父条目更优则交换，直到堆序成立。 */
    private fun siftUp(index: Int) {
        var i = index
        while (i > 0) {
            val parent = (i - 1) / 2
            if (better(buf[i], buf[parent])) {
                swap(i, parent)
                i = parent
            } else {
                break
            }
        }
    }

    /** 下沉：条目比左右子条目都不优，则与更优的子条目交换，直到堆序成立。 */
    private fun siftDown(index: Int) {
        var i = index
        while (true) {
            val left = 2 * i + 1
            val right = 2 * i + 2
            var best = i
            if (left < buf.size && better(buf[left], buf[best])) best = left
            if (right < buf.size && better(buf[right], buf[best])) best = right
            if (best == i) break
            swap(i, best)
            i = best
        }
    }

    /** 堆序比较：键小者优；键相等时入堆次序小者优（同权重保序）。 */
    private fun better(a: HeapEntry2, b: HeapEntry2): Boolean =
        a.key < b.key || (a.key == b.key && a.insertSeq < b.insertSeq)

    private fun swap(a: Int, b: Int) {
        val tmp = buf[a]
        buf[a] = buf[b]
        buf[b] = tmp
    }
}
