package io.legado.app.core.host.inkread

/**
 * 笔画重采样与 Douglas-Peucker 简化状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 阈值 0：一帧不丢，保留下标等于原始全量下标；
 * - 阈值极大：内点全部落在阈值内，只剩首尾两点；
 * - 距离一律整数平方和比较；点到线段先按投影落到端点 / 垂足，避免浮点误差；
 * - 重采样按下标均匀取点，目标数不少于原长时保留全量；
 * - 非法输入（负阈值、重采样数不足 2、单点列）记 INVALID，不改既有状态；
 * - 四态：Ready / Degraded（有内点被丢）/ Empty / Failed。
 */
class InkreadHost {

    /** 当前简化结果快照（不可变，外部只读）。 */
    var state: ReadState = ReadState("", 0, emptyList(), emptyList(), 0L)
        private set

    /** 宿主显式状态。 */
    var stage: ReadStage = ReadStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadMark = ReadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkreadStats = InkreadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadEvent): ReadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ReadEvent.DataReady -> onDataReady(event.stroke, event.thresholdSq, event.resampleCount)
            is ReadEvent.DataMissing -> onDataMissing(event.reason)
            ReadEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(stroke: InkStroke, thresholdSq: Long, resampleCount: Int) {
        if (thresholdSq < 0L) {
            markInvalid()
            return
        }
        if (resampleCount < 2) {
            markInvalid()
            return
        }
        val pts = stroke.points
        if (pts.isEmpty()) {
            stage = ReadStage.Empty
            reason = REASON_EMPTY
            lastMark = ReadMark.PLAIN
            state = ReadState(stroke.id, 0, emptyList(), emptyList(), thresholdSq)
            return
        }
        if (pts.size == 1) {
            markInvalid()
            return
        }
        val resampled = resampleIndices(pts.size, resampleCount)
        val retained = simplify(pts, thresholdSq)
        val dropped = pts.size - retained.size
        stats = stats.copy(
            droppedCount = stats.droppedCount + dropped,
            resampledCount = resampled.size,
        )
        state = ReadState(stroke.id, pts.size, retained, resampled, thresholdSq)
        reason = ""
        lastMark = ReadMark.PLAIN
        stage = if (dropped > 0) ReadStage.Degraded else ReadStage.Ready
    }

    private fun onDataMissing(reason: String) {
        stage = ReadStage.Failed
        this.reason = reason
        lastMark = ReadMark.INVALID
        state = ReadState("", 0, emptyList(), emptyList(), 0L)
    }

    private fun onReset() {
        stage = ReadStage.Empty
        reason = ""
        lastMark = ReadMark.PLAIN
        state = ReadState("", 0, emptyList(), emptyList(), 0L)
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = ReadMark.INVALID
    }

    /** 均匀取下标：目标数不少于原长时全量返回；否则按等分取首尾包含的下标。 */
    private fun resampleIndices(n: Int, count: Int): List<Int> {
        if (count >= n) return (0 until n).toList()
        val out = ArrayList<Int>(count)
        for (k in 0 until count) {
            out.add((k * (n - 1)) / (count - 1))
        }
        out[count - 1] = n - 1
        return out
    }

    /** Douglas-Peucker 迭代栈版：返回保留下来的原始点下标，升序。 */
    private fun simplify(pts: List<InkPoint>, thresholdSq: Long): List<Int> {
        val n = pts.size
        if (n <= 2) return pts.indices.toList()
        if (thresholdSq == 0L) return pts.indices.toList()
        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to n - 1)
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            var maxSq = -1L
            var maxIdx = -1
            for (i in a + 1 until b) {
                val d2 = pointSegDistSq(pts[i], pts[a], pts[b])
                if (d2 > maxSq) {
                    maxSq = d2
                    maxIdx = i
                }
            }
            if (maxIdx >= 0 && maxSq > thresholdSq) {
                keep[maxIdx] = true
                stack.addLast(a to maxIdx)
                stack.addLast(maxIdx to b)
            }
        }
        return keep.indices.filter { keep[it] }
    }

    /** 点到线段的平方距离：投影越界取端点，垂足处用叉积平方除以段长平方。 */
    private fun pointSegDistSq(p: InkPoint, a: InkPoint, b: InkPoint): Long {
        val abx = (b.x - a.x).toLong()
        val aby = (b.y - a.y).toLong()
        val apx = (p.x - a.x).toLong()
        val apy = (p.y - a.y).toLong()
        val len2 = abx * abx + aby * aby
        if (len2 == 0L) return apx * apx + apy * apy
        val dot = abx * apx + aby * apy
        if (dot <= 0L) return apx * apx + apy * apy
        if (dot >= len2) {
            val bpx = (p.x - b.x).toLong()
            val bpy = (p.y - b.y).toLong()
            return bpx * bpx + bpy * bpy
        }
        val cross = abx * apy - aby * apx
        return (cross * cross) / len2
    }

    companion object {
        /** 空笔画原因码。 */
        const val REASON_EMPTY: String = "EMPTY_STROKE"
    }
}
