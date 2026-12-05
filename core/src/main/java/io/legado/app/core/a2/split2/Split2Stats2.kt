package io.legado.app.core.a2.split2

/**
 * 分卷统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是一趟切分的即时结果，画像是跨多趟累计的回显
 * （切出几卷、几卷标题推定、几卷被阈值钳制、消解了多少叠段、入卷多少字）；
 * 累计过程放在 [Split2Stats2Recorder]，出账时落成快照拷贝，外部拿不到可变状态。
 *
 * @param volumeCount 产出卷数
 * @param assumedCuts 标题推定卷数
 * @param clampedCuts 长度钳制卷数
 * @param invalidSegments 非法趟次与被剔空白段合计
 * @param overlapTrimmed 叠词消解裁掉段数
 * @param totalChars 入卷正文字数
 */
data class Split2Stats2(
    val volumeCount: Int,
    val assumedCuts: Int,
    val clampedCuts: Int,
    val invalidSegments: Int,
    val overlapTrimmed: Int,
    val totalChars: Long,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Split2Stats2 = Split2Stats2(0, 0, 0, 0, 0, 0L)
    }
}

/**
 * 可变累加器：逐趟吃 [Split2Outcome]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每本书 / 每次导入可独立起止，多份记录互不串账。
 */
class Split2Stats2Recorder {

    private var volumeCount = 0
    private var assumedCuts = 0
    private var clampedCuts = 0
    private var invalidSegments = 0
    private var overlapTrimmed = 0
    private var totalChars = 0L

    /** 上报一趟分卷回执；非法趟次计一次非法段，被剔空白段逐段计数。 */
    fun record(outcome: Split2Outcome) {
        if (outcome.basis == CutBasis2.INVALID) invalidSegments++
        invalidSegments += outcome.rejected.size
        outcome.volumes.forEach { v ->
            volumeCount++
            totalChars += v.charCount.toLong()
            when (v.basis) {
                CutBasis2.ASSUMED -> assumedCuts++
                CutBasis2.CLAMPED -> clampedCuts++
                CutBasis2.INVALID -> invalidSegments++
            }
        }
        overlapTrimmed += outcome.overlapTrimmed
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Split2Stats2 =
        Split2Stats2(
            volumeCount = volumeCount,
            assumedCuts = assumedCuts,
            clampedCuts = clampedCuts,
            invalidSegments = invalidSegments,
            overlapTrimmed = overlapTrimmed,
            totalChars = totalChars,
        )
}
