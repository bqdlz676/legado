package io.legado.app.core.a2.text2

/**
 * 规范化统计只读快照：输入条数、清洗条数、跳过码点数、截断条数与平均清洗长度。
 *
 * 为什么用不可变快照：清洗与截断两支路陆续累加，直接暴露可变字段会让上层读到
 * 半更新状态；快照冻结同一批回执，平均长度与各计数口径一致。
 *
 * @param inputCount 受理的原文条数
 * @param cleanedCount 完成清洗的条数（含 Clamped 清洗结果）
 * @param skippedCount 累计剔除的非法码点数
 * @param truncatedCount 触发截断保护的条数
 * @param averageLength 清洗后平均字符长度；无清洗样本为 0，不除零
 */
data class TextCleanStats(
    val inputCount: Long,
    val cleanedCount: Long,
    val skippedCount: Long,
    val truncatedCount: Long,
    val averageLength: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: TextCleanStats = TextCleanStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：清洗回执与非法回执就地递增，[snapshot] 冻结一帧上报。
 *
 * 为什么分记录入口：清洗结果带长度进均值与跳过/截断计数，非法回执只计批次；
 * 合在一个入口会强迫上游先完成归一再上报清洗账，热页拿不到实时跳过计数。
 */
class TextCleanStatsRecorder {

    private var inputCount = 0L
    private var cleanedCount = 0L
    private var skippedCount = 0L
    private var truncatedCount = 0L
    private var lengthSum = 0L
    private var lengthSamples = 0L

    /** 上报一条清洗结果：按清洗后长度计入均值，累加跳过与截断标记。 */
    fun recordCleaned(length: Int, skipped: Int, truncated: Boolean) {
        inputCount++
        cleanedCount++
        skippedCount += if (skipped < 0) 0 else skipped.toLong()
        if (truncated) truncatedCount++
        val safe = if (length < 0) 0 else length
        lengthSum += safe.toLong()
        lengthSamples++
    }

    /** 上报一条非法回执：只计输入批次，不进长度均值。 */
    fun recordInvalid() {
        inputCount++
    }

    /** 冻结当前一帧为只读快照；均值按清洗样本摊，无样本回 0.0。 */
    fun snapshot(): TextCleanStats {
        val average = if (lengthSamples > 0L) {
            lengthSum.toDouble() / lengthSamples.toDouble()
        } else {
            0.0
        }
        return TextCleanStats(
            inputCount = inputCount,
            cleanedCount = cleanedCount,
            skippedCount = skippedCount,
            truncatedCount = truncatedCount,
            averageLength = average,
        )
    }
}
