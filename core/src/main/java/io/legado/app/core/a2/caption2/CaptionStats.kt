package io.legado.app.core.a2.caption2

/**
 * 图注排版统计只读快照：条目数、折行数、缺号数、非法数与平均注文长度；冻结一帧对账。
 *
 * 为什么用不可变快照：编排、折行、补洞三条支路陆续累加，直接暴露可变字段会让上层
 * 读到半更新状态；快照冻结同一批回执，平均长度与各计数口径一致。
 *
 * @param entryCount 已编排条目数
 * @param wrappedLineCount 折行产出的总行数（含续行）
 * @param missingCount 补洞补齐的缺号个数
 * @param invalidCount 落 Invalid 的编排回执数
 * @param averageNoteLen 条目平均注文字数；无条目为 0，不除零
 */
data class CaptionStats(
    val entryCount: Long,
    val wrappedLineCount: Long,
    val missingCount: Long,
    val invalidCount: Long,
    val averageNoteLen: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: CaptionStats = CaptionStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：编排回执、折行回执与补洞回执就地递增，[snapshot] 冻结一帧上报。
 *
 * 为什么分记录入口：条目长度进均值、折行数与缺号数各自独立累加；合在一个入口会
 * 强迫上游先完成折行再上报条目账，编排热页拿不到实时条目计数。
 */
class CaptionStatsRecorder {

    private var entryCount = 0L
    private var wrappedLineCount = 0L
    private var missingCount = 0L
    private var invalidCount = 0L
    private var noteLenSum = 0L
    private var noteSamples = 0L

    /** 上报一条编排条目：按注文字数计入均值样本。 */
    fun recordEntry(noteLength: Int) {
        entryCount++
        val safe = if (noteLength < 0) 0 else noteLength
        noteLenSum += safe.toLong()
        noteSamples++
    }

    /** 上报一次折行结果：累加总行数。 */
    fun recordWrapped(lineCount: Int) {
        wrappedLineCount += if (lineCount < 0) 0 else lineCount.toLong()
    }

    /** 上报一次补洞结果：累加补齐的缺号个数。 */
    fun recordMissing(missingCount: Int) {
        this.missingCount += if (missingCount < 0) 0 else missingCount.toLong()
    }

    /** 上报一条 invalid 编排回执：只计非法数，不进长度均值。 */
    fun recordInvalid() {
        invalidCount++
    }

    /** 冻结当前一帧为只读快照；均值按条目样本摊，无样本回 0.0。 */
    fun snapshot(): CaptionStats {
        val average = if (noteSamples > 0L) {
            noteLenSum.toDouble() / noteSamples.toDouble()
        } else {
            0.0
        }
        return CaptionStats(
            entryCount = entryCount,
            wrappedLineCount = wrappedLineCount,
            missingCount = missingCount,
            invalidCount = invalidCount,
            averageNoteLen = average,
        )
    }
}
