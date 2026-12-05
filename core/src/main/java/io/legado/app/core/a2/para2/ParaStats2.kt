package io.legado.app.core.a2.para2

/**
 * 段落归一画像只读快照：轮次 + 块 / 行 / 空行合并 / 软换行计数 + 缩进形态分桶 + 三态分桶。
 *
 * 为什么用不可变快照：归一链路可能被上层反复调用，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param blockCount 累计归一块数
 * @param lineCount 累计归一行数
 * @param blankMergedCount 累计合并多余空行数
 * @param softWrapCount 累计段内软换行条数
 * @param firstLineCount 累计首行缩进块数
 * @param hangingCount 累计悬挂缩进块数
 * @param mixedCount 累计混合形态块数
 * @param assumedCount 推定态回执条数
 * @param clampedCount 钳制态回执条数
 * @param invalidCount 非法态回执条数
 */
data class ParaStats2(
    val rounds: Int,
    val blockCount: Int,
    val lineCount: Int,
    val blankMergedCount: Int,
    val softWrapCount: Int,
    val firstLineCount: Int,
    val hangingCount: Int,
    val mixedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ParaStats2 = ParaStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：归一回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；切块与缩进判定归 [ParagraphKernel2]。
 */
class ParaStats2Recorder {

    private var rounds = 0
    private var blocks = 0
    private var lines = 0
    private var blanks = 0
    private var wraps = 0
    private var firstLine = 0
    private var hanging = 0
    private var mixed = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: ParaMark2) {
        when (mark) {
            ParaMark2.ASSUMED -> assumed++
            ParaMark2.CLAMPED -> clamped++
            ParaMark2.INVALID -> invalid++
            ParaMark2.PLAIN -> Unit
        }
    }

    /** 上报一次段落归一回执。 */
    fun recordNormalize(report: ParaReport2) {
        rounds++
        blocks += report.blocks.size
        lines += report.blocks.sumOf { it.lines.size }
        blanks += report.blankMerged
        wraps += report.softWrapCount
        report.blocks.forEach { block ->
            when (block.indent) {
                IndentKind2.FIRST_LINE -> firstLine++
                IndentKind2.HANGING -> hanging++
                IndentKind2.MIXED -> mixed++
                IndentKind2.NONE -> Unit
            }
        }
        bump(report.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ParaStats2 =
        ParaStats2(
            rounds = rounds,
            blockCount = blocks,
            lineCount = lines,
            blankMergedCount = blanks,
            softWrapCount = wraps,
            firstLineCount = firstLine,
            hangingCount = hanging,
            mixedCount = mixed,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
