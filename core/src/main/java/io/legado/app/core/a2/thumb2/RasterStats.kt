package io.legado.app.core.a2.thumb2

/**
 * 规划统计只读快照：三态计数与平均估算字节；取快照冻结一帧，各计数基于同一帧数字对账。
 *
 * 为什么用不可变快照：规划回执陆续产出，直接暴露可变字段会让上层读到半更新状态；
 * 冻结一帧后，平均字节与各计数对的是同一批回执，不会前后打架。
 *
 * @param totalCount 已规划回执总数（assumed + clamped + invalid）
 * @param assumedCount 原口径生效的回执数
 * @param clampedCount 触发内存或采样率夹取的回执数
 * @param invalidCount 非法输入落 Invalid 的回执数
 * @param averageEstBytes 有效回执（assumed + clamped）的平均估算字节；无有效回执为 0，不除零
 */
data class RasterStats(
    val totalCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val averageEstBytes: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: RasterStats = RasterStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：核心件三态回执就地递增，[snapshot] 冻结一帧上报。
 *
 * 为什么分三个记录入口：assumed 与 clamped 都带估算字节进均值，invalid 没有估算口径，
 * 合在一个入口会强迫上游先判态再上报，热页拿不到实时分类计数。
 */
class RasterStatsRecorder {

    private var totalCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var estBytesSum = 0L
    private var validSamples = 0L

    /** 上报一条 assumed 回执：计入有效样本，参与平均估算字节。 */
    fun recordAssumed(estBytes: Long) {
        totalCount++
        assumedCount++
        accumulateValid(estBytes)
    }

    /** 上报一条 clamped 回执：同样计入有效样本，夹取事实不影响均值口径。 */
    fun recordClamped(estBytes: Long) {
        totalCount++
        clampedCount++
        accumulateValid(estBytes)
    }

    /** 上报一条 invalid 回执：只计非法数，不进字节均值。 */
    fun recordInvalid() {
        totalCount++
        invalidCount++
    }

    /** 冻结当前一帧为只读快照；均值按有效样本摊，无有效样本回 0.0。 */
    fun snapshot(): RasterStats {
        val average = if (validSamples > 0L) {
            estBytesSum.toDouble() / validSamples.toDouble()
        } else {
            0.0
        }
        return RasterStats(
            totalCount = totalCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            averageEstBytes = average,
        )
    }

    /** 有效样本字节累加：负估算按 0 入账，避免脏数据把均值拉成负数。 */
    private fun accumulateValid(estBytes: Long) {
        val safe = if (estBytes < 0L) 0L else estBytes
        estBytesSum += safe
        validSamples++
    }
}
