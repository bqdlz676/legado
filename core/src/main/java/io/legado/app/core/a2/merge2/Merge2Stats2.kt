package io.legado.app.core.a2.merge2

/**
 * merge2 统计画像只读快照：合并轮次、行计数、冲突 / 去重 / 补位计数与三态分桶。
 *
 * 为什么用不可变快照：合并链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param mergeCalls 三方合并次数
 * @param lineCount 累计合并后行数
 * @param conflictCount 累计未消解冲突区间数
 * @param dedupRemoved 累计相邻重复剔除行数
 * @param paddedCount 累计补位收口行数
 * @param assumedCount 推定态结果数（双方合意 / 去重）
 * @param clampedCount 钳制态结果数（行表偏短补位）
 * @param invalidCount 非法态结果数（存在冲突 / 三侧全空）
 */
data class Merge2Stats2(
    val rounds: Int,
    val mergeCalls: Int,
    val lineCount: Int,
    val conflictCount: Int,
    val dedupRemoved: Int,
    val paddedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Merge2Stats2 = Merge2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：合并回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；三方对齐 / 冲突标注 / 相邻去重归 [MergeKernel2]。
 */
class Merge2Stats2Recorder {

    private var rounds = 0
    private var merge = 0
    private var lines = 0
    private var conflicts = 0
    private var dedup = 0
    private var padded = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Merge2Probe2) {
        when (mark) {
            Merge2Probe2.ASSUMED -> assumed++
            Merge2Probe2.CLAMPED -> clamped++
            Merge2Probe2.INVALID -> invalid++
            Merge2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次三方合并回执。 */
    fun recordResult(result: Merge2Result2) {
        rounds++
        merge++
        lines += result.lines.size
        conflicts += result.conflicts.size
        dedup += result.dedupRemoved
        padded += result.paddedCount
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Merge2Stats2 = Merge2Stats2(
        rounds = rounds,
        mergeCalls = merge,
        lineCount = lines,
        conflictCount = conflicts,
        dedupRemoved = dedup,
        paddedCount = padded,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
