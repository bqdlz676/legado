package io.legado.app.core.a2.seq2

/**
 * 序列编号画像只读快照：拼装 / 对账计数 + 断号、重号、重启计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：编号链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param formatCount 编号拼装次数
 * @param analyzeCount 序列对账次数
 * @param gapCount 断号区间总数
 * @param duplicateCount 重号条目总数（同一号重复出现的额外条数）
 * @param resetCount 回落重启次数
 * @param assumedCount 推定态条数（重启边界）
 * @param clampedCount 钳制态条数（补零宽度夹回不补零）
 * @param invalidCount 非法态条数（负序号）
 */
data class SeqStats2(
    val rounds: Int,
    val formatCount: Int,
    val analyzeCount: Int,
    val gapCount: Int,
    val duplicateCount: Int,
    val resetCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: SeqStats2 = SeqStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；拼装 / 断号重号重启检测归 [SeqKernel2]。
 */
class SeqStats2Recorder {

    private var rounds = 0
    private var format = 0
    private var analyze = 0
    private var gaps = 0
    private var dupes = 0
    private var resets = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: SeqMark2) {
        when (mark) {
            SeqMark2.ASSUMED -> assumed++
            SeqMark2.CLAMPED -> clamped++
            SeqMark2.INVALID -> invalid++
            SeqMark2.PLAIN -> Unit
        }
    }

    /** 上报一次编号拼装。 */
    fun recordFormat(entry: SeqEntry2) {
        rounds++
        format++
        bump(entry.mark)
    }

    /** 上报一次序列对账；断号 / 重号 / 重启就地上账。 */
    fun recordReport(report: SeqReport2) {
        rounds++
        analyze++
        gaps += report.gaps.size
        dupes += report.duplicates.values.sumOf { it.size }
        resets += report.resets.size
        bump(report.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SeqStats2 =
        SeqStats2(
            rounds = rounds,
            formatCount = format,
            analyzeCount = analyze,
            gapCount = gaps,
            duplicateCount = dupes,
            resetCount = resets,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
