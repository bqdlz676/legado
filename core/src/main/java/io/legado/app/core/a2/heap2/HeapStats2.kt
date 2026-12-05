package io.legado.app.core.a2.heap2

/**
 * 二叉堆画像只读快照：轮次 + 四类操作计数 + 三态分桶 + 在堆峰值。
 *
 * 为什么用不可变快照：堆链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param pushCount 入堆次数
 * @param popCount 出堆次数
 * @param peekCount 查看堆顶次数
 * @param buildCount 批量建堆次数
 * @param assumedCount 推定态条数（空白占位条目）
 * @param clampedCount 钳制态条数（超容量丢弃）
 * @param invalidCount 非法态条数（空堆越界 / 容量 ≤0）
 * @param peakSize 历史同时在堆峰值
 */
data class HeapStats2(
    val rounds: Int,
    val pushCount: Int,
    val popCount: Int,
    val peekCount: Int,
    val buildCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val peakSize: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: HeapStats2 = HeapStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；堆序上浮下沉与建堆归 [BinaryHeap2]。
 */
class HeapStats2Recorder {

    private var rounds = 0
    private var push = 0
    private var pop = 0
    private var peek = 0
    private var build = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0
    private var peak = 0

    /** 上报一次入堆；空白占位条目记推定态。 */
    fun recordPush(entry: HeapEntry2) {
        rounds++
        push++
        if (entry.value.isBlank()) assumed++
    }

    /** 上报一次出堆；空堆越界（null 回执）记非法态。 */
    fun recordPop(entry: HeapEntry2?) {
        rounds++
        pop++
        if (entry == null) invalid++
    }

    /** 上报一次查看堆顶；空堆越界（null 回执）记非法态。 */
    fun recordPeek(entry: HeapEntry2?) {
        rounds++
        peek++
        if (entry == null) invalid++
    }

    /** 上报一次批量建堆；按回执标记分桶并更新峰值。 */
    fun recordBuild(state: HeapState2) {
        rounds++
        build++
        peak = maxOf(peak, state.peakSize)
        when (state.lastMark) {
            HeapMark2.ASSUMED -> assumed++
            HeapMark2.CLAMPED -> clamped++
            HeapMark2.INVALID -> invalid++
            HeapMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HeapStats2 =
        HeapStats2(
            rounds = rounds,
            pushCount = push,
            popCount = pop,
            peekCount = peek,
            buildCount = build,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            peakSize = peak,
        )
}
