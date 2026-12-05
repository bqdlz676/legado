package io.legado.app.core.a2.tone2

/**
 * 声调标注画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，取快照时刻冻结一帧，各项指标基于
 * 同一帧数字对账，避免上层读到半更新状态。
 *
 * @param annotateCount 整串标注上报轮次
 * @param plainCount 正常命中音节数
 * @param assumedCount 缺失声调推定音节数
 * @param clampedCount 声调越界钳制音节数
 * @param invalidCount 非法字母体音节数
 * @param neutralCount 轻声音节数
 * @param sandhiCount 触发变调标注的音节数
 */
data class ToneStats2(
    val annotateCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val neutralCount: Long,
    val sandhiCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ToneStats2 = ToneStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：标注回执就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 累加器为上层按需持有的实例，不设模块级全局态；单测可逐轮对账，不污染下一次标注。
 */
class ToneStats2Recorder {

    private var annotateCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var neutralCount = 0L
    private var sandhiCount = 0L

    /** 上报一轮整串标注。 */
    fun recordResult(result: ToneResult2) {
        annotateCount++
        result.readings.forEach { reading ->
            when (reading.mark) {
                ToneMark2.PLAIN -> plainCount++
                ToneMark2.ASSUMED -> assumedCount++
                ToneMark2.CLAMPED -> clampedCount++
                ToneMark2.INVALID -> invalidCount++
            }
            if (reading.tone == 0) neutralCount++
            if (reading.sandhi) sandhiCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ToneStats2 = ToneStats2(
        annotateCount = annotateCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        neutralCount = neutralCount,
        sandhiCount = sandhiCount,
    )
}
